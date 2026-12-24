import { createApp, nextTick } from 'vue'
import { createPinia } from 'pinia'
import { createMemoryHistory } from 'vue-router'
import { afterEach, expect, it, vi } from 'vitest'
import App from '../src/App.vue'
import { createAppRouter } from '../src/router'
import { useAuthStore } from '../src/stores/auth'
import { usePreferencesStore } from '../src/stores/preferences'

const defaults = {
  reportingCurrency: 'INR', timezone: 'Asia/Kolkata', language: 'en', locale: 'en-IN',
  appearance: 'SYSTEM', accent: '#005151', onboardingCompleted: false,
}
const token = { headerName: 'X-CSRF-TOKEN', token: 'test' }
const json = (value: unknown, status = 200) => new Response(JSON.stringify(value), { status })
const app = createApp(App)
const root = document.createElement('div')

afterEach(() => {
  app.unmount()
  root.remove()
  vi.unstubAllGlobals()
})

it('keeps drafts on failure and reveals the dashboard only after completion is confirmed', async () => {
  vi.stubGlobal('matchMedia', () => ({ matches: false, addEventListener: vi.fn() }))
  const fetch = vi.fn().mockResolvedValueOnce(json({ id: 1, displayName: 'Demo One' }))
    .mockResolvedValueOnce(json(token)).mockResolvedValueOnce(json(defaults))
    .mockResolvedValueOnce(json(token)).mockResolvedValueOnce(json({}, 400))
    .mockResolvedValueOnce(json(token)).mockRejectedValueOnce(new TypeError('offline'))
    .mockResolvedValueOnce(json(token))
  let resolve!: (result: Response) => void
  fetch.mockImplementationOnce(() => new Promise<Response>(done => { resolve = done }))
  vi.stubGlobal('fetch', fetch)
  const pinia = createPinia()
  const router = createAppRouter(pinia, createMemoryHistory())
  document.body.append(root)
  app.use(pinia).use(router).mount(root)
  await router.isReady()
  await nextTick()
  expect(router.currentRoute.value.name).toBe('onboarding')
  const currency = root.querySelector('select')!
  currency.value = 'USD'
  currency.dispatchEvent(new Event('change'))
  const submit = root.querySelector<HTMLButtonElement>('button[type=submit]')!
  submit.click()
  await vi.waitFor(() => expect(root.querySelector('[role=alert]')?.textContent).toMatch(/currency/))
  expect(currency.value).toBe('USD')
  submit.click()
  await vi.waitFor(() => expect(root.querySelector('[role=alert]')?.textContent).toMatch(/connection/))
  expect(usePreferencesStore(pinia).current).toEqual(defaults)
  submit.click()
  await vi.waitFor(() => expect(fetch).toHaveBeenCalledTimes(9))
  expect(submit.disabled).toBe(true)
  expect(router.currentRoute.value.name).toBe('onboarding')
  resolve(json({ ...defaults, reportingCurrency: 'USD', onboardingCompleted: true }))
  await vi.waitFor(() => expect(router.currentRoute.value.name).toBe('dashboard'))
  expect(useAuthStore(pinia).user?.id).toBe(1)
  expect(usePreferencesStore(pinia).current?.reportingCurrency).toBe('USD')
})
