import { createApp, nextTick } from 'vue'
import { expect, it, vi } from 'vitest'
import ReportsView from '../src/features/reports/ReportsView.vue'
import type { FinancialReport } from '../src/features/reports/reports'

const snapshot: FinancialReport = {
  currency: 'INR', currencies: ['INR', 'USD'], from: '2025-01-01', to: '2025-01-31',
  income: '10', grossExpenses: '0', refunds: '1.01', netExpenses: '-1.01', netCashFlow: '11.01',
  series: [{ start: '2025-01-01', income: '10', netExpenses: '-1.01' }],
  categories: [{ id: 9, name: 'Clothing', netExpenses: '-1.01' }],
  budgets: [],
}

it('shows signed refunds, exact shares and full-month utilization under the selected filters', async () => {
  const root = document.createElement('div')
  const app = createApp(ReportsView)
  const fetch = vi.fn().mockResolvedValueOnce(new Response(JSON.stringify(snapshot)))
  vi.stubGlobal('fetch', fetch)
  try {
    app.mount(root)
    await vi.waitFor(() => expect(root.textContent).toContain('Shares are unavailable'))
    expect(fetch.mock.calls[0][0]).toBe('/api/v1/reports?period=CURRENT_MONTH')
    expect(root.querySelector('.cash-flow')?.textContent).toContain('11.01')
    expect(root.querySelector('.category-list')?.textContent).toMatch(/Clothing.*-.*1.01/)
    expect(root.querySelector('.category-list')?.textContent).not.toContain('%')
    expect(root.textContent).toContain('No budgets')
    const period = root.querySelector<HTMLSelectElement>('[aria-label="Reporting period"]')!
    period.value = 'CURRENT_YEAR'
    fetch.mockResolvedValueOnce(new Response(JSON.stringify({
      ...snapshot, to: '2025-12-31', netExpenses: '2', grossExpenses: '3.01', netCashFlow: '8',
      categories: [{ id: 2, name: 'Dining', netExpenses: '3.01', percentage: '150.5' },
        { ...snapshot.categories[0], percentage: '-50.5' }],
      series: [...snapshot.series, { start: '2025-02-01', income: '0', netExpenses: '3.01' }],
      budgets: [{ id: 1, categoryName: 'Dining', currency: 'INR', month: '2025-02', amount: '2',
        utilized: '3.01', remaining: '-1.01', overspent: '1.01', percentage: '150.5' }],
    })))
    period.dispatchEvent(new Event('change'))
    await nextTick()
    expect(fetch.mock.calls[1][0]).toBe('/api/v1/reports?period=CURRENT_YEAR')
    await vi.waitFor(() => expect(root.textContent).toContain('Over budget'))
    expect(root.querySelector('.category-list')?.textContent).toContain('-50.5%')
    expect(root.querySelector('.limits')?.textContent).toContain('February 2025')
    expect(root.querySelector('progress')?.getAttribute('aria-valuetext')).toBe('150.5%')
    expect(root.querySelectorAll('tbody tr')).toHaveLength(2)
  } finally {
    app.unmount()
    vi.unstubAllGlobals()
  }
})
