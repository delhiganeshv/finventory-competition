import { Landmark, Banknote, Wallet, CreditCard, ChartLine } from '@lucide/vue'
import { apiRequest } from '../../api/client'

export const types = {
  BANK: 'Bank accounts', CASH: 'Cash', WALLET: 'Wallets', CREDIT_CARD: 'Credit cards', INVESTMENT: 'Investment cash',
}
export const icons = { bank: Landmark, cash: Banknote, wallet: Wallet, card: CreditCard, chart: ChartLine }
export const defaultIcon = {
  BANK: 'bank', CASH: 'cash', WALLET: 'wallet', CREDIT_CARD: 'card', INVESTMENT: 'chart',
} as const

export interface Account {
  id: number
  name: string
  type: keyof typeof types
  currency: string
  icon: keyof typeof icons | null
  color: string | null
  archived: boolean
  version: number
  creditLimit: string | null
  openingBalance: string
  openingDate: string
  balance: string
  projectedBalance: string
  canCorrectOpening: boolean
}

interface Page<T> { items: T[]; page: number; size: number; totalElements: number }
export interface Overview extends Page<Account> { totals: { currency: string; balance: string }[] }
export type History = Page<{
  id: number
  date: string
  kind: import('../transactions/transactions').Entry['type']
  signedAmount: string
  currency: string
  status: string
}>

export function positionLabel(account: Account) {
  if (account.type === 'INVESTMENT') return 'Uninvested cash'
  if (account.type !== 'CREDIT_CARD') return 'Balance'
  if (account.balance.startsWith('-')) return 'Amount owed'
  return account.balance === '0' ? 'Paid off' : 'Credit balance'
}

export const accounts = {
  list: (archived: boolean, page: number, signal?: AbortSignal) =>
    apiRequest<Overview>(`/accounts?archived=${archived}&page=${page}&size=12`, { cache: 'no-store', signal }),
  get: (id: string, signal?: AbortSignal) => apiRequest<Account>(`/accounts/${id}`, { cache: 'no-store', signal }),
  history: (id: number, page: number) =>
    apiRequest<History>(`/accounts/${id}/transactions?page=${page}&size=10`, { cache: 'no-store' }),
  create: (json: Pick<Account, 'name' | 'type' | 'currency' | 'icon' | 'color' | 'creditLimit' | 'openingBalance' | 'openingDate'>,
    key: string) => apiRequest<Account>('/accounts', { method: 'POST', json, headers: { 'Idempotency-Key': key } }),
  edit: (id: number, json: Pick<Account, 'name' | 'icon' | 'color' | 'version' | 'creditLimit'>) =>
    apiRequest<Account>(`/accounts/${id}`, { method: 'PUT', json }),
  correct: (id: number, json: Pick<Account, 'version' | 'openingDate' | 'openingBalance'>) =>
    apiRequest<Account>(`/accounts/${id}/opening-balance`, { method: 'PUT', json }),
  archive: ({ id, version, archived }: Account) =>
    apiRequest<Account>(`/accounts/${id}/${archived ? 'restore' : 'archive'}`, { method: 'POST', json: { version } }),
}
