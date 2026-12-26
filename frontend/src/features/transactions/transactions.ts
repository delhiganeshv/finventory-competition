import { apiRequest } from '../../api/client'
import type { CategoryType } from '../categories/categories'

export interface Posting {
  type: CategoryType
  accountId: number
  categoryId: number
  title: string
  amount: string
  date: string
  notes: string | null
}

export interface Entry {
  id: number
  type: CategoryType | 'OPENING_BALANCE'
  status: 'POSTED'
  title: string | null
  amount: string
  currency: string
  signedAmount: string
  accountId: number
  accountName: string
  categoryId: number | null
  categoryName: string | null
  date: string
  notes: string | null
  createdAt: string
  updatedAt: string
}

export interface History { items: Entry[]; page: number; size: number; totalElements: number }
export const labels = { OPENING_BALANCE: 'Opening balance', EXPENSE: 'Expense', INCOME: 'Income' }
export const transactions = {
  list: (page: number, signal: AbortSignal) =>
    apiRequest<History>(`/transactions?page=${page}&size=20`, { cache: 'no-store', signal }),
  get: (id: number, signal: AbortSignal) =>
    apiRequest<Entry>(`/transactions/${id}`, { cache: 'no-store', signal }),
  create: (json: Posting, key: string, signal: AbortSignal) =>
    apiRequest<Entry>('/transactions', { method: 'POST', json, headers: { 'Idempotency-Key': key }, signal }),
}
