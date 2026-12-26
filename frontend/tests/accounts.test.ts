import { createApp, nextTick } from 'vue'
import { createPinia } from 'pinia'
import { afterEach, expect, it, vi } from 'vitest'
import AccountDialog from '../src/features/accounts/AccountDialog.vue'
import { accounts, positionLabel, type Account } from '../src/features/accounts/accounts'
import { usePreferencesStore } from '../src/stores/preferences'

const example: Account = {
  id: 4, name: 'Holiday', type: 'CREDIT_CARD', balance: '-20', projectedBalance: '-20', creditLimit: '100', currency: 'USD',
  icon: null, color: null, archived: false, version: 3, openingBalance: '-20', openingDate: '2025-01-01',
  canCorrectOpening: true,
}

afterEach(() => {
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
})

it('labels debt and card credits without changing the signed position', () => {
  expect(positionLabel(example)).toMatch(/ow/i)
  expect(positionLabel({ ...example, balance: '0' })).toMatch(/paid/i)
  expect(positionLabel({ ...example, balance: '20' })).toBe('Credit balance')
  expect(positionLabel({ ...example, type: 'INVESTMENT' })).toMatch(/cash/)
})

it('retains a key after a lost response, validates precision and rotates the key for changed inputs', async () => {
  const pinia = createPinia()
  usePreferencesStore(pinia).current = {
    reportingCurrency: 'JPY', timezone: 'Pacific/Kiritimati', accent: '#005151',
    language: 'en', locale: 'en-IN', appearance: 'LIGHT', onboardingCompleted: true,
  }
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date('2026-01-01T15:00:00Z'))
  const root = document.createElement('div')
  const create = vi.spyOn(accounts, 'create').mockRejectedValue(new TypeError('lost response'))
  const app = createApp(AccountDialog, { mode: 'create' })
  app.use(pinia).mount(root)
  const modal = root.querySelector('dialog')!
  modal.showModal = () => { modal.open = true }
  const form = root.querySelector('form')!
  const set = (selector: string, text: string) => {
    const input = root.querySelector<HTMLInputElement>(selector)!
    input.value = text
    input.dispatchEvent(new Event('input'))
  }
  try {
    await nextTick()
    expect(root.querySelector('input[type=date]')?.getAttribute('max')).toBe('2026-01-02')
    expect(root.querySelector<HTMLInputElement>('input[maxlength="21"]')?.value).toBe('0')
    set('input[maxlength="80"]', 'Cash')
    set('input[maxlength="21"]', '1.5')
    form.dispatchEvent(new Event('submit'))
    await nextTick()
    expect(create).not.toHaveBeenCalled()
    expect(root.querySelector('[role=alert]')).toBeTruthy()
    set('input[maxlength="21"]', '1')
    for (const name of ['Cash', 'Cash', 'Other']) {
      set('input[maxlength="80"]', name)
      form.dispatchEvent(new Event('submit'))
      await nextTick()
      await nextTick()
    }
    expect(create).toHaveBeenCalledTimes(3)
    const [first, retry, next] = create.mock.calls
    expect(first[0]).toMatchObject({ currency: 'JPY', openingDate: '2026-01-02', openingBalance: '1' })
    expect(first[1]).toEqual(expect.stringMatching(/^[a-f0-9-]{36}$/))
    expect(retry[1]).toBe(first[1])
    expect(next[1]).not.toBe(first[1])
  } finally {
    app.unmount()
    vi.useRealTimers()
  }
})

it('uses versioned requests with only fields belonging to the selected operation', async () => {
  const fetch = vi.fn(async (url: string) => new Response(JSON.stringify(url.endsWith('/csrf')
    ? { headerName: 'X-CSRF-TOKEN', token: 'test' } : example)))
  vi.stubGlobal('fetch', fetch)
  await accounts.edit(4, { version: 3, name: 'Travel', icon: 'card', color: null, creditLimit: '250' })
  await accounts.correct(4, { version: 4, openingBalance: '0', openingDate: '2025-05-01' })
  await accounts.archive({ ...example, version: 5 })
  await accounts.archive({ ...example, version: 6, archived: true })
  const calls = fetch.mock.calls as unknown as [string, RequestInit][]
  expect(calls.filter(([path]) => path.includes('/accounts/')).map(([path, options]) =>
    [path, options.method, JSON.parse(String(options.body))])).toEqual([
    ['/api/v1/accounts/4', 'PUT', { version: 3, name: 'Travel', icon: 'card', color: null, creditLimit: '250' }],
    ['/api/v1/accounts/4/opening-balance', 'PUT', { version: 4, openingBalance: '0', openingDate: '2025-05-01' }],
    ['/api/v1/accounts/4/archive', 'POST', { version: 5 }],
    ['/api/v1/accounts/4/restore', 'POST', { version: 6 }],
  ])
})
