import { createApp, nextTick, type App } from 'vue'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { apiRequest, ApiError } from '../src/api/client'
import { categories, type Category } from '../src/features/categories/categories'
import CategoriesView from '../src/features/categories/CategoriesView.vue'

vi.mock('../src/api/client', async importOriginal => ({
  ...await importOriginal<typeof import('../src/api/client')>(), apiRequest: vi.fn(),
}))

const root: Category = {
  id: 5, type: 'EXPENSE', name: 'Travel', icon: 'tag', color: null, parentId: null, parentName: null,
  archived: false, hasChildren: true, version: 2,
}
const child = { ...root, id: 7, name: 'Tickets', parentId: 5, parentName: 'Travel', hasChildren: false }
let app: App
let el: HTMLElement

beforeEach(() => {
  el = document.createElement('div')
  document.body.appendChild(el)
  HTMLDialogElement.prototype.showModal = function () { this.open = true }
  HTMLDialogElement.prototype.close = function () { this.open = false }
})

afterEach(() => {
  app?.unmount()
  el.remove()
  Reflect.deleteProperty(HTMLDialogElement.prototype, 'showModal')
  Reflect.deleteProperty(HTMLDialogElement.prototype, 'close')
  vi.restoreAllMocks()
  vi.resetAllMocks()
})

function button(name: string) {
  const result = [...el.querySelectorAll('button')].find(b => (b.ariaLabel ?? b.textContent.trim()) === name)
  if (!result) throw new Error('Missing button ' + name)
  return result
}

it('combines every page before grouping or selecting parents and allows a failed load to be retried', async () => {
  const request = vi.mocked(apiRequest)
  const last = { ...root, id: 9, name: 'Weekend' }
  request.mockRejectedValueOnce(new Error('offline'))
    .mockResolvedValueOnce({ items: [child], totalElements: 3 })
    .mockResolvedValueOnce({ items: [root, last], totalElements: 3 })
  app = createApp(CategoriesView)
  app.mount(el)
  expect(el.textContent).toContain('Loading categories')
  await vi.waitFor(() => button('Try again'))
  button('Try again').click()
  await vi.waitFor(() => button('Edit Tickets'))
  expect(request.mock.calls[2]![0]).toContain('page=1')
  expect(el.querySelector('[aria-label="Travel"]')?.textContent).toContain('Tickets')
  button('Edit Tickets').click()
  await nextTick()
  expect([...el.querySelectorAll('option')].map(o => o.textContent)).toEqual(['None (top level)', 'Travel', 'Weekend'])
  button('Cancel').click()
  await vi.waitFor(() => expect(el.querySelector('dialog')).toBeNull())
  button('Edit Travel').click()
  await nextTick()
  expect(el.querySelector('select')).toBeNull()
})

it('retains invalid and conflicting drafts, submits typed values, then refreshes after success', async () => {
  const list = vi.spyOn(categories, 'list').mockResolvedValue([root])
  const create = vi.spyOn(categories, 'create').mockRejectedValueOnce(new ApiError({ status: 409 }))
    .mockResolvedValueOnce(child)
  app = createApp(CategoriesView)
  app.mount(el)
  await vi.waitFor(() => button('Add subcategory to Travel'))
  button('Add subcategory to Travel').click()
  await nextTick()
  const input = el.querySelector<HTMLInputElement>('input')!
  const submit = async (value: string) => {
    input.value = value
    input.dispatchEvent(new Event('input'))
    el.querySelector('form')!.dispatchEvent(new Event('submit', { cancelable: true }))
    await nextTick()
  }
  await submit('   ')
  expect(create).not.toHaveBeenCalled()
  expect(el.querySelector('[role=alert]')?.textContent).toMatch(/name/)
  await submit('Fares')
  await vi.waitFor(() => expect(el.querySelector('[role=alert]')?.textContent).toMatch(/archived/))
  expect(input.value).toBe('Fares')
  list.mockResolvedValue([root, child])
  await submit(' Tickets ')
  await vi.waitFor(() => button('Edit Tickets'))
  expect(create).toHaveBeenLastCalledWith({ type: 'EXPENSE', name: 'Tickets', parentId: 5, icon: null, color: null })
  expect(list).toHaveBeenCalledTimes(2)
})

it('filters income, shows archived children under their active parent and restores the original version', async () => {
  const parent = { ...root, type: 'INCOME' as const, name: 'Salary' }
  const prior = { ...child, type: 'INCOME' as const, name: 'Bonus', parentName: 'Salary', archived: true }
  vi.spyOn(categories, 'list').mockImplementation(async (type, archived) =>
    type === 'EXPENSE' ? [] : archived ? [prior] : [parent])
  const restore = vi.spyOn(categories, 'archive').mockResolvedValue({ ...prior, archived: false })
  app = createApp(CategoriesView)
  app.mount(el)
  await vi.waitFor(() => expect(el.textContent).toContain('No expense categories'))
  button('Income').click()
  await vi.waitFor(() => button('Edit Salary'))
  button('Archived').click()
  await vi.waitFor(() => button('Restore Bonus'))
  expect(el.querySelector('section')?.textContent).toContain('Salary')
  button('Restore Bonus').click()
  await nextTick()
  button('Restore category').click()
  await vi.waitFor(() => expect(restore).toHaveBeenCalledWith(prior))
})

it('sends only editable fields and versions on edits and lifecycle actions', async () => {
  vi.mocked(apiRequest).mockResolvedValue(child)
  await categories.edit(child.id, { name: 'Trips', version: 2, color: null, icon: 'plane', parentId: null })
  expect(apiRequest).toHaveBeenCalledWith('/categories/7', { method: 'PUT',
    json: { version: 2, name: 'Trips', icon: 'plane', color: null, parentId: null } })
  await categories.archive(child)
  await categories.archive({ ...child, archived: true, version: 3 })
  expect(apiRequest).toHaveBeenCalledWith('/categories/7/archive', { method: 'POST', json: { version: 2 } })
  expect(apiRequest).toHaveBeenCalledWith('/categories/7/restore', { method: 'POST', json: { version: 3 } })
})
