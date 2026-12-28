import { defineStore } from 'pinia'
import { ref } from 'vue'
import { usePreferencesStore } from './preferences'
import { ApiError, apiRequest, fetchCsrfToken, onSessionExpired, sessionChanged } from '../api/client'

export interface CurrentUser {
  id: number
  displayName: string
  email?: string | null
}

type AuthStatus = 'loading' | 'unauthenticated' | 'authenticated' | 'error'

export const useAuthStore = defineStore('auth', () => {
  const preferences = usePreferencesStore()
  const user = ref<CurrentUser | null>(null)
  const status = ref<AuthStatus>('loading')
  const expired = ref(false)
  let restoring: Promise<void> | undefined

  function clearSession(sessionExpired = false) {
    sessionChanged()
    preferences.reset()
    user.value = null
    expired.value = sessionExpired
    status.value = 'unauthenticated'
  }

  onSessionExpired(() => {
    if (status.value === 'authenticated') clearSession(true)
  })

  function restore(): Promise<void> {
    if (restoring) return restoring
    status.value = 'loading'
    user.value = null
    preferences.reset()
    restoring = (async () => {
      try {
        const identity = await apiRequest<CurrentUser>('/users/me', { sessionExpiry: false, cache: 'no-store' })
        sessionChanged()
        // Covers both a local sign-in and a new document reached after Google OAuth.
        await fetchCsrfToken().catch(() => undefined)
        await preferences.load()
        user.value = identity
        expired.value = false
        status.value = 'authenticated'
      } catch (error) {
        if (error instanceof ApiError && error.problem.status === 401) clearSession()
        else {
          preferences.reset()
          user.value = null
          status.value = 'error'
        }
      } finally {
        restoring = undefined
      }
    })()
    return restoring
  }

  function login(username: string, password: string) {
    return passwordLogin('/auth/dev-login', username, password)
  }

  function judgeLogin(password: string) {
    return passwordLogin('/auth/judge-login', 'judge', password)
  }

  async function passwordLogin(path: '/auth/dev-login' | '/auth/judge-login', username: string, password: string) {
    await apiRequest(path, {
      method: 'POST', body: new URLSearchParams({ username, password }), sessionExpiry: false,
    })
    sessionChanged()
    await restore()
  }

  async function logout() {
    await apiRequest('/auth/logout', { method: 'POST' })
    clearSession()
    await fetchCsrfToken().catch(() => undefined)
  }

  return { user, status, expired, restore, login, judgeLogin, logout }
})
