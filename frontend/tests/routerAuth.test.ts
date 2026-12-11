import { beforeEach, describe, expect, it } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import router from '@/router'
import { ADMIN_TOKEN_KEY, CREATOR_TOKEN_KEY } from '@/api/client'

describe('auth route isolation', () => {
  beforeEach(() => {
    localStorage.clear()
    setActivePinia(createPinia())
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

  it('allows admin navigation once an admin token is stored', async () => {
    localStorage.setItem(ADMIN_TOKEN_KEY, 'admin-token')
    setActivePinia(createPinia())

    await router.push('/admin/users')
    expect(router.currentRoute.value.path).toBe('/admin/users')
  })

  it('redirects unauthenticated creators away from personal works', async () => {
    await router.push('/works')
    expect(router.currentRoute.value.path).toBe('/login')
  })

  it('keeps the inspiration gallery public', async () => {
    await router.push('/gallery')
    expect(router.currentRoute.value.path).toBe('/gallery')
  })
})
