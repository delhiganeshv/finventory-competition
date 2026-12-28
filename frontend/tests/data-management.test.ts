import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { createMemoryHistory } from 'vue-router'
import { createAppRouter } from '../src/router'
import { destinations, mobileGroups } from '../src/router/navigation'
import { afterEach, expect, it, vi } from 'vitest'
import DataManagement from '../src/features/data-management/DataManagementView.vue'
import { apiRequest } from '../src/api/client'

afterEach(() => vi.unstubAllGlobals())

it('provides a dedicated data management route in desktop and mobile navigation', () => {
  const destination = destinations.find(item => item.name === 'data-management')
  expect(destination?.enabled).toBe(true)
  expect(mobileGroups.find(group => group.label === 'More')?.items).toContain(destination)
  const router = createAppRouter(createPinia(), createMemoryHistory())
  expect(router.resolve(destination!.path).name).toBe('data-management')
  expect(router.resolve('/settings').name).toBe('settings')
})

it('keeps the original upload and sends a fresh CSRF token with an explicitly selected duplicate', async () => {
  const root = document.createElement('div')
  const app = createApp(DataManagement)
  app.component('RouterLink', { template: '<a><slot /></a>' })
  const fields = ['2025-01-02', 'EXPENSE', 'Wallet', 'Groceries', '5', 'USD', 'Fruit', '']
  const rows = [
    { number: 2, fields, duplicate: false },
    { number: 3, fields, duplicate: true },
    { number: 4, fields, error: 'Check amount' },
  ]
  const csrf = () => new Response(JSON.stringify({ headerName: 'X-CSRF', token: 'test' }))
  const fetch = vi.fn().mockResolvedValueOnce(csrf()).mockResolvedValueOnce(new Response(JSON.stringify({ rows, token: 'batch' })))
    .mockResolvedValueOnce(csrf()).mockResolvedValueOnce(new Response('2'))
  vi.stubGlobal('fetch', fetch)
  try {
    document.body.append(root)
    app.mount(root)
    const input = root.querySelector<HTMLInputElement>('input[accept*="csv"]')!
    Object.defineProperty(input, 'files', { value: [new File(['synthetic'], 'sample.csv')] })
    input.dispatchEvent(new Event('change'))
    await vi.waitFor(() => expect(root.textContent).toContain('Import 1 selected'))
    const boxes = root.querySelectorAll<HTMLInputElement>('input[type=checkbox]')
    expect(boxes[0]?.checked).toBe(true)
    expect(boxes[1]?.checked).toBe(false)
    expect(boxes[2]?.disabled).toBe(true)
    boxes[1]!.click()
    await vi.waitFor(() => expect(root.textContent).toContain('Import 2 selected'))
    root.querySelector<HTMLButtonElement>('button.btn-primary')!.click()
    await vi.waitFor(() => expect(root.textContent).toContain('Imported 2 of 3'))
    expect(fetch.mock.calls[3][0]).toBe('/api/v1/data/import?token=batch&selected=2%2C3&duplicates=3')
    expect(fetch.mock.calls[3][1].headers.get('X-CSRF')).toBe('test')
    expect(fetch.mock.calls[3][1].body.type).toBe('text/csv')
  } finally {
    app.unmount()
    root.remove()
  }
})

it('downloads CSV as bytes without parsing JSON or caching a financial export', async () => {
  const fetch = vi.fn().mockResolvedValueOnce(new Response('date,amount\r\n', { headers: { 'Content-Type': 'text/csv' } }))
  vi.stubGlobal('fetch', fetch)
  const file = await apiRequest<Blob>('/data/transactions.csv', { cache: 'no-store', download: true })
  expect(file.size).toBe(13)
  expect(fetch.mock.calls[0][1]).toMatchObject({ cache: 'no-store', credentials: 'same-origin' })
})
