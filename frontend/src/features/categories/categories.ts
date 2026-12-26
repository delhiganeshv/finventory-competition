import { Briefcase, Building, Laptop, Percent, Gift, Wallet, Utensils, ShoppingBasket, Car, House,
  ShoppingBag, Heart, BookOpen, Film, Plane, Tag } from '@lucide/vue'
import { apiRequest } from '../../api/client'

export const icons = {
  briefcase: Briefcase, building: Building, laptop: Laptop, percent: Percent, gift: Gift, wallet: Wallet,
  utensils: Utensils, basket: ShoppingBasket, car: Car, house: House, bag: ShoppingBag, heart: Heart,
  book: BookOpen, film: Film, plane: Plane, tag: Tag,
}
export const types = { EXPENSE: 'Expense', INCOME: 'Income' }
export type CategoryType = keyof typeof types
export interface Category {
  id: number
  type: CategoryType
  name: string
  icon: keyof typeof icons | null
  color: string | null
  parentId: number | null
  parentName: string | null
  archived: boolean
  hasChildren: boolean
  version: number
}

export type Mode = 'create' | 'edit' | 'archive' | 'restore'
type Fields = Pick<Category, 'name' | 'icon' | 'color' | 'parentId'>
interface Page { items: Category[]; totalElements: number }

export const categories = {
  async list(type: CategoryType, archived: boolean, signal?: AbortSignal) {
    const items: Category[] = []
    for (let page = 0; ; page++) {
      const result = await apiRequest<Page>(
        `/categories?type=${type}&archived=${archived}&page=${page}&size=100`, { cache: 'no-store', signal })
      items.push(...result.items)
      if (items.length >= result.totalElements || !result.items.length) return items
    }
  },
  create: (json: Fields & { type: CategoryType }) =>
    apiRequest<Category>('/categories', { method: 'POST', json }),
  edit: (id: number, json: Fields & { version: number }) =>
    apiRequest<Category>(`/categories/${id}`, { method: 'PUT', json }),
  archive: ({ id, version, archived }: Category) =>
    apiRequest<Category>(`/categories/${id}/${archived ? 'restore' : 'archive'}`, { method: 'POST', json: { version } }),
}
