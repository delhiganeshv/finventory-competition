import { apiRequest } from '../../api/client'
import { accounts, type Account } from '../accounts/accounts'

export const assetTypes = {
  STOCK: 'Stock', MUTUAL_FUND: 'Mutual fund', ETF: 'ETF', CRYPTOCURRENCY: 'Cryptocurrency', BOND: 'Bond', OTHER: 'Other',
}
export interface Quote { source: string; target: string; date: string; rate: string }

export interface Trade {
  id: number
  version: number
  date: string
  status: 'POSTED' | 'VOIDED'
  side: 'BUY' | 'SELL'
  quantity: string
  unitPrice: string
  fees: string
  settlement: string
  account: string
  currency: string
  amount: string
  rate: string
}

interface Totals {
  currency: string
  value: string | null
  cost: string | null
  realized: string | null
  unrealized: string | null
}

export interface Position extends Totals {
  id: number
  version: number
  name: string
  symbol: string | null
  type: keyof typeof assetTypes
  quantity: string
  average: string
  price: string | null
  priceDate: string | null
  rate: string | null
  converted: string | null
  history: Trade[]
}

export interface Portfolio extends Totals {
  holdings: Position[]
  allocation: Partial<Record<keyof typeof assetTypes, string>>
}

export async function fundingAccounts(signal: AbortSignal) {
  const items: Account[] = []
  for (let page = 0; ; page++) {
    const list = await accounts.list(false, page, signal)
    items.push(...list.items)
    if (!list.items.length || items.length >= list.totalElements) return items.filter(a => a.type !== 'CREDIT_CARD')
  }
}

export async function loadMarket(signal: AbortSignal) {
  const options = { signal, cache: 'no-store' } as const
  const [portfolio, quotes, funding] = await Promise.all([
    apiRequest<Portfolio>('/investments', options),
    apiRequest<Quote[]>('/exchange-rates', options),
    fundingAccounts(signal),
  ])
  return { portfolio, quotes, funding }
}
