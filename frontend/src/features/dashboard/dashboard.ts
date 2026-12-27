import type { Entry } from '../transactions/transactions'

export type Activity = Pick<Entry, 'id' | 'type' | 'status' | 'title' | 'date' | 'amount'>

export interface Dashboard {
  currency: string
  currencies: string[]
  from: string
  to: string
  grouping: 'day' | 'month' | 'year'
  assets: string
  liabilities: string
  netWorth: string
  income: string
  grossExpenses: string
  refunds: string
  netExpenses: string
  netIncome: string
  series: { start: string; income: string; netExpenses: string }[]
  categories: { id: number; name: string; netExpenses: string }[]
  accounts: { id: number; name: string; archived: boolean; balance: string; projectedBalance: string }[]
  recent: Activity[]
  outstanding: Activity[]
}
