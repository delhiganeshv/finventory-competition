import { createApp, nextTick, type Component } from 'vue'
import { ApiError } from '../src/api/client'
import { createPinia } from 'pinia'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import TransactionDialog from '../src/features/transactions/TransactionDialog.vue'
import TransactionsView from '../src/features/transactions/TransactionsView.vue'
import { transactions, type Entry } from '../src/features/transactions/transactions'
import { accounts, type Account } from '../src/features/accounts/accounts'
import { categories, type Category } from '../src/features/categories/categories'
import { usePreferencesStore } from '../src/stores/preferences'

const first = { id: 1, name: 'Cash', openingDate: '2025-01-01', currency: 'USD' } as Account
const second = { id: 2, name: 'Wallet', openingDate: '2026-01-02', currency: 'JPY' } as Account
const lunch = { id: 7, type: 'EXPENSE', name: 'Lunch', parentName: 'Meals' } as Category
const salary = { id: 9, type: 'INCOME', name: 'Salary' } as Category
const root = document.createElement('div')
let app: ReturnType<typeof createApp>

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date('2026-01-01T15:00:00Z'))
  Object.defineProperty(HTMLDialogElement.prototype, 'showModal', {
    configurable: true, value() { this.open = true },
  })
  Object.defineProperty(HTMLDialogElement.prototype, 'close', {
    configurable: true, value() { this.open = false },
  })
  vi.spyOn(accounts, 'list').mockResolvedValue({ items: [first, second], totals: [], totalElements: 2, page: 0, size: 12 })
  vi.spyOn(categories, 'list').mockImplementation(async type => [type === 'EXPENSE' ? lunch : salary])
})

afterEach(() => {
  if (root.hasChildNodes()) app.unmount()
  Reflect.deleteProperty(HTMLDialogElement.prototype, 'showModal')
  Reflect.deleteProperty(HTMLDialogElement.prototype, 'close')
  vi.useRealTimers()
  vi.restoreAllMocks()
})

async function mount(component: Component, saved = vi.fn()) {
  const pinia = createPinia()
  usePreferencesStore(pinia).current = { reportingCurrency: 'USD', timezone: 'Pacific/Kiritimati',
    appearance: 'SYSTEM', accent: '#005151', language: 'en', locale: 'en-IN', onboardingCompleted: true }
  app = createApp(component, { onSaved: saved })
  app.use(pinia)
  app.component('RouterLink', { template: '<a><slot /></a>' })
  app.mount(root)
  await vi.waitFor(() => expect(root.querySelector('.form-select, [role=alert], button.columns, dialog a')).toBeTruthy())
}

function input(selector: string, value: string) {
  const el = root.querySelector<HTMLInputElement>(selector)!
  el.value = value
  el.dispatchEvent(new Event(el.tagName === 'SELECT' ? 'change' : 'input'))
}
const submit = () => root.querySelector('form')!.dispatchEvent(new Event('submit'))
const amount = 'input[inputmode=decimal]'
const title = 'input[maxlength="120"]'
function draft() {
  input(title, 'Lunch')
  input(amount, '1.20')
  input('label:has(option[value="7"]) select', '7')
}

it('uses the owner date, clears incompatible children and revalidates currency and opening date', async () => {
  const post = vi.spyOn(transactions, 'create')
  await mount(TransactionDialog)
  expect(root.textContent).toContain('Meals / Lunch')
  const day = root.querySelector<HTMLInputElement>('input[type=date]')!
  expect(day.value).toBe('2026-01-02')
  draft()
  input('input[type=date]', '2026-01-01')
  input('select', '2')
  await nextTick()
  expect(day.min).toBe('2026-01-02')
  expect(day.getAttribute('aria-invalid')).toBe('true')
  expect(root.querySelector(amount)?.getAttribute('aria-invalid')).toBe('true')
  expect(root.textContent).toContain('JPY')
  submit()
  expect(post).not.toHaveBeenCalled()
  root.querySelectorAll('button[aria-pressed]')[1]!.dispatchEvent(new Event('click'))
  await nextTick()
  expect(root.textContent).toContain('Salary')
  expect(root.textContent).not.toContain('Meals / Lunch')
  expect(root.querySelectorAll('select')[1]!.selectedIndex).toBe(0)
})

