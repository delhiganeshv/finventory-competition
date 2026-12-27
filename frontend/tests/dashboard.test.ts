import { createApp, nextTick } from 'vue'
import { createMemoryHistory, createRouter } from 'vue-router'
import { afterEach, expect, it, vi } from 'vitest'
import DashboardView from '../src/features/dashboard/DashboardView.vue'
import type { Dashboard } from '../src/features/dashboard/dashboard'

const empty: Dashboard = {
  currency: 'INR', currencies: ['INR', 'USD'], from: '2025-01-01', to: '2025-01-31', grouping: 'day',
  assets: '0', liabilities: '0', netWorth: '0', income: '0', grossExpenses: '0', refunds: '0',
  netExpenses: '0', netIncome: '0', series: [], categories: [], accounts: [], recent: [], outstanding: [],
}
const json = (data: Dashboard) => new Response(JSON.stringify(data))
const root = document.createElement('div')
const app = createApp(DashboardView)
const router = createRouter({ history: createMemoryHistory(), routes: [
  { name: 'dashboard', path: '/', component: DashboardView },
  { name: 'transactions', path: '/transactions', component: DashboardView },
  { name: 'accounts', path: '/accounts/:id?', component: DashboardView },
] })

afterEach(() => {
  app.unmount()
  root.remove()
  vi.unstubAllGlobals()
})

it('retries, validates custom boundaries and drops late responses after a currency change', async () => {
  const fetch = vi.fn().mockRejectedValueOnce(new Error('offline')).mockResolvedValueOnce(json(empty))
  let resolve!: (response: Response) => void
  fetch.mockImplementationOnce(() => new Promise<Response>(done => { resolve = done }))
  vi.stubGlobal('fetch', fetch)
  document.body.append(root)
  app.use(router).mount(root)
  await vi.waitFor(() => expect(root.querySelector('[role=alert] button')).toBeTruthy())
  expect(fetch.mock.calls[0][0]).toBe('/api/v1/dashboard?period=CURRENT_MONTH')
  root.querySelector<HTMLButtonElement>('[role=alert] button')!.click()
  await vi.waitFor(() => expect(root.textContent).toContain('No accounts'))
  async function change(selector: string, value: string) {
    const control = root.querySelector<HTMLInputElement | HTMLSelectElement>(selector)!
    control.value = value
    control.dispatchEvent(new Event(control.tagName === 'SELECT' ? 'change' : 'input'))
    await nextTick()
  }
  await change('select:last-of-type', 'CUSTOM')
  await change('input', '2025-02-01')
  await change('label:last-child input', '2025-01-31')
  expect(fetch).toHaveBeenCalledTimes(2)
  await change('label:last-child input', '2025-02-01')
  expect(fetch.mock.calls[2][0]).toContain('period=CUSTOM&from=2025-02-01&to=2025-02-01')
  fetch.mockResolvedValueOnce(json({
    ...empty, currency: 'USD', from: '2025-02-01', to: '2025-02-01', refunds: '500', netExpenses: '-500',
    netIncome: '500', series: [{ start: '2025-02-01', income: '0', netExpenses: '-500' }],
    categories: [{ id: 8, name: 'Returns', netExpenses: '-500' }],
    accounts: [{ id: 1, name: 'Bank', archived: false, balance: '23500', projectedBalance: '22000' }],
    recent: [{ id: 22, type: 'REFUND', status: 'POSTED', title: 'Jacket', amount: '500', date: '2025-02-01' }],
  }))
  await change('select:first-of-type', 'USD')
  expect(fetch.mock.calls[2][1].signal.aborted).toBe(true)
  expect(fetch.mock.calls[3][0]).toContain('currency=USD')
  resolve(json(empty))
  await vi.waitFor(() => expect(root.textContent).toContain('Returns'))
  expect(root.querySelector('.category-list strong')?.textContent).toMatch(/-.*500/)
  expect(root.querySelector('.track i')?.getAttribute('style')).toContain('--offset: 0%')
  expect(root.querySelector('a[href="/transactions?entry=22"]')).toBeTruthy()
  expect(root.querySelector('a[href="/accounts/1"]')?.textContent).toMatch(/23,500.*22,000/)
})
