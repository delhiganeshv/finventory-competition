import { beforeEach, afterEach, describe, expect, it, vi } from 'vitest'
import { createPinia } from 'pinia'
import { createApp } from 'vue'
import LoginView from '../src/features/auth/LoginView.vue'
import { createMemoryHistory } from 'vue-router'
import { apiRequest } from '../src/api/client'
import { createAppRouter } from '../src/router'
import { usePreferencesStore } from '../src/stores/preferences'
import { useAppearance } from '../src/composables/useAppearance'
import { useAuthStore } from '../src/stores/auth'

const completed = { reportingCurrency: 'INR', timezone: 'Asia/Kolkata', appearance: 'SYSTEM' as const, accent: '#005151', onboardingCompleted: true }
const user = { id: 1, displayName: 'Demo One', email: null }
const token = { headerName: 'X-CSRF-TOKEN', token: 'test' }
const json = (data: unknown, status = 200) => new Response(JSON.stringify(data), { status, headers: { 'Content-Type': 'application/json' } })
const noContent = () => new Response(null, { status: 204 })

beforeEach(() => vi.stubGlobal('matchMedia', () => ({ matches: false, addEventListener: vi.fn() })))
afterEach(() => vi.unstubAllGlobals())

describe('session and navigation', () => {
  it.each([
    ['local', 'Development sign-in'],
    ['judge', 'Judge sign-in'],
    ['google', 'Sign-in is temporarily unavailable.'],
    ['unavailable', 'Sign-in is temporarily unavailable.'],
  ])('shows only the active sign-in form (%s)', async (method, message) => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(json({ method })))
    const root = document.createElement('div')
    const app = createApp(LoginView).use(createPinia())
    app.mount(root)
    try {
      await vi.waitFor(() => expect(root.textContent).toContain(message))
      expect(root.querySelector('form') !== null).toBe(method === 'local' || method === 'judge')
      expect(root.querySelector('select') !== null).toBe(method === 'local')
      expect(root.querySelector('a[href*="google"]')).toBeNull()
    } finally {
      app.unmount()
    }
  })

  it('recovers a lost completion response from the server without replaying the write', async () => {
    const initial = { ...completed, onboardingCompleted: false }
    const fetch = vi.fn().mockResolvedValueOnce(json(initial)).mockResolvedValueOnce(json(token))
      .mockResolvedValueOnce(json({}, 409)).mockResolvedValueOnce(json({ ...completed, reportingCurrency: 'USD' }))
    vi.stubGlobal('fetch', fetch)
    const preferences = usePreferencesStore(createPinia())
    await preferences.load()
    expect(await preferences.save(initial, true)).toBe(true)
    expect(preferences.current?.reportingCurrency).toBe('USD')
    expect(fetch.mock.calls.filter(([, init]) => init.method === 'POST')).toHaveLength(1)
  })

  it('synchronizes theme and accent only after a successful settings write', async () => {
    const settings = { ...completed, appearance: 'DARK' as const, accent: '#245CB0' }
    const fetch = vi.fn().mockResolvedValueOnce(json(completed))
      .mockResolvedValueOnce(json(token)).mockResolvedValueOnce(json({}, 400))
      .mockResolvedValueOnce(json(token)).mockResolvedValueOnce(json(settings))
    vi.stubGlobal('fetch', fetch)
    const preferences = usePreferencesStore(createPinia())
    await preferences.load()
    await expect(preferences.save(settings)).rejects.toThrow()
    expect(preferences.current).toEqual(completed)
    expect(preferences.saving).toBe(false)
    expect(useAppearance().appearance.value).toBe('system')
    await preferences.save(settings)
    expect(fetch.mock.calls.at(-1)?.[1].method).toBe('PUT')
    expect(useAppearance().appearance.value).toBe('dark')
    expect(useAppearance().accent.value).toBe(settings.accent)
    expect(JSON.parse(localStorage.getItem('finventory.appearance')!)).toEqual({ appearance: 'dark', accent: settings.accent })
  })

  it('gates first login, retries after failure, and bypasses completed onboarding', async () => {
    const initial = { ...completed, onboardingCompleted: false }
    const fetch = vi.fn()
      .mockResolvedValueOnce(json(user)).mockResolvedValueOnce(json(token)).mockResolvedValueOnce(json(initial))
      .mockResolvedValueOnce(json(token)).mockRejectedValueOnce(new TypeError('offline'))
      .mockResolvedValueOnce(json(token)).mockResolvedValueOnce(json(completed))
    vi.stubGlobal('fetch', fetch)
    const pinia = createPinia()
    const router = createAppRouter(pinia, createMemoryHistory())
    const preferences = usePreferencesStore(pinia)
    await router.push('/settings')
    expect(router.currentRoute.value.name).toBe('onboarding')
    await expect(preferences.save(initial, true)).rejects.toThrow()
    await router.push('/')
    expect(router.currentRoute.value.name).toBe('onboarding')
    await preferences.save(initial, true)
    expect(fetch.mock.calls.at(-1)?.[0]).toBe('/api/v1/users/me/onboarding/complete')
    expect(JSON.parse(fetch.mock.calls.at(-1)?.[1].body)).not.toHaveProperty('onboardingCompleted')
    await router.push('/settings')
    expect(router.currentRoute.value.name).toBe('settings')
    await router.push('/onboarding')
    expect(router.currentRoute.value.name).toBe('dashboard')
  })

  it('recovers from a failed preferences read and clears a previous identity on expiry', async () => {
    const dark = { ...completed, appearance: 'DARK', accent: '#675791', reportingCurrency: 'EUR' }
    const fetch = vi.fn()
      .mockResolvedValueOnce(json(user)).mockResolvedValueOnce(json(token)).mockResolvedValueOnce(json({}, 503))
      .mockResolvedValueOnce(json(user)).mockResolvedValueOnce(json(token)).mockResolvedValueOnce(json(dark))
      .mockResolvedValueOnce(json({}, 401))
      .mockResolvedValueOnce(json({ ...user, id: 2 })).mockResolvedValueOnce(json(token)).mockResolvedValueOnce(json(completed))
    vi.stubGlobal('fetch', fetch)
    const pinia = createPinia()
    const auth = useAuthStore(pinia)
    const prefs = usePreferencesStore(pinia)
    await auth.restore()
    expect(auth.status).toBe('error')
    expect(prefs.current).toBeNull()
    await auth.restore()
    expect(useAppearance().appearance.value).toBe('dark')
    expect(useAppearance().accent.value).toBe('#675791')
    await expect(apiRequest('/users/me')).rejects.toThrow()
    expect(prefs.current).toBeNull()
    expect(useAppearance().accent.value).toBeNull()
    await auth.restore()
    expect(auth.user?.id).toBe(2)
    expect(prefs.current).toEqual(completed)
    expect(useAppearance().appearance.value).toBe('system')
  })

  it('ignores an old mutation response after the session switches', async () => {
    const fetch = vi.fn().mockResolvedValueOnce(json(completed)).mockResolvedValueOnce(json(token))
    let release!: (response: Response) => void
    fetch.mockImplementationOnce(() => new Promise<Response>(resolve => { release = resolve }))
    vi.stubGlobal('fetch', fetch)
    const prefs = usePreferencesStore(createPinia())
    await prefs.load()
    const request = prefs.save({ ...completed, appearance: 'LIGHT' })
    await vi.waitFor(() => expect(fetch).toHaveBeenCalledTimes(3))
    prefs.reset()
    fetch.mockResolvedValueOnce(json(completed))
    await prefs.load()
    release(json({ ...completed, appearance: 'LIGHT' }))
    expect(await request).toBe(false)
    expect(prefs.current).toEqual(completed)
  })

  it('protects direct routes, restores sessions, handles unknown paths and rejects guest routes for authenticated users', async () => {
    const fetch = vi.fn().mockResolvedValueOnce(json({}, 401)).mockResolvedValueOnce(json(user)).mockResolvedValueOnce(json(token)).mockResolvedValueOnce(json(completed))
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
    const fetch = vi.fn().mockRejectedValueOnce(new TypeError('offline')).mockResolvedValueOnce(json(user)).mockResolvedValueOnce(json(token)).mockResolvedValueOnce(json(completed))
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
      .mockResolvedValueOnce(json(user)).mockResolvedValueOnce(json(token)).mockResolvedValueOnce(json(completed))
      .mockResolvedValueOnce(json({}, 401))
      .mockResolvedValueOnce(json(token)).mockResolvedValueOnce(noContent())
      .mockResolvedValueOnce(json(user)).mockResolvedValueOnce(json(token)).mockResolvedValueOnce(json(completed))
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
