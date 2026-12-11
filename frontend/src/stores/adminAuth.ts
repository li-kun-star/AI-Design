import { AxiosError } from 'axios'
import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { adminClient, ADMIN_TOKEN_KEY, ADMIN_USER_KEY, isJwtExpired } from '@/api/client'
import type { AdminAuthResponse, AdminProfile } from '@/types/api'

export const useAdminAuthStore = defineStore('adminAuth', () => {
  const token = ref<string | null>(localStorage.getItem(ADMIN_TOKEN_KEY))
  const username = ref<string | null>(localStorage.getItem(ADMIN_USER_KEY))
  const verified = ref(false)

  const isAuthenticated = computed(() => Boolean(token.value))

  function setSession(payload: AdminAuthResponse) {
    token.value = payload.token
    username.value = payload.username
    verified.value = true
    localStorage.setItem(ADMIN_TOKEN_KEY, payload.token)
    localStorage.setItem(ADMIN_USER_KEY, payload.username)
  }

  function clearSession() {
    token.value = null
    username.value = null
    verified.value = false
    localStorage.removeItem(ADMIN_TOKEN_KEY)
    localStorage.removeItem(ADMIN_USER_KEY)
  }

  async function login(name: string, password: string) {
    const { data } = await adminClient.post<AdminAuthResponse>('/admin/auth/login', {
      username: name,
      password
    })
    setSession(data)
    return data
  }

  async function fetchProfile() {
    if (!token.value) return null
    if (isJwtExpired(token.value)) {
      clearSession()
      return null
    }
    try {
      const { data } = await adminClient.get<AdminProfile>('/admin/auth/me', {
        skipAuthRedirect: true
      })
      username.value = data.username
      verified.value = true
      localStorage.setItem(ADMIN_USER_KEY, data.username)
      return data
    } catch (err) {
      if (err instanceof AxiosError && err.response) {
        const status = err.response.status
        if (status === 401 || status === 403) {
          clearSession()
          return null
        }
      }
      return null
    }
  }

  return {
    token,
    username,
    verified,
    isAuthenticated,
    setSession,
    clearSession,
    login,
    fetchProfile
  }
})
