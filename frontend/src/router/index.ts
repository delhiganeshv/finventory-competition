import { createRouter, createWebHistory, type RouterHistory } from 'vue-router'
import type { Pinia } from 'pinia'
import { useAuthStore } from '../stores/auth'
import AuthLayout from '../layouts/AuthLayout.vue'
import AppLayout from '../layouts/AppLayout.vue'
import LoginView from '../features/auth/LoginView.vue'
import DashboardView from '../features/dashboard/DashboardView.vue'
import NotFoundView from '../layouts/NotFoundView.vue'

export function createAppRouter(pinia: Pinia, history: RouterHistory = createWebHistory()) {
  const router = createRouter({
    history,
    routes: [
      { path: '/sign-in', component: AuthLayout, meta: { guestOnly: true }, children: [
        { path: '', name: 'sign-in', component: LoginView, meta: { title: 'Sign in' } },
      ] },
      { path: '/', component: AppLayout, meta: { requiresAuth: true }, children: [
        { path: '', name: 'dashboard', component: DashboardView, meta: { title: 'Dashboard' } },
        { path: 'dashboard', redirect: { name: 'dashboard' } },
        { path: ':pathMatch(.*)*', name: 'not-found', component: NotFoundView, meta: { title: 'Page not found' } },
      ] },
    ],
  })
  const auth = useAuthStore(pinia)
  router.beforeEach(async to => {
    if (auth.status === 'loading') await auth.restore()
    if (to.meta.requiresAuth && auth.status === 'unauthenticated') return { name: 'sign-in' }
    if (to.meta.guestOnly && auth.status === 'authenticated') return { name: 'dashboard' }
  })
  router.afterEach(to => { document.title = `${to.meta.title ?? 'Finventory'} · Finventory` })
  return router
}
