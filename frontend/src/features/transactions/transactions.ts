import { apiRequest } from '../../api/client'
import type { CategoryType } from '../categories/categories'

export type Movement = 'TRANSFER' | 'CREDIT_CARD_REPAYMENT'
export type Posting = (
  | { type: CategoryType; categoryId: number }
  | { type: Movement; destinationAccountId: number }
) & {
  accountId: number
  title: string
  amount: string
  date: string
  notes: string | null
}

export interface Entry {
  id: number
  type: Posting['type'] | 'OPENING_BALANCE'
  status: 'POSTED'
  title: string | null
  amount: string
  currency: string
  signedAmount: string
  accountId: number
  accountName: string
  destinationAccountId: number | null
  destinationAccountName: string | null
  destinationSignedAmount: string | null
  categoryId: number | null
  categoryName: string | null
  date: string
  notes: string | null
  createdAt: string
  updatedAt: string
}

export interface History { items: Entry[]; page: number; size: number; totalElements: number }
export const postingTypes = {
  EXPENSE: 'Expense', INCOME: 'Income', TRANSFER: 'Transfer', CREDIT_CARD_REPAYMENT: 'Card repayment',
}
export const labels = { OPENING_BALANCE: 'Opening balance', ...postingTypes }
export const transactions = {
  list: (page: number, signal: AbortSignal) =>
    apiRequest<History>(`/transactions?page=${page}&size=20`, { cache: 'no-store', signal }),
  get: (id: number, signal: AbortSignal) =>
    apiRequest<Entry>(`/transactions/${id}`, { cache: 'no-store', signal }),
  create: (json: Posting, key: string, signal: AbortSignal) =>
    apiRequest<Entry>('/transactions', { method: 'POST', json, headers: { 'Idempotency-Key': key }, signal }),
}
