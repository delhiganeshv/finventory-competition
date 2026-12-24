import { afterEach, describe, expect, it, vi } from 'vitest'
import { createPinia } from 'pinia'
import { createMemoryHistory } from 'vue-router'
import { apiRequest } from '../src/api/client'
import { createAppRouter } from '../src/router'
import { useAuthStore } from '../src/stores/auth'

const user = { id: 1, displayName: 'Demo One', email: null }
const token = { headerName: 'X-CSRF-TOKEN', token: 'test' }
const json = (data: unknown, status = 200) => new Response(JSON.stringify(data), { status, headers: { 'Content-Type': 'application/json' } })
const noContent = () => new Response(null, { status: 204 })

afterEach(() => vi.unstubAllGlobals())

describe('session and navigation', () => {
  it('protects direct routes, restores sessions, handles unknown paths and rejects guest routes for authenticated users', async () => {
    const fetch = vi.fn().mockResolvedValueOnce(json({}, 401)).mockResolvedValueOnce(json(user)).mockResolvedValueOnce(json(token))
    vi.stubGlobal('fetch', fetch)
    const pinia = createPinia()
    const auth = useAuthStore(pinia)
    const router = createAppRouter(pinia, createMemoryHistory())
    await router.push('/dashboard')
    expect(router.currentRoute.value.name).toBe('sign-in')
    expect(auth.status).toBe('unauthenticated')
    await auth.restore()
    await router.push('/unknown')
    expect(router.currentRoute.value.name).toBe('not-found')
    await router.push('/sign-in')
    expect(router.currentRoute.value.name).toBe('dashboard')
    expect(auth.user).toEqual(user)
  })

  it('distinguishes network failure and unauthenticated responses, then recovers', async () => {
    const fetch = vi.fn().mockRejectedValueOnce(new TypeError('offline')).mockResolvedValueOnce(json(user)).mockResolvedValueOnce(json(token))
    vi.stubGlobal('fetch', fetch)
    const pinia = createPinia()
    const auth = useAuthStore(pinia)
    const router = createAppRouter(pinia, createMemoryHistory())
    await router.push('/')
    expect(auth.status).toBe('error')
    expect(auth.user).toBeNull()
    await auth.restore()
    expect(auth.status).toBe('authenticated')
  })

  it('rotates CSRF after local login/logout and clears user on a protected API 401', async () => {
    const fetch = vi.fn()
      .mockResolvedValueOnce(json({}, 401))
      .mockResolvedValueOnce(json(token)).mockResolvedValueOnce(noContent())
      .mockResolvedValueOnce(json(user)).mockResolvedValueOnce(json(token))
      .mockResolvedValueOnce(json({}, 401))
      .mockResolvedValueOnce(json(token)).mockResolvedValueOnce(noContent())
      .mockResolvedValueOnce(json(user)).mockResolvedValueOnce(json(token))
      .mockResolvedValueOnce(json(token)).mockResolvedValueOnce(noContent()).mockResolvedValueOnce(json(token))
    vi.stubGlobal('fetch', fetch)
    const auth = useAuthStore(createPinia())
    await auth.restore()
    await auth.login('demo-one', 'test-value')
    expect(auth.status).toBe('authenticated')
    await expect(apiRequest('/users/me')).rejects.toThrow()
    expect(auth.status).toBe('unauthenticated')
    expect(auth.expired).toBe(true)
    expect(auth.user).toBeNull()
    await auth.login('demo-one', 'test-value')
    await auth.logout()
    expect(auth.expired).toBe(false)
    expect(auth.status).toBe('unauthenticated')
    expect(auth.user).toBeNull()
    expect(fetch.mock.calls.slice(-3).map(call => call[0])).toEqual(['/api/v1/auth/csrf', '/api/v1/auth/logout', '/api/v1/auth/csrf'])
  })
})
