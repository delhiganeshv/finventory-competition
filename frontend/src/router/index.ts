import { createRouter, createWebHistory, type RouterHistory, type RouteLocationNormalized } from 'vue-router'
import type { Pinia } from 'pinia'
import { useAuthStore } from '../stores/auth'
import AuthLayout from '../layouts/AuthLayout.vue'
import AppLayout from '../layouts/AppLayout.vue'
import LoginView from '../features/auth/LoginView.vue'
import { usePreferencesStore } from '../stores/preferences'
import PreferencesView from '../features/settings/PreferencesView.vue'
import DataManagementView from '../features/data-management/DataManagementView.vue'
import ReportsView from '../features/reports/ReportsView.vue'
import DashboardView from '../features/dashboard/DashboardView.vue'
import CategoriesView from '../features/categories/CategoriesView.vue'
import BudgetsView from '../features/planning/BudgetsView.vue'
import DebtsView from '../features/debts/DebtsView.vue'
import InvestmentsView from '../features/investments/InvestmentsView.vue'
import GoalsView from '../features/planning/GoalsView.vue'
import TransactionsView from '../features/transactions/TransactionsView.vue'
import AccountsView from '../features/accounts/AccountsView.vue'
import NotFoundView from '../layouts/NotFoundView.vue'

export function sessionRedirect(route: RouteLocationNormalized, auth: ReturnType<typeof useAuthStore>,
  preferences: ReturnType<typeof usePreferencesStore>) {
  if (auth.status === 'unauthenticated' && route.meta.requiresAuth) return { name: 'sign-in' }
  if (auth.status !== 'authenticated') return
  if (!preferences.current?.onboardingCompleted) {
    if (route.name !== 'onboarding') return { name: 'onboarding' }
  } else if (route.meta.guestOnly || route.name === 'onboarding') {
    return { name: 'dashboard' }
  }
}

export function createAppRouter(pinia: Pinia, history: RouterHistory = createWebHistory()) {
  const router = createRouter({
    history,
    routes: [
      { path: '/sign-in', component: AuthLayout, meta: { guestOnly: true }, children: [
        { path: '', name: 'sign-in', component: LoginView, meta: { title: 'Sign in' } },
      ] },
      { path: '/onboarding', component: AuthLayout, meta: { requiresAuth: true }, children: [
        { path: '', name: 'onboarding', component: PreferencesView, props: { onboarding: true }, meta: { title: 'Welcome' } },
      ] },
      { path: '/', component: AppLayout, meta: { requiresAuth: true }, children: [
        { path: '', name: 'dashboard', component: DashboardView, meta: { title: 'Dashboard' } },
        { path: 'reports', name: 'reports', component: ReportsView, meta: { title: 'Reports' } },
        { path: 'transactions', name: 'transactions', component: TransactionsView, meta: { title: 'Transactions' },
          props: route => ({ entryId: Number(route.query.entry) }) },
        { path: 'accounts/:id(\\d+)?', name: 'accounts', component: AccountsView, meta: { title: 'Accounts' } },
        { path: 'categories', name: 'categories', component: CategoriesView, meta: { title: 'Categories' } },
        { path: 'budgets', name: 'budgets', component: BudgetsView, meta: { title: 'Budgets' } },
        { path: 'debts', name: 'debts', component: DebtsView, meta: { title: 'Debts' } },
        { path: 'investments', name: 'investments', component: InvestmentsView, meta: { title: 'Investments' } },
        { path: 'goals', name: 'goals', component: GoalsView, meta: { title: 'Goals' } },
        { path: 'settings', name: 'settings', component: PreferencesView, meta: { title: 'Settings' } },
        { path: 'data-management', name: 'data-management', component: DataManagementView, meta: { title: 'Data management' } },
        { path: 'dashboard', redirect: { name: 'dashboard' } },
        { path: ':pathMatch(.*)*', name: 'not-found', component: NotFoundView, meta: { title: 'Page not found' } },
      ] },
    ],
  })
  const auth = useAuthStore(pinia)
  const preferences = usePreferencesStore(pinia)
  router.beforeEach(async to => {
    if (auth.status === 'loading') await auth.restore()
    return sessionRedirect(to, auth, preferences)
  })
  router.afterEach(to => { document.title = `${to.meta.title ?? 'Finventory'} · Finventory` })
  return router
}
