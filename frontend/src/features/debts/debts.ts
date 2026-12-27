import { apiRequest } from '../../api/client'
import { categories } from '../categories/categories'
import { fundingAccounts, type Quote } from '../investments/portfolio'

export const states = { ACTIVE: 'Active', OVERDUE: 'Overdue', SETTLED: 'Settled' }
export const directions = { BORROWED: 'Borrowed', LENT: 'Lent' }

export interface Posting {
  id: number
  version: number
  opening: boolean
  status: 'POSTED' | 'VOIDED'
  date: string
  principal: string
  interest: string
  account: string
  cash: string
  currency: string
  rate: string
}

export interface Debt {
  id: number
  version: number
  type: keyof typeof directions
  title: string
  counterparty: string | null
  date: string
  dueDate: string | null
  status: keyof typeof states
  currency: string
  principal: string
  outstanding: string
  interest: string
  progress: string
  history: Posting[]
}

interface Book {
  items: Debt[]
  totals: { currency: string; borrowed: string; lent: string }[]
}

export async function loadDebts(signal: AbortSignal) {
  const options = { signal, cache: 'no-store' } as const
  const [debts, accounts, quotes, income, expense] = await Promise.all([
    apiRequest<Book>('/debts', options),
    fundingAccounts(signal),
    apiRequest<Quote[]>('/exchange-rates', options),
    categories.list('INCOME', false, signal),
    categories.list('EXPENSE', false, signal),
  ])
  return { debts, accounts, quotes, income, expense }
}
