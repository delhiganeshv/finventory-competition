import type { Dashboard } from '../dashboard/dashboard'
import type { Budget } from '../planning/planning'

export interface FinancialReport extends Pick<Dashboard,
  'converted' | 'currency' | 'currencies' | 'from' | 'to' | 'income' | 'grossExpenses' | 'refunds' | 'netExpenses' | 'series'> {
  netCashFlow: string
  categories: (Dashboard['categories'][number] & { percentage?: string | null })[]
  budgets: Budget[]
}
