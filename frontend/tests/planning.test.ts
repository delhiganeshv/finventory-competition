import { webcrypto } from 'node:crypto'
import { createApp, nextTick, type App, type Component } from 'vue'
import { createPinia } from 'pinia'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { apiRequest, ApiError } from '../src/api/client'
import { usePreferencesStore } from '../src/stores/preferences'
import { categories } from '../src/features/categories/categories'
import BudgetsView from '../src/features/planning/BudgetsView.vue'
import DebtsView from '../src/features/debts/DebtsView.vue'
import InvestmentsView from '../src/features/investments/InvestmentsView.vue'
import GoalsView from '../src/features/planning/GoalsView.vue'

vi.mock('vue-router', async actual => ({
  ...await actual<typeof import('vue-router')>(), useRoute: () => ({ query: {} }),
}))

vi.mock('../src/api/client', async original => ({
  ...await original<typeof import('../src/api/client')>(), apiRequest: vi.fn(),
}))

const request = vi.mocked(apiRequest)
const host = document.createElement('div')
let app: App

beforeEach(() => {
  vi.stubGlobal('crypto', webcrypto)
  document.body.appendChild(host)
  HTMLDialogElement.prototype.showModal = function () { this.open = true }
  HTMLDialogElement.prototype.close = function () { this.open = false }
})

afterEach(() => {
  vi.unstubAllGlobals()
  app.unmount()
  host.remove()
  Reflect.deleteProperty(HTMLDialogElement.prototype, 'showModal')
  Reflect.deleteProperty(HTMLDialogElement.prototype, 'close')
  vi.restoreAllMocks()
  vi.resetAllMocks()
})

function mount(view: Component) {
  const pinia = createPinia()
  usePreferencesStore(pinia).current = { reportingCurrency: 'INR', timezone: 'Asia/Kolkata',
    appearance: 'SYSTEM', accent: '#005151', language: 'en', locale: 'en-IN', onboardingCompleted: true }
  app = createApp(view).use(pinia)
  app.mount(host)
}

function click(label: string) {
  const button = [...host.querySelectorAll('button')].find(item => item.textContent.trim() === label && !item.disabled)
  if (!button) throw Error('Missing action ' + label)
  button.click()
}

function input(selector: string, value: string) {
  const field = host.querySelector<HTMLInputElement>(selector)!
  field.value = value
  field.dispatchEvent(new Event('input'))
}

const submit = () => host.querySelector('form')!.dispatchEvent(new Event('submit', { cancelable: true }))
const amount = '[inputmode=decimal]'

it('loads the selected month, renders uncapped usage and confirms versioned deletion', async () => {
  const expenses = vi.spyOn(categories, 'list').mockResolvedValue([])
  const budget = { id: 1, month: '2025-02', version: 3, amount: '20', currency: 'INR', categoryName: 'Dining',
    categoryId: 2, utilized: '25.01', overspent: '5.01', remaining: '-5.01', percentage: '125.05' }
  request.mockResolvedValueOnce({ items: [], totalElements: 0 }).mockResolvedValueOnce({ items: [budget], totalElements: 1 }).mockResolvedValueOnce(undefined).mockResolvedValueOnce({ items: [], totalElements: 0 })
  mount(BudgetsView)
  await vi.waitFor(() => expect(host.textContent).toContain('No budgets'))
  input('input[type=month]', '2025-02')
  await vi.waitFor(() => expect(host.textContent).toContain('125.05%'))
  expect(request).toHaveBeenCalledWith('/budgets?month=2025-02&page=0&size=100', expect.anything())
  expect(expenses).toHaveBeenCalledWith('EXPENSE', false, expect.any(AbortSignal))
  expect(host.textContent).toContain('Overspent')
  click('Delete')
  await nextTick()
  expect(request).toHaveBeenCalledTimes(2)
  submit()
  await vi.waitFor(() => expect(request).toHaveBeenCalledWith('/budgets/1?version=3', { method: 'DELETE' }))
})

it('rejects excessive precision and preserves decimal strings and retry identity after an uncertain contribution', async () => {
  const goal = { id: 11, version: 1, name: 'Holiday', currency: 'INR', target: '10', saved: '0',
    percentage: '0', remaining: '10', completed: false, archived: false }
  const page = { items: [goal], page: 0, size: 20, totalElements: 1 }
  request.mockResolvedValueOnce(page).mockRejectedValueOnce(new Error('offline')).mockResolvedValueOnce({})
    .mockResolvedValueOnce({ ...page, items: [{ ...goal, completed: true, saved: '12.5', percentage: '125', remaining: '0' }] })
  mount(GoalsView)
  await vi.waitFor(() => expect(host.textContent).toContain('Holiday'))
  click('Contribute')
  await nextTick()
  input(amount, '12.501')
  await nextTick()
  submit()
  await nextTick()
  expect(host.querySelector('[role=alert]')).toBeTruthy()
  expect(request).toHaveBeenCalledTimes(1)
  input(amount, '12.50')
  await nextTick()
  submit()
  await vi.waitFor(() => expect(request).toHaveBeenCalledTimes(2))
  await vi.waitFor(() => expect(host.textContent).toContain('Refresh'))
  submit()
  await vi.waitFor(() => expect(host.textContent).toContain('125%'))
  expect(request.mock.calls[1]![0]).toBe('/goals/11/entries')
  const attempt = request.mock.calls[1]![1]!
  expect(attempt.json).toMatchObject({ amount: '12.50', kind: 'CONTRIBUTION', version: 1 })
  expect(attempt.headers).toEqual({ 'Idempotency-Key': expect.any(String) })
  expect(request.mock.calls[2]![1]).toEqual(attempt)
})

