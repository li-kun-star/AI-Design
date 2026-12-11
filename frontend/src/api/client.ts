import axios, { AxiosError } from 'axios'
import type { ApiError } from '@/types/api'

export const CREATOR_TOKEN_KEY = 'ai_design_creator_token'
export const ADMIN_TOKEN_KEY = 'ai_design_admin_token'

export const creatorClient = axios.create({
  baseURL: '/api',
  timeout: 60000
})

creatorClient.interceptors.request.use((config) => {
  const token = localStorage.getItem(CREATOR_TOKEN_KEY)
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

export const adminClient = axios.create({
  baseURL: '/api',
  timeout: 30000
})

adminClient.interceptors.request.use((config) => {
  const token = localStorage.getItem(ADMIN_TOKEN_KEY)
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

export function extractErrorMessage(err: unknown, fallback = '请求失败，请稍后重试'): string {
  if (err instanceof AxiosError) {
    const data = err.response?.data as Partial<ApiError> | undefined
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
