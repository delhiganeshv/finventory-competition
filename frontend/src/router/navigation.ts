import { LayoutDashboard, ReceiptText, Wallet, ChartPie, Flag, TrendingUp, HandCoins, ChartNoAxesCombined, Tags, Database, Settings, House, Menu } from '@lucide/vue'

// Feature paths are reserved here. Add their route and enable the destination when implemented.
export const destinations = [
  { name: 'dashboard', label: 'Dashboard', path: '/', icon: LayoutDashboard, mobileGroup: 'Home', enabled: true },
  { name: 'transactions', label: 'Transactions', path: '/transactions', icon: ReceiptText, mobileGroup: 'Activity', enabled: false },
  { name: 'accounts', label: 'Accounts', path: '/accounts', icon: Wallet, mobileGroup: 'Accounts', enabled: false },
  { name: 'budgets', label: 'Budgets', path: '/budgets', icon: ChartPie, mobileGroup: 'Plan', enabled: false },
  { name: 'goals', label: 'Goals', path: '/goals', icon: Flag, mobileGroup: 'Plan', enabled: false },
  { name: 'investments', label: 'Investments', path: '/investments', icon: TrendingUp, mobileGroup: 'More', enabled: false },
  { name: 'debts', label: 'Debts', path: '/debts', icon: HandCoins, mobileGroup: 'More', enabled: false },
  { name: 'reports', label: 'Reports', path: '/reports', icon: ChartNoAxesCombined, mobileGroup: 'More', enabled: false },
  { name: 'categories', label: 'Categories', path: '/categories', icon: Tags, mobileGroup: 'More', enabled: false },
  { name: 'data-management', label: 'Data management', path: '/data-management', icon: Database, mobileGroup: 'More', enabled: false },
  { name: 'settings', label: 'Settings', path: '/settings', icon: Settings, mobileGroup: 'More', enabled: false },
]

export const mobileGroups = [
  { label: 'Home', icon: House },
  { label: 'Activity', icon: ReceiptText },
  { label: 'Accounts', icon: Wallet },
  { label: 'Plan', icon: ChartPie },
  { label: 'More', icon: Menu },
].map(group => ({ ...group, items: destinations.filter(destination => destination.mobileGroup === group.label) }))
