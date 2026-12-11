import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { adminClient, ADMIN_TOKEN_KEY } from '@/api/client'
import type { AdminAuthResponse } from '@/types/api'

const ADMIN_USER_KEY = 'ai_design_admin_username'

export const useAdminAuthStore = defineStore('adminAuth', () => {
  const token = ref<string | null>(localStorage.getItem(ADMIN_TOKEN_KEY))
  const username = ref<string | null>(localStorage.getItem(ADMIN_USER_KEY))

  const isAuthenticated = computed(() => Boolean(token.value))

  function setSession(payload: AdminAuthResponse) {
    token.value = payload.token
    username.value = payload.username
    localStorage.setItem(ADMIN_TOKEN_KEY, payload.token)
    localStorage.setItem(ADMIN_USER_KEY, payload.username)
  }

  function clearSession() {
    token.value = null
    username.value = null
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

  return {
    token,
    username,
    isAuthenticated,
    setSession,
    clearSession,
    login
  }
})