it('shows archived history with read-only controls and handles a retryable failure', async () => {
  const goal = { id: 5, name: 'Course', currency: 'INR', target: '15', saved: '5', percentage: '33.33',
    remaining: '10', archived: true }
  request.mockResolvedValueOnce({ items: [], totalElements: 0 })
    .mockResolvedValueOnce({ items: [goal], totalElements: 1 })
    .mockRejectedValueOnce(new ApiError({ status: 500 }))
    .mockResolvedValueOnce({ items: [{ id: 2, date: '2025-02-01', amount: '1', kind: 'WITHDRAWAL' }], totalElements: 1 })
  mount(GoalsView)
  await vi.waitFor(() => expect(host.querySelector('.spinner-border')).toBeNull())
  const filter = host.querySelector('select')!
  filter.selectedIndex = 1
  filter.dispatchEvent(new Event('change'))
  await vi.waitFor(() => expect(host.textContent).toContain('Course'))
  expect(host.textContent).not.toMatch(/Contribute|Withdraw|Edit/)
  click('History')
  await vi.waitFor(() => expect(host.querySelector('[role=alert]')).toBeTruthy())
  click('Try again')
  await vi.waitFor(() => expect(host.textContent).toContain('Withdrawal'))
})

it('shows incomplete positions and sends exact fractional trade strings with a stable retry key', async () => {
  const asset = { id: 8, type: 'ETF', name: 'Example', currency: 'USD', quantity: '0.25',
    cost: '0', realized: '0', average: '0', value: null, price: null, rate: null, history: [] }
  request.mockResolvedValueOnce({ currency: 'INR', holdings: [asset], allocation: {}, value: null })
    .mockResolvedValueOnce([]).mockResolvedValueOnce({ items: [{ id: 9, type: 'BANK', name: 'Cash', balance: '100', currency: 'INR' }], totalElements: 1 })
    .mockRejectedValue(new Error('offline'))
  mount(InvestmentsView)
  await vi.waitFor(() => expect(host.textContent).toContain('Example'))
  expect(host.textContent).toContain('Missing price')
  expect(host.textContent).toContain('Missing rate')
  click('Buy')
  await nextTick()
  const select = host.querySelector<HTMLSelectElement>('dialog select')!
  select.value = '9'
  select.dispatchEvent(new Event('change'))
  await nextTick()
  const fields = host.querySelectorAll<HTMLInputElement>('dialog input[inputmode=decimal]')
  for (const [i, value] of ['0.000000000125', '0', '81.125', '12345678.987654321123'].entries()) {
    fields[i]!.value = value
    fields[i]!.dispatchEvent(new Event('input'))
  }
  submit()
  await vi.waitFor(() => expect(host.querySelector('[role=alert]')).toBeTruthy())
  submit()
  await nextTick()
  const writes = request.mock.calls.filter(([url]) => url.endsWith('/trades'))
  expect(writes).toHaveLength(2)
  expect(writes[0]).toEqual(writes[1])
  expect(writes[0]![1]?.json).toMatchObject({ side: 'BUY', accountId: 9, quantity: '0.000000000125',
    rate: '81.125', unitPrice: '12345678.987654321123', fees: '0' })
})

it('filters borrowed and lent debts and posts interest without changing principal on retry', async () => {
  const debt = { id: 4, version: 0, title: 'Sample loan', type: 'BORROWED', currency: 'INR',
    principal: '500', outstanding: '300', interest: '2', progress: '40', status: 'OVERDUE',
    date: '2025-01-01', dueDate: '2025-02-01', history: [] }
  const book = { items: [debt, { ...debt, id: 8, title: 'Receivable', type: 'LENT', status: 'SETTLED',
    outstanding: '0', progress: '100' }], totals: [{ currency: 'INR', borrowed: '300', lent: '0' }] }
  const post = vi.fn().mockRejectedValueOnce(new Error('offline')).mockResolvedValueOnce(undefined)
  request.mockImplementation(async (url, init) => {
    if (init?.method === 'POST') return post()
    if (url === '/debts') return book
    if (url.startsWith('/accounts')) return { items: [{ id: 1, name: 'Cash', currency: 'INR', balance: '900' }], totalElements: 1 }
    if (url.startsWith('/categories')) return { items: [{ id: 21, name: 'Interest charge' }], totalElements: 1 }
    return []
  })
  mount(DebtsView)
  await vi.waitFor(() => expect(host.textContent).toContain('Receivable'))
  const status = host.querySelector<HTMLSelectElement>('[aria-label="Debt status"]')!
  status.value = 'OVERDUE'
  status.dispatchEvent(new Event('change'))
  await nextTick()
  expect(host.textContent).not.toContain('Receivable')
  click('Record payment')
  await nextTick()
  input('form input[inputmode=decimal]', '0')
  input('form label:nth-of-type(4) input', '2.05')
  await nextTick()
  const category = host.querySelector<HTMLOptionElement>('form option[value="21"]')!.closest('select')!
  category.value = '21'
  category.dispatchEvent(new Event('change'))
  await nextTick()
  submit()
  await vi.waitFor(() => expect(host.querySelector('[role=alert]')).toBeTruthy())
  submit()
  await vi.waitFor(() => expect(post).toHaveBeenCalledTimes(2))
  const writes = request.mock.calls.filter(([path]) => path.endsWith('/settlements'))
  expect(writes[0][0]).toBe('/debts/4/settlements')
  expect(writes[0][1]?.json).toMatchObject({ accountId: 1, categoryId: 21, principal: '0', interest: '2.05' })
  expect(writes[0][1]?.headers).toEqual(writes[1][1]?.headers)
})
