import { apiRequest } from '../../api/client'
import type { CategoryType } from '../categories/categories'

export type Movement = 'TRANSFER' | 'CREDIT_CARD_REPAYMENT'
export type InitialStatus = 'UPCOMING' | 'PENDING' | 'POSTED'
export type Action = 'mark-pending' | 'post' | 'cancel' | 'void'
export const statuses = { UPCOMING: 'Upcoming', PENDING: 'Pending', POSTED: 'Posted', CANCELLED: 'Cancelled', VOIDED: 'Voided' }
export const actions = { 'mark-pending': 'Mark pending', post: 'Post transaction', cancel: 'Cancel transaction', void: 'Void transaction', refund: 'Record refund' }

export interface Tag { id: number; name: string }

export const tags = {
  list: (signal: AbortSignal) => apiRequest<Tag[]>('/tags', { cache: 'no-store', signal }),
  create: (name: string, signal: AbortSignal) => apiRequest<Tag>('/tags', { method: 'POST', json: { name }, signal }),
  rename: (id: number, name: string, signal: AbortSignal) =>
    apiRequest<Tag>(`/tags/${id}`, { method: 'PUT', json: { name }, signal }),
  remove: (id: number, signal: AbortSignal) => apiRequest<void>(`/tags/${id}`, { method: 'DELETE', signal }),
}

export type Posting = (
  | { type: CategoryType; categoryId: number }
  | { type: Movement; destinationAccountId: number; rate?: string; destinationAmount?: string }
) & {
  accountId: number
  title: string
  amount: string
  date?: string
  expectedDate?: string
  status?: InitialStatus
  version?: number
  notes: string | null
  tagIds?: number[]
}

export interface Entry {
  ruleId?: number | null
  scheduledDate?: string | null
  postingIssue?: string | null
  tags: Tag[]
  id: number
  type: Posting['type'] | 'BORROW' | 'LEND' | 'REPAY' | 'COLLECT' | 'BUY' | 'SELL' | 'OPENING_BALANCE' | 'REFUND'
  originalExpenseId: number | null
  canRefund: boolean
  refundedAmount: string | null
  refundableAmount: string | null
  status: keyof typeof statuses
  version: number
  expectedDate: string | null
  overdue: boolean
  title: string | null
  amount: string
  currency: string
  signedAmount: string
  accountId: number
  accountName: string
  destinationAccountId: number | null
  destinationAccountName: string | null
  destinationCurrency?: string | null
  rate?: string | null
  destinationSignedAmount: string | null
  categoryId: number | null
  categoryName: string | null
  date: string | null
  notes: string | null
  createdAt: string
  updatedAt: string
}

export interface History { items: Entry[]; page: number; size: number; totalElements: number }
export const postingTypes = {
  EXPENSE: 'Expense', INCOME: 'Income', TRANSFER: 'Transfer', CREDIT_CARD_REPAYMENT: 'Card repayment',
}
export const labels = {
  BORROW: 'Borrowing', LEND: 'Lending', REPAY: 'Loan payment', COLLECT: 'Loan collection',
  BUY: 'Investment purchase', SELL: 'Investment sale', OPENING_BALANCE: 'Opening balance', REFUND: 'Refund', ...postingTypes,
}
export function invalidAmount(amount: string, digits: number) {
  return !/^\d{1,15}(\.\d{1,4})?$/.test(amount) || !/[1-9]/.test(amount)
    || (amount.split('.')[1]?.length ?? 0) > digits
}

export const transactions = {
  refund: (id: number, json: { version: number; amount: string; date: string; notes: string | null },
    key: string, signal: AbortSignal) =>
    apiRequest<Entry>(`/transactions/${id}/refunds`, { method: 'POST', json, headers: { 'Idempotency-Key': key }, signal }),
  list: (page: number, signal: AbortSignal, query = '') =>
    apiRequest<History>(`/transactions?page=${page}&size=20${query ? '&' + query : ''}`, { cache: 'no-store', signal }),
  get: (id: number, signal: AbortSignal) =>
    apiRequest<Entry>(`/transactions/${id}`, { cache: 'no-store', signal }),
  edit: (id: number, json: Posting, signal: AbortSignal) =>
    apiRequest<Entry>(`/transactions/${id}`, { method: 'PUT', json, signal }),
  act: (entry: Entry, action: Action, date: string | undefined, signal: AbortSignal) =>
    apiRequest<Entry>(`/transactions/${entry.id}/${action}`, { method: 'POST', json: { version: entry.version, date }, signal }),
  create: (json: Posting, key: string, signal: AbortSignal) =>
    apiRequest<Entry>('/transactions', { method: 'POST', json, headers: { 'Idempotency-Key': key }, signal }),
}
