import type { Posting } from './transactions'

export const frequencies = { DAILY: 'Daily', WEEKLY: 'Weekly', MONTHLY: 'Monthly', YEARLY: 'Yearly' }
export const states = { ACTIVE: 'Active', PAUSED: 'Paused', COMPLETED: 'Completed' }

export interface Rule {
  id: number
  title: string
  type: Posting['type']
  amount: string
  currency: string
  accountId: number
  accountName: string
  categoryName: string | null
  destinationName: string | null
  categoryId: number | null
  destinationAccountId: number | null
  startDate: string
  endDate: string | null
  frequency: keyof typeof frequencies
  automatic: boolean
  state: keyof typeof states
  nextDate: string | null
  lastDate: string | null
  version: number
  problem: string | null
}

export interface Payment {
  id: number
  ruleId: number | null
  title: string
  amount: string
  currency: string
  date: string
  status: string
  issue: string | null
}

export interface Calendar { today: string; rules: Rule[]; payments: Payment[] }
