import axios, { AxiosError, type AxiosRequestConfig } from 'axios'
import type { ApiError } from '@/types/api'

declare module 'axios' {
  export interface AxiosRequestConfig {
    skipAuthRedirect?: boolean
  }
}

export const CREATOR_TOKEN_KEY = 'ai_design_creator_token'
export const ADMIN_TOKEN_KEY = 'ai_design_admin_token'
export const ADMIN_USER_KEY = 'ai_design_admin_username'

const SESSION_EXPIRED_FLAG = '__sessionExpiredHandled'

type AuthExpiredReason = 'expired' | 'disabled'
type AuthExpiredHandler = (reason: AuthExpiredReason) => void

let adminAuthExpiredHandler: AuthExpiredHandler | null = null
let creatorAuthExpiredHandler: AuthExpiredHandler | null = null

export function registerAuthExpiredHandlers(handlers: {
  onAdminAuthExpired?: AuthExpiredHandler
  onCreatorAuthExpired?: AuthExpiredHandler
}) {
  adminAuthExpiredHandler = handlers.onAdminAuthExpired ?? null
  creatorAuthExpiredHandler = handlers.onCreatorAuthExpired ?? null
}

export function isJwtExpired(token: string | null): boolean {
  if (!token) return false
  const parts = token.split('.')
  if (parts.length !== 3) return false
  try {
    const base64 = parts[1].replace(/-/g, '+').replace(/_/g, '/')
    const padded = base64.padEnd(base64.length + ((4 - (base64.length % 4)) % 4), '=')
    const payload = JSON.parse(atob(padded)) as { exp?: unknown }
    if (typeof payload.exp === 'number' && Number.isFinite(payload.exp)) {
      return payload.exp * 1000 <= Date.now()
    }
    return false
  } catch {
    return false
  }
}

function isAuthEndpoint(url?: string): boolean {
  if (!url) return false
  const path = url.split('?')[0]
  return (
    path === '/auth/login' ||
    path === '/auth/register' ||
    path === '/admin/auth/login'
  )
}

function markSessionExpiredHandled(err: unknown) {
  if (err && typeof err === 'object') {
    ;(err as Record<string, unknown>)[SESSION_EXPIRED_FLAG] = true
  }
}

export function isSessionExpiredError(err: unknown): boolean {
  return Boolean(err && typeof err === 'object' && (err as Record<string, unknown>)[SESSION_EXPIRED_FLAG])
}

export const creatorClient = axios.create({
  baseURL: '/api',
  timeout: 60000
})

creatorClient.interceptors.request.use((config) => {
  if (isAuthEndpoint(config.url)) {
    return config
  }
  const token = localStorage.getItem(CREATOR_TOKEN_KEY)
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

creatorClient.interceptors.response.use(
  (response) => response,
  (err: unknown) => {
    if (err instanceof AxiosError && err.response) {
      const config = err.config as AxiosRequestConfig | undefined
      const status = err.response.status
      const code = (err.response.data as Partial<ApiError> | undefined)?.code
      if (!isAuthEndpoint(config?.url)) {
        const isExpired = status === 401 && code !== 'INVALID_CREDENTIALS'
        const isDisabled = status === 403 && code === 'ACCOUNT_DISABLED'
        if (isExpired || isDisabled) {
          localStorage.removeItem(CREATOR_TOKEN_KEY)
          if (!config?.skipAuthRedirect) {
            markSessionExpiredHandled(err)
            creatorAuthExpiredHandler?.(isDisabled ? 'disabled' : 'expired')
          }
        }
      }
    }
    return Promise.reject(err)
  }
)

export const adminClient = axios.create({
  baseURL: '/api',
  timeout: 30000
})

adminClient.interceptors.request.use((config) => {
  if (isAuthEndpoint(config.url)) {
    return config
  }
  const token = localStorage.getItem(ADMIN_TOKEN_KEY)
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

adminClient.interceptors.response.use(
  (response) => response,
  (err: unknown) => {
    if (err instanceof AxiosError && err.response) {
      const config = err.config as AxiosRequestConfig | undefined
      const status = err.response.status
      const code = (err.response.data as Partial<ApiError> | undefined)?.code
      if (!isAuthEndpoint(config?.url)) {
        const isExpired = status === 401 && code !== 'INVALID_CREDENTIALS'
        const isDisabled = status === 403 && code === 'ADMIN_DISABLED'
        if (isExpired || isDisabled) {
          localStorage.removeItem(ADMIN_TOKEN_KEY)
          localStorage.removeItem(ADMIN_USER_KEY)
          if (!config?.skipAuthRedirect) {
            markSessionExpiredHandled(err)
            adminAuthExpiredHandler?.(isDisabled ? 'disabled' : 'expired')
          }
        }
      }
    }
    return Promise.reject(err)
  }
)

export function extractErrorMessage(err: unknown, fallback = '请求失败，请稍后重试'): string {
  if (err instanceof AxiosError) {
    const data = err.response?.data as Partial<ApiError> | undefined
    if (data?.code === 'INVALID_TOKEN' || data?.message === 'Invalid or expired token') {
      return '登录已过期，请重新登录'
    }
    if (data?.message) {
      return data.message
    }
    if (err.message) {
      return err.message
    }
  }
  if (err instanceof Error && err.message) {
    return err.message
  }
  return fallback
}