it('keeps draft strings, guards in-flight saves and reuses only matching uncertain keys', async () => {
  const post = vi.spyOn(transactions, 'create').mockRejectedValue(new Error('lost reply'))
  await mount(TransactionDialog)
  draft()
  submit()
  submit()
  await nextTick()
  await nextTick()
  expect(post).toHaveBeenCalledTimes(1)
  expect(root.querySelector('[role=alert]')?.textContent).toContain('Retry')
  expect(post.mock.calls[0]![0]).toMatchObject({ type: 'EXPENSE', amount: '1.20', categoryId: 7, title: 'Lunch' })
  for (const value of ['1.2', '1.21', '1.20']) {
    input(amount, value)
    submit()
    await nextTick()
    await nextTick()
  }
  const keys = post.mock.calls.map(call => call[1])
  expect(keys).toHaveLength(4)
  expect(keys[0]).toBe(keys[1])
  expect(keys[1]).not.toBe(keys[2])
  expect(keys[3]).toBe(keys[0])
})

it('links users with empty account or category choices to management', async () => {
  vi.mocked(accounts.list).mockResolvedValueOnce({ items: [], totals: [], page: 0, size: 12, totalElements: 0 })
  await mount(TransactionDialog)
  expect(root.textContent).toContain('Manage accounts')
  expect(root.querySelector('form')).toBeNull()
  app.unmount()
  vi.mocked(categories.list).mockResolvedValue([])
  await mount(TransactionDialog)
  expect(root.textContent).toContain('Manage categories')
  expect(root.querySelector<HTMLButtonElement>('form button:last-child.btn-primary:disabled')).toBeTruthy()
})

it('posts income with the selected category and preserves the draft on validation errors', async () => {
  const post = vi.spyOn(transactions, 'create')
    .mockRejectedValueOnce(new ApiError({ status: 400, code: 'VALIDATION_FAILED' }))
    .mockResolvedValueOnce({ id: 33, type: 'INCOME' } as Entry)
  const saved = vi.fn()
  await mount(TransactionDialog, saved)
  root.querySelectorAll<HTMLButtonElement>('button[aria-pressed]')[1]!.click()
  await nextTick()
  input(title, 'Invoice')
  input(amount, '333.33')
  input('label:has(option[value="9"]) select', '9')
  submit()
  await nextTick()
  await nextTick()
  expect(root.querySelector<HTMLInputElement>(title)?.value).toBe('Invoice')
  expect(root.querySelector('[role=alert]')?.textContent).toContain('Check')
  input(amount, '333.30')
  submit()
  await vi.waitFor(() => expect(saved).toHaveBeenCalledOnce())
  expect(post.mock.calls[1]![0]).toMatchObject({ type: 'INCOME', amount: '333.30', categoryId: 9 })
})

it('discards a late success after leaving the authenticated view', async () => {
  const saved = vi.fn()
  let finish!: (entry: Entry) => void
  const post = vi.spyOn(transactions, 'create').mockImplementation(() => new Promise(resolve => { finish = resolve }))
  await mount(TransactionDialog, saved)
  draft()
  submit()
  app.unmount()
  expect(post.mock.calls[0]![2].aborted).toBe(true)
  finish({ id: 1 } as Entry)
  await nextTick()
  expect(saved).not.toHaveBeenCalled()
})

it('recovers history on demand and distinguishes a signed opening from cash flow', async () => {
  const list = vi.spyOn(transactions, 'list').mockRejectedValueOnce(new Error('offline')).mockResolvedValue({
    items: [{ id: 10, type: 'OPENING_BALANCE', signedAmount: '-12.5', date: '2025-01-01',
      currency: 'USD', accountName: 'Card' } as Entry], page: 0, size: 20, totalElements: 21,
  })
  await mount(TransactionsView)
  root.querySelector<HTMLButtonElement>('[role=alert] button')!.click()
  await vi.waitFor(() => expect(root.textContent).toContain('Opening balance'))
  expect(root.textContent).toMatch(/-USD\s*12\.50/)
  root.querySelector<HTMLButtonElement>('nav button:last-child')!.click()
  await nextTick()
  expect(list.mock.calls[2]![0]).toBe(1)
})
