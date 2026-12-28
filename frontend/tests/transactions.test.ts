import { createApp, nextTick, type Component } from 'vue'
import * as client from '../src/api/client'
import { ApiError } from '../src/api/client'
import { createPinia } from 'pinia'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import TransactionDialog from '../src/features/transactions/TransactionDialog.vue'
import TransactionsView from '../src/features/transactions/TransactionsView.vue'
import { tags, transactions, type Entry } from '../src/features/transactions/transactions'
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
  vi.spyOn(tags, 'list').mockResolvedValue([])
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

async function mount(component: Component, saved = vi.fn(), recurring = false) {
  const pinia = createPinia()
  usePreferencesStore(pinia).current = { reportingCurrency: 'USD', timezone: 'Pacific/Kiritimati',
    appearance: 'SYSTEM', accent: '#005151', language: 'en', locale: 'en-IN', onboardingCompleted: true }
  app = createApp(component, { onSaved: saved, recurring })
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

it('filters both sides, rechecks the later opening and keys retries by destination and kind', async () => {
  const bank = { ...first, type: 'BANK' } as Account
  const card = { ...bank, id: 3, name: 'Card', type: 'CREDIT_CARD' } as Account
  const cash = { ...bank, id: 4, name: 'Savings', type: 'CASH', openingDate: '2026-01-02' } as Account
  const wallet = { ...bank, id: 5, name: 'Wallet', type: 'WALLET' } as Account
  vi.mocked(accounts.list).mockResolvedValue({ items: [card, bank, second, cash, wallet], totals: [],
    totalElements: 5, page: 0, size: 12 })
  const post = vi.spyOn(transactions, 'create').mockRejectedValue(new Error('offline'))
  await mount(TransactionDialog)
  const buttons = root.querySelectorAll<HTMLButtonElement>('button[aria-pressed]')
  buttons[2]!.click()
  await nextTick()
  const destination = 'select[name=destination]'
  const options = () => Array.from(root.querySelectorAll<HTMLOptionElement>(destination + ' option:enabled'), o => o.value)
  expect(options()).toEqual(['2', '4', '5'])
  expect(root.querySelector('select option[value="3"]')).toBeNull()
  expect(root.textContent).not.toContain('Meals / Lunch')
  input(title, 'Move')
  input(amount, '3.50')
  input(destination, '4')
  input('input[type=date]', '2026-01-01')
  await nextTick()
  expect(root.querySelector<HTMLInputElement>('input[type=date]')!.min).toBe('2026-01-02')
  submit()
  expect(post).not.toHaveBeenCalled()
  input('input[type=date]', '2026-01-02')
  for (const value of ['4', '5', '4']) {
    input(destination, value)
    submit()
    await nextTick()
    await nextTick()
  }
  expect(post.mock.calls[0]![0]).toMatchObject({ type: 'TRANSFER', accountId: 1, destinationAccountId: 4 })
  expect(post.mock.calls[0]![0]).not.toHaveProperty('categoryId')
  expect(post.mock.calls[0]![1]).not.toBe(post.mock.calls[1]![1])
  expect(post.mock.calls[0]![1]).toBe(post.mock.calls[2]![1])
  input(destination, '2')
  await nextTick()
  input('input[placeholder="Use dated rate"]', '100')
  input('input[placeholder="Calculate on save"]', '350')
  submit()
  await nextTick()
  expect(post.mock.calls[3]![0]).toMatchObject({ type: 'TRANSFER', destinationAccountId: 2, rate: '100', destinationAmount: '350' })
  await nextTick()
  buttons[3]!.click()
  await nextTick()
  expect(options()).toEqual(['3'])
  submit()
  expect(post).toHaveBeenCalledTimes(4)
  input(destination, '3')
  submit()
  await nextTick()
  expect(post.mock.calls[4]![0]).toMatchObject({ type: 'CREDIT_CARD_REPAYMENT', accountId: 1, destinationAccountId: 3 })
  input('select', '2')
  await nextTick()
  expect(root.textContent).toContain('a credit card in JPY')
  expect(root.querySelector('form button.btn-primary:disabled')).toBeTruthy()
})

it('shows the repayment once with direction and both signed effects in details', async () => {
  const entry = { id: 6, type: 'CREDIT_CARD_REPAYMENT', accountName: 'Bank', destinationAccountId: 3,
    destinationAccountName: 'Card', currency: 'USD', amount: '40', signedAmount: '-40', destinationSignedAmount: '40',
    date: '2025-01-02', createdAt: '2025-01-02T10:00:00Z' } as Entry
  vi.spyOn(transactions, 'list').mockResolvedValue({ items: [entry], page: 0, size: 20, totalElements: 1 })
  vi.spyOn(transactions, 'get').mockResolvedValue(entry)
  await mount(TransactionsView)
  expect(root.querySelectorAll('button.columns')).toHaveLength(1)
  expect(root.textContent).toContain('Bank → Card')
  expect(root.textContent).toContain('Card repayment')
  root.querySelector<HTMLButtonElement>('button.columns')!.click()
  await vi.waitFor(() => expect(root.querySelector('dialog')?.textContent).toMatch(/Bank.*-USD\s*40.*Card.*\+USD\s*40/s))
})

it('requires an upcoming date and accepts a pending expense without an actual date', async () => {
  const create = vi.spyOn(transactions, 'create').mockRejectedValue(new Error('offline'))
  await mount(TransactionDialog)
  draft()
  input('select[name=status]', 'UPCOMING')
  await nextTick()
  input('input[type=date]', '')
  submit()
  expect(create).not.toHaveBeenCalled()
  input('input[type=date]', '2027-01-01')
  submit()
  await nextTick()
  expect(create.mock.calls[0]![0]).toMatchObject({ status: 'UPCOMING', expectedDate: '2027-01-01' })
  expect(create.mock.calls[0]![0]).not.toHaveProperty('date')
  input('select[name=status]', 'PENDING')
  await nextTick()
  submit()
  expect(create.mock.calls[1]![0]).toMatchObject({ status: 'PENDING', expectedDate: undefined })
  expect(create.mock.calls[1]![1]).not.toBe(create.mock.calls[0]![1])
})

const planned = { id: 22, type: 'EXPENSE', status: 'UPCOMING', version: 3, accountId: 1,
  accountName: 'Cash', categoryId: 7, categoryName: 'Lunch', title: 'Lunch', amount: '10', signedAmount: '-10',
  expectedDate: '2025-12-31', overdue: true, currency: 'USD', createdAt: '2025-12-30T12:00:00Z' } as Entry

async function details(entry: Entry) {
  vi.spyOn(transactions, 'list').mockResolvedValue({ items: [entry], page: 0, totalElements: 1, size: 20 })
  vi.spyOn(transactions, 'get').mockResolvedValue(entry)
  await mount(TransactionsView)
  root.querySelector<HTMLButtonElement>('button.columns')!.click()
  await vi.waitFor(() => expect(root.querySelector('dialog')?.textContent).toContain(entry.title))
}

it('edits upcoming details with the loaded version and preserves status', async () => {
  const edit = vi.spyOn(transactions, 'edit').mockResolvedValue(planned)
  vi.spyOn(accounts, 'get').mockResolvedValue(first)
  await details(planned)
  Array.from(root.querySelectorAll<HTMLButtonElement>('dialog button')).find(button => button.textContent === 'Edit')!.click()
  await vi.waitFor(() => expect(root.querySelector(amount)).toBeTruthy())
  expect(root.querySelector('select[name=status]')).toBeNull()
  input(amount, '30')
  submit()
  await vi.waitFor(() => expect(edit).toHaveBeenCalledOnce())
  expect(edit.mock.calls[0]![0]).toBe(22)
  expect(edit.mock.calls[0]![1]).toMatchObject({ version: 3, expectedDate: '2025-12-31', amount: '30', categoryId: 7 })
  expect(edit.mock.calls[0]![1]).not.toHaveProperty('status')
})

it.each(['post', 'cancel', 'mark-pending'] as const)('confirms %s and refreshes balances', async action => {
  const act = vi.spyOn(transactions, 'act').mockResolvedValue({ ...planned, status: 'PENDING' })
  const get = vi.spyOn(accounts, 'get').mockResolvedValue({ ...first, balance: '100', projectedBalance: '90' })
  await details(planned)
  expect(root.textContent).toContain('Upcoming · Overdue')
  const selector = { post: '.btn-primary', cancel: '.btn-outline-danger', 'mark-pending': '.btn-outline-primary' }
  root.querySelector<HTMLButtonElement>('dialog ' + selector[action])!.click()
  await nextTick()
  expect(act).not.toHaveBeenCalled()
  expect(!!root.querySelector('input[type=date]')).toBe(action === 'post')
  submit()
  submit()
  await vi.waitFor(() => expect(get).toHaveBeenCalledOnce())
  expect(act).toHaveBeenCalledOnce()
  expect(act.mock.calls[0]!.slice(0, 3)).toEqual([planned, action, action === 'post' ? '2026-01-02' : undefined])
  expect(root.textContent).toContain('Projected')
})

const posted = { ...planned, status: 'POSTED', date: '2025-12-30', overdue: false } as Entry

it('edits the actual date with fixed type and status and refreshes both affected accounts', async () => {
  const edit = vi.spyOn(transactions, 'edit').mockResolvedValue({ ...posted, accountId: 2, version: 4 })
  const get = vi.spyOn(accounts, 'get').mockResolvedValue(first)
  await details(posted)
  expect(root.textContent).not.toContain('Cancel transaction')
  root.querySelector<HTMLButtonElement>('dialog .btn-outline-primary')!.click()
  await vi.waitFor(() => expect(root.querySelector(amount)).toBeTruthy())
  expect(root.querySelector('button[aria-pressed], select[name=status]')).toBeNull()
  expect(root.querySelector('fieldset')?.textContent).toContain('Expense \u00b7 Posted')
  expect(root.querySelector<HTMLInputElement>('input[type=date]')!.value).toBe('2025-12-30')
  input('select', '2')
  input('input[type=date]', '2026-01-02')
  submit()
  await vi.waitFor(() => expect(get).toHaveBeenCalledTimes(2))
  expect(edit.mock.calls[0]![1]).toMatchObject({ type: 'EXPENSE', version: 3, date: '2026-01-02', accountId: 2 })
  expect(edit.mock.calls[0]![1]).not.toHaveProperty('expectedDate')
  expect(get.mock.calls.map(call => call[0])).toEqual(['2', '1'])
  expect(transactions.list).toHaveBeenCalledTimes(2)
})

it('keeps the draft on an edit conflict and requires reopening to get a new version', async () => {
  vi.spyOn(transactions, 'edit').mockRejectedValue(new ApiError({ status: 409, code: 'BUSINESS_CONFLICT' }))
  await details(posted)
  root.querySelector<HTMLButtonElement>('dialog .btn-outline-primary')!.click()
  await vi.waitFor(() => expect(root.querySelector(amount)).toBeTruthy())
  input(amount, '25.30')
  submit()
  await vi.waitFor(() => expect(root.querySelector('[role=alert]')?.textContent).toContain('Reopen'))
  expect(root.querySelector<HTMLInputElement>(amount)!.value).toBe('25.30')
})

it('keeps posted openings in the account correction workflow', async () => {
  await details({ ...posted, type: 'OPENING_BALANCE' })
  expect(root.textContent).not.toContain('Edit')
})

it.each(['CANCELLED', 'VOIDED'] as const)('keeps %s read-only', async status => {
  await details({ ...planned, status, overdue: false })
  expect(root.querySelector('dialog .btn-primary, dialog .btn-outline-danger')).toBeNull()
  expect(root.textContent).not.toContain('Edit')
})

it('reloads a conflicting post before displaying the latest eligible actions', async () => {
  vi.spyOn(transactions, 'act').mockRejectedValue(new ApiError({ status: 409, code: 'BUSINESS_CONFLICT' }))
  await details(planned)
  root.querySelector<HTMLButtonElement>('dialog .btn-primary')!.click()
  await nextTick()
  submit()
  await vi.waitFor(() => expect(root.querySelector('[role=alert]')?.textContent).toContain('Reload'))
  vi.mocked(transactions.get).mockResolvedValue({ ...planned, status: 'CANCELLED', overdue: false })
  root.querySelector<HTMLButtonElement>('[role=alert] button')!.click()
  await vi.waitFor(() => expect(root.querySelector('dialog')?.textContent).toContain('Cancelled'))
  expect(root.querySelector('dialog .btn-primary')).toBeNull()
})


function dialogButton(label: string) {
  return Array.from(root.querySelectorAll<HTMLButtonElement>('dialog button'))
    .find(button => button.textContent?.trim() === label)
}

it('checks refund precision and the remaining amount and retries with one operation key', async () => {
  const entry = { ...posted, canRefund: true, refundedAmount: '4', refundableAmount: '6' }
  const refund = vi.spyOn(transactions, 'refund').mockRejectedValueOnce(new Error('uncertain'))
    .mockResolvedValue({ ...posted, type: 'REFUND', originalExpenseId: posted.id })
  vi.spyOn(accounts, 'get').mockResolvedValue(first)
  await details(entry)
  expect(root.textContent).toContain('Remaining refundable')
  expect(dialogButton('Void transaction')).toBeUndefined()
  dialogButton('Add refund')!.click()
  await nextTick()
  expect(root.querySelector<HTMLInputElement>(amount)!.value).toBe('6')
  expect(root.querySelector<HTMLInputElement>('input[type=date]')!.min).toBe(posted.date)
  for (const invalid of ['0', '6.01', '0.001']) {
    input(amount, invalid)
    submit()
    await nextTick()
    expect(root.querySelector('[role=alert]')).toBeTruthy()
  }
  expect(refund).not.toHaveBeenCalled()
  input(amount, '5.50')
  input('textarea', ' Return ')
  submit()
  await vi.waitFor(() => expect(root.querySelector('[role=alert]')?.textContent).toContain('Reload'))
  submit()
  submit()
  await vi.waitFor(() => expect(accounts.get).toHaveBeenCalledOnce())
  expect(refund).toHaveBeenCalledTimes(2)
  expect(refund.mock.calls[0]!.slice(0, 2)).toEqual([posted.id,
    { version: posted.version, amount: '5.50', date: '2026-01-02', notes: 'Return' }])
  expect(refund.mock.calls[0]![2]).toEqual(refund.mock.calls[1]![2])
})

it('locks financial inputs on a fully refunded expense while preserving descriptive edits', async () => {
  await details({ ...posted, refundableAmount: '0', refundedAmount: '10' })
  expect(dialogButton('Void transaction')).toBeUndefined()
  expect(dialogButton('Add refund')).toBeUndefined()
  dialogButton('Edit')!.click()
  await vi.waitFor(() => expect(root.querySelector(amount)).toBeTruthy())
  expect(root.querySelectorAll('select:disabled, input:disabled')).toHaveLength(4)
  expect(root.querySelector<HTMLInputElement>(title)!.disabled).toBe(false)
  expect(root.querySelector('textarea')!.disabled).toBe(false)
})

it('offers only a confirmed void on a posted refund and refreshes balances once', async () => {
  const entry = { ...posted, type: 'REFUND', originalExpenseId: 9, signedAmount: '10' } as Entry
  const act = vi.spyOn(transactions, 'act').mockResolvedValue({ ...entry, status: 'VOIDED' })
  vi.spyOn(accounts, 'get').mockResolvedValue(first)
  await details(entry)
  expect(root.textContent).toContain('View expense #9')
  expect(dialogButton('Edit')).toBeUndefined()
  expect(dialogButton('Add refund')).toBeUndefined()
  dialogButton('Void transaction')!.click()
  await nextTick()
  expect(act).not.toHaveBeenCalled()
  expect(root.querySelector('input[type=date]')).toBeNull()
  submit()
  submit()
  await vi.waitFor(() => expect(accounts.get).toHaveBeenCalledOnce())
  expect(act).toHaveBeenCalledOnce()
  expect(act.mock.calls[0]!.slice(0, 3)).toEqual([entry, 'void', undefined])
  expect(root.textContent).toContain('Voided')
})

it('duplicates into a fresh local-date draft and submits only the new creation fields', async () => {
  const create = vi.spyOn(transactions, 'create').mockRejectedValue(new Error('offline'))
  const edit = vi.spyOn(transactions, 'edit')
  const label = { id: 8, name: 'Trip' }
  vi.mocked(tags.list).mockResolvedValue([label])
  const entry = { ...posted, tags: [label], notes: 'Keep this', refundedAmount: '3', expectedDate: '2025-12-25' }
  await details(entry)
  dialogButton('Duplicate transaction')!.click()
  await vi.waitFor(() => expect(root.querySelector(amount)).toBeTruthy())
  expect(root.querySelector<HTMLInputElement>(amount)!.disabled).toBe(false)
  expect(root.querySelector<HTMLInputElement>('input[type=date]')!.value).toBe('2026-01-02')
  expect(root.querySelector<HTMLInputElement>('input[type=checkbox]')!.checked).toBe(true)
  expect(create).not.toHaveBeenCalled()
  dialogButton('Cancel')!.click()
  await vi.waitFor(() => expect(root.querySelector(amount)).toBeNull())
  expect(create).not.toHaveBeenCalled()
  root.querySelector<HTMLButtonElement>('button.columns')!.click()
  await vi.waitFor(() => expect(transactions.get).toHaveBeenCalledTimes(2))
  await nextTick()
  dialogButton('Duplicate transaction')!.click()
  await vi.waitFor(() => expect(root.querySelector(amount)).toBeTruthy())
  submit()
  expect(create).toHaveBeenCalledOnce()
  expect(create.mock.calls[0]![0]).toEqual({ type: 'EXPENSE', title: entry.title, amount: entry.amount,
    accountId: entry.accountId, categoryId: entry.categoryId, status: 'POSTED', date: '2026-01-02',
    notes: 'Keep this', tagIds: [8] })
  expect(edit).not.toHaveBeenCalled()
})

it('creates and selects an inline tag, then removes the association before saving', async () => {
  const create = vi.spyOn(tags, 'create').mockResolvedValue({ id: 4, name: 'Travel' })
  const post = vi.spyOn(transactions, 'create').mockRejectedValue(new Error('offline'))
  await mount(TransactionDialog)
  draft()
  input('[aria-label="Tag name"]', ' Travel ')
  await nextTick()
  dialogButton('Create tag')!.click()
  await vi.waitFor(() => expect(root.querySelector<HTMLInputElement>('input[type=checkbox]')?.checked).toBe(true))
  expect(create.mock.calls[0]![0]).toBe('Travel')
  const checkbox = root.querySelector<HTMLInputElement>('input[type=checkbox]')!
  checkbox.checked = false
  checkbox.dispatchEvent(new Event('change'))
  await nextTick()
  submit()
  expect(post.mock.calls[0]![0].tagIds).toEqual([])
})

it('debounces search, combines repeated filters and resets pagination', async () => {
  vi.mocked(tags.list).mockResolvedValue([{ id: 1, name: 'Travel' }, { id: 2, name: 'Meals' }])
  const list = vi.spyOn(transactions, 'list').mockResolvedValue({ items: [posted], page: 0, totalElements: 32, size: 20 })
  await mount(TransactionsView)
  root.querySelector<HTMLButtonElement>('nav button:last-child')!.click()
  await nextTick()
  expect(list.mock.calls.at(-1)![0]).toBe(1)
  input('input[type=search]', 'Tea')
  await nextTick()
  input('input[type=search]', 'Tea & toast')
  await vi.waitFor(() => expect(list).toHaveBeenCalledTimes(3))
  expect(list.mock.calls[2]![0]).toBe(0)
  expect(list.mock.calls[2]![2]).toBe('search=Tea+%26+toast')
  root.querySelector<HTMLButtonElement>('[aria-controls=history-options]')!.click()
  await vi.waitFor(() => expect(root.querySelector('.choices')).toBeTruthy())
  const options = root.querySelectorAll<HTMLInputElement>('.options fieldset:last-child input')
  expect(options.length).toBe(2)
  for (const el of options) {
    el.checked = true
    el.dispatchEvent(new Event('change'))
    await nextTick()
  }
  input('select:has(option[value=amount])', 'amount')
  await nextTick()
  const params = new URLSearchParams(list.mock.calls.at(-1)![2])
  expect(params.getAll('tagId')).toEqual(['1', '2'])
  expect(params.get('sort')).toBe('amount')
  Array.from(root.querySelectorAll('button')).find(button => button.textContent === 'Clear filters')!.click()
  await nextTick()
  expect(list.mock.calls.at(-1)![2]).toBe('')
})

it.each(['TRANSFER', 'CREDIT_CARD_REPAYMENT'] as const)('copies both sides of a %s into a new posting', async type => {
  const to = { ...first, id: 33, name: 'Destination', type: type === 'TRANSFER' ? 'BANK' : 'CREDIT_CARD' } as Account
  vi.mocked(accounts.list).mockResolvedValue({ items: [first, to], totals: [], totalElements: 2, page: 0, size: 12 })
  const create = vi.spyOn(transactions, 'create').mockRejectedValue(new Error('offline'))
  await details({ ...planned, type, categoryId: null, categoryName: null, destinationAccountId: to.id,
    destinationAccountName: to.name, destinationSignedAmount: '10', notes: null })
  dialogButton('Duplicate transaction')!.click()
  await vi.waitFor(() => expect(root.querySelector(amount)).toBeTruthy())
  submit()
  expect(create.mock.calls[0]![0]).toEqual({ status: 'POSTED', date: '2026-01-02', type,
    title: planned.title, notes: null, accountId: first.id, destinationAccountId: to.id, amount: '10', tagIds: [] })
})

it('renames and confirms deletion of a shared tag without submitting the form', async () => {
  vi.mocked(tags.list).mockResolvedValue([{ id: 3, name: 'Food' }])
  const rename = vi.spyOn(tags, 'rename').mockResolvedValue({ id: 3, name: 'Lunch' })
  const remove = vi.spyOn(tags, 'remove').mockResolvedValue()
  const post = vi.spyOn(transactions, 'create')
  await mount(TransactionDialog)
  dialogButton('Rename')!.click()
  await nextTick()
  input('[aria-label="Tag name"]', ' Lunch ')
  await nextTick()
  dialogButton('Save name')!.click()
  await vi.waitFor(() => expect(dialogButton('Delete')).toBeDefined())
  expect(rename.mock.calls[0]!.slice(0, 2)).toEqual([3, 'Lunch'])
  dialogButton('Delete')!.click()
  await nextTick()
  expect(remove).not.toHaveBeenCalled()
  dialogButton('Delete tag')!.click()
  await vi.waitFor(() => expect(root.querySelector('input[type=checkbox]')).toBeNull())
  expect(remove.mock.calls[0]![0]).toBe(3)
  expect(post).not.toHaveBeenCalled()
})

it('creates review-first rules in owner time and submits a stable schedule operation', async () => {
  const send = vi.spyOn(client, 'apiRequest').mockRejectedValue(new Error('connection interrupted'))
  await mount(TransactionDialog, vi.fn(), true)
  expect(root.querySelector('select[name=status]')).toBeNull()
  expect(root.textContent).not.toContain('Card repayment')
  expect(root.querySelector<HTMLInputElement>('input[type=checkbox]')!.checked).toBe(false)
  draft()
  input('select:has(option[value=YEARLY])', 'YEARLY')
  await nextTick()
  submit()
  await nextTick()
  await nextTick()
  expect(root.querySelector('[role=alert]')?.textContent).toBeTruthy()
  submit()
  await nextTick()
  expect(send).toHaveBeenCalledTimes(2)
  const [path, init] = send.mock.calls[0]!
  expect(path).toBe('/recurring')
  expect(init?.json).toEqual({ transaction: { title: 'Lunch', amount: '1.20', accountId: 1, categoryId: 7,
    type: 'EXPENSE', expectedDate: '2026-01-02', notes: null }, frequency: 'YEARLY', automatic: false, endDate: null })
  expect(init?.headers).toEqual(send.mock.calls[1]![1]?.headers)
  expect(init?.headers).toHaveProperty('Idempotency-Key')
})
