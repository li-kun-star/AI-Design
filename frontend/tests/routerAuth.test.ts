import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { AxiosError, AxiosHeaders, type InternalAxiosRequestConfig } from 'axios'
import { createPinia, setActivePinia } from 'pinia'
import router from '@/router'
import {
  adminClient,
  ADMIN_TOKEN_KEY,
  CREATOR_TOKEN_KEY,
  extractErrorMessage,
  isJwtExpired,
  isSessionExpiredError
} from '@/api/client'

function makeJwt(expSeconds: number): string {
  const header = btoa(JSON.stringify({ alg: 'HS256', typ: 'JWT' }))
  const payload = btoa(JSON.stringify({ sub: '1', username: 'admin', role: 'ROLE_ADMIN', exp: expSeconds }))
  return `${header}.${payload}.sig`
}

function make401Error(url: string, code: string, message: string, skipAuthRedirect = false): AxiosError {
  const config: InternalAxiosRequestConfig = {
    url,
    headers: new AxiosHeaders(),
    skipAuthRedirect
  }
  return new AxiosError(message, 'ERR_BAD_REQUEST', config, undefined, {
    status: 401,
    statusText: 'Unauthorized',
    headers: {},
    config,
    data: { code, message }
  })
}

describe('auth route isolation and token expiration recovery', () => {
  const originalAdminAdapter = adminClient.defaults.adapter

  beforeEach(async () => {
    localStorage.clear()
    setActivePinia(createPinia())
    adminClient.defaults.adapter = originalAdminAdapter
    await router.push('/gallery')
  })

  afterEach(() => {
    adminClient.defaults.adapter = originalAdminAdapter
    vi.restoreAllMocks()
  })

  it('redirects unauthenticated visitors away from admin pages', async () => {
    await router.push('/admin/users')
    expect(router.currentRoute.value.path).toBe('/admin/login')
  })

  it('does not accept a creator token as an admin session', async () => {
    localStorage.setItem(CREATOR_TOKEN_KEY, 'creator-token')
    setActivePinia(createPinia())

    await router.push('/admin/dashboard')
    expect(router.currentRoute.value.path).toBe('/admin/login')
  })

  it('allows admin navigation once a valid admin token is stored', async () => {
    localStorage.setItem(ADMIN_TOKEN_KEY, 'admin-token')
    adminClient.defaults.adapter = async (config) => ({
      data: { id: 1, username: 'admin' },
      status: 200,
      statusText: 'OK',
      headers: {},
      config
    })
    setActivePinia(createPinia())

    await router.push('/admin/users')
    expect(router.currentRoute.value.path).toBe('/admin/users')
  })

  it('clears client-expired admin JWT and redirects dashboard to admin login', async () => {
    const expiredToken = makeJwt(Math.floor(Date.now() / 1000) - 60)
    expect(isJwtExpired(expiredToken)).toBe(true)
    localStorage.setItem(ADMIN_TOKEN_KEY, expiredToken)
    setActivePinia(createPinia())

    await router.push('/admin/dashboard')
    expect(router.currentRoute.value.path).toBe('/admin/login')
    expect(localStorage.getItem(ADMIN_TOKEN_KEY)).toBeNull()
  })

  it('keeps visitor on admin login when cached admin JWT is expired', async () => {
    const expiredToken = makeJwt(Math.floor(Date.now() / 1000) - 60)
    localStorage.setItem(ADMIN_TOKEN_KEY, expiredToken)
    setActivePinia(createPinia())

    await router.push('/admin/login')
    expect(router.currentRoute.value.path).toBe('/admin/login')
    expect(localStorage.getItem(ADMIN_TOKEN_KEY)).toBeNull()
  })

  it('clears backend-rejected admin token on startup and redirects to admin login', async () => {
    const futureToken = makeJwt(Math.floor(Date.now() / 1000) + 3600)
    localStorage.setItem(ADMIN_TOKEN_KEY, futureToken)
    adminClient.defaults.adapter = async (config) => {
      throw make401Error(config.url ?? '/admin/auth/me', 'INVALID_TOKEN', 'Invalid or expired token', Boolean(config.skipAuthRedirect))
    }
    setActivePinia(createPinia())

    await router.push('/admin/dashboard')
    expect(router.currentRoute.value.path).toBe('/admin/login')
    expect(localStorage.getItem(ADMIN_TOKEN_KEY)).toBeNull()
  })

  it('recovers automatically when dashboard metrics API returns 401 INVALID_TOKEN', async () => {
    const futureToken = makeJwt(Math.floor(Date.now() / 1000) + 3600)
    localStorage.setItem(ADMIN_TOKEN_KEY, futureToken)
    adminClient.defaults.adapter = async (config) => {
      if (config.url === '/admin/auth/me') {
        return { data: { id: 1, username: 'admin' }, status: 200, statusText: 'OK', headers: {}, config }
      }
      throw make401Error(config.url ?? '/admin/dashboard/metrics', 'INVALID_TOKEN', 'Invalid or expired token')
    }
    setActivePinia(createPinia())

    await router.push('/admin/dashboard')
    expect(router.currentRoute.value.path).toBe('/admin/dashboard')

    let caught: unknown = null
    try {
      await adminClient.get('/admin/dashboard/metrics', { params: { range: 'today' } })
    } catch (err) {
      caught = err
    }

    expect(caught).not.toBeNull()
    expect(isSessionExpiredError(caught)).toBe(true)
    expect(extractErrorMessage(caught)).toBe('登录已过期，请重新登录')
    expect(localStorage.getItem(ADMIN_TOKEN_KEY)).toBeNull()
    await vi.waitFor(() => {
      expect(router.currentRoute.value.path).toBe('/admin/login')
    })
  })

  it('does not attach stale Authorization header when posting to admin login', async () => {
    localStorage.setItem(ADMIN_TOKEN_KEY, 'stale-token')
    let capturedAuthHeader: unknown = 'NOT_CALLED'
    adminClient.defaults.adapter = async (config) => {
      capturedAuthHeader = config.headers?.Authorization
      return {
        data: { token: 'fresh-token', username: 'admin' },
        status: 200,
        statusText: 'OK',
        headers: {},
        config
      }
    }

    await adminClient.post('/admin/auth/login', { username: 'admin', password: 'secret' })
    expect(capturedAuthHeader).toBeUndefined()
  })

  it('redirects unauthenticated creators away from personal works', async () => {
    await router.push('/works')
    expect(router.currentRoute.value.path).toBe('/login')
  })

  it('keeps the inspiration gallery public', async () => {
    await router.push('/gallery')
    expect(router.currentRoute.value.path).toBe('/gallery')
  })

  it('redirects legacy studio, text-workshop, and whiteboard routes to workspace (then login when unauthenticated)', async () => {
    await router.push('/studio')
    expect(router.currentRoute.value.path).toBe('/login')
    expect(router.currentRoute.value.query.redirect).toBe('/workspace')

    await router.push('/text-workshop')
    expect(router.currentRoute.value.path).toBe('/login')
    expect(router.currentRoute.value.query.redirect).toBe('/workspace')

    await router.push('/whiteboard?room=AB12CD34')
    expect(router.currentRoute.value.path).toBe('/login')
    expect(router.currentRoute.value.query.redirect).toBe('/workspace?room=AB12CD34')
  })
})
