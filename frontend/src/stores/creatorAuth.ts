import { AxiosError } from 'axios'
import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { creatorClient, CREATOR_TOKEN_KEY, isJwtExpired } from '@/api/client'
import type { UserAuthResponse, UserProfile } from '@/types/api'

export const useCreatorAuthStore = defineStore('creatorAuth', () => {
  const token = ref<string | null>(localStorage.getItem(CREATOR_TOKEN_KEY))
  const user = ref<UserProfile | null>(null)

  const isAuthenticated = computed(() => Boolean(token.value))

  function setSession(payload: UserAuthResponse) {
    token.value = payload.token
    user.value = payload.user
    localStorage.setItem(CREATOR_TOKEN_KEY, payload.token)
  }

  function updateCredits(credits: number) {
    if (user.value) {
      user.value = { ...user.value, credits }
    }
  }

  function clearSession() {
    token.value = null
    user.value = null
    localStorage.removeItem(CREATOR_TOKEN_KEY)
  }

  async function login(username: string, password: string) {
    const { data } = await creatorClient.post<UserAuthResponse>('/auth/login', { username, password })
    setSession(data)
    return data
  }

  async function register(username: string, password: string) {
    const { data } = await creatorClient.post<UserAuthResponse>('/auth/register', { username, password })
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
      const { data } = await creatorClient.get<UserProfile>('/users/me', {
        skipAuthRedirect: true
      })
      user.value = data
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
    user,
    isAuthenticated,
    setSession,
    updateCredits,
    clearSession,
    login,
    register,
    fetchProfile
  }
})
