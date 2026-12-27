import type { Entry } from '../transactions/transactions'

export type Activity = Pick<Entry, 'id' | 'type' | 'status' | 'title' | 'date' | 'amount'>

export interface Dashboard {
  converted?: {
    currency: string
    cash: string | null
    income: string | null
    expenses: string | null
    missing: string[]
    assets: string | null
    liabilities: string | null
    netWorth: string | null
    portfolio: string | null
    borrowed: string | null
    lent: string | null
    realized: string | null
    unrealized: string | null
    interestPaid: string | null
    interestReceived: string | null
  }
  currency: string
  currencies: string[]
  from: string
  to: string
  grouping: 'day' | 'month' | 'year'
  assets: string | null
  liabilities: string
  netWorth: string | null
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
