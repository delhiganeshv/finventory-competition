<script setup lang="ts">
import { ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { LogOut } from '@lucide/vue'
import { useAuthStore } from '../stores/auth'
import { destinations, mobileGroups } from '../router/navigation'
import NotificationCenter from '../components/shared/NotificationCenter.vue'
import AppBrand from '../components/shared/AppBrand.vue'
import ThemeControl from '../components/shared/ThemeControl.vue'
import UiDialog from '../components/ui/UiDialog.vue'
import UiIcon from '../components/ui/UiIcon.vue'

const route = useRoute()
const auth = useAuthStore()
const availableDestinations = destinations.filter(destination => destination.enabled)
const plannedDestinations = destinations.filter(destination => !destination.enabled)
const main = ref<HTMLElement>()
const groupOpen = ref(false)
const selectedGroup = ref<typeof mobileGroups[number]>()
const signingOut = ref(false)
const logoutError = ref(false)

function showGroup(group: typeof mobileGroups[number]) {
  selectedGroup.value = group
  groupOpen.value = true
}

async function signOut() {
  signingOut.value = true
  logoutError.value = false
  try { await auth.logout() }
  catch { logoutError.value = true }
  finally { signingOut.value = false }
}

watch(() => route.path, () => {
  main.value?.scrollTo({ top: 0 })
  groupOpen.value = false
})
</script>

<template>
  <div class="app-shell">
    <a href="#main-content" class="skip-link visually-hidden-focusable">Skip to content</a>
    <aside class="sidebar">
      <AppBrand class="sidebar-brand" />
      <nav class="side-nav nav flex-column gap-1" aria-label="Main navigation">
        <RouterLink v-for="destination in availableDestinations" :key="destination.name" :to="destination.path" class="destination nav-link"
          :class="{ 'active': route.name === destination.name }" :title="destination.label">
          <UiIcon :icon="destination.icon" /><span class="destination-label">{{ destination.label }}</span>
        </RouterLink>
        <span v-if="plannedDestinations.length" class="planned-label small">Coming later</span>
        <span v-for="destination in plannedDestinations" :key="destination.name" class="destination nav-link unavailable" aria-disabled="true" :title="`${destination.label} — coming later`">
          <UiIcon :icon="destination.icon" /><span class="destination-label">{{ destination.label }}<span class="visually-hidden"> (coming later)</span></span>
        </span>
      </nav>
      <div class="sidebar-user">
        <span class="avatar" aria-hidden="true">{{ auth.user?.displayName.charAt(0).toUpperCase() }}</span>
        <span class="user-name text-truncate" :title="auth.user?.displayName">{{ auth.user?.displayName }}</span>
      </div>
    </aside>
    <header class="context-header">
      <AppBrand class="mobile-brand" />
      <div class="context-title h5 mb-0">{{ route.meta.title }}</div>
      <div class="header-actions d-flex align-items-center gap-2 ms-auto">
        <NotificationCenter />
        <ThemeControl v-if="route.name !== 'settings'" />
        <button type="button" class="btn btn-outline-primary logout-button" :disabled="signingOut" aria-label="Sign out"
          title="Sign out" @click="signOut"><UiIcon :icon="LogOut" /><span class="logout-label">{{ signingOut ? 'Signing out…' : 'Sign out' }}</span></button>
      </div>
    </header>
    <main id="main-content" ref="main" class="main-content" tabindex="-1">
      <div v-if="logoutError" role="alert" class="alert alert-danger">Unable to sign out. Please try again.</div>
      <RouterView />
    </main>
    <nav class="bottom-nav" aria-label="Mobile navigation">
      <template v-for="group in mobileGroups" :key="group.label">
        <RouterLink v-if="group.items.length === 1 && group.items[0].enabled" :to="group.items[0].path"
          class="bottom-item" :class="{ active: route.name === group.items[0].name }">
          <UiIcon :icon="group.icon" /><span>{{ group.label }}</span>
        </RouterLink>
        <span v-else-if="group.items.length === 1" class="bottom-item unavailable" aria-disabled="true">
          <UiIcon :icon="group.icon" /><span>{{ group.label }}<span class="visually-hidden"> (coming later)</span></span>
        </span>
        <button v-else type="button" class="bottom-item" aria-haspopup="dialog" :class="{ active: group.items.some(item => item.name === route.name) }" @click="showGroup(group)">
          <UiIcon :icon="group.icon" /><span>{{ group.label }}</span>
        </button>
      </template>
    </nav>
    <UiDialog v-model="groupOpen" :title="selectedGroup?.label ?? 'Navigation'">
      <ul class="list-unstyled mb-0 d-grid gap-2">
        <li v-for="destination in selectedGroup?.items" :key="destination.name">
          <RouterLink v-if="destination.enabled" :to="destination.path" class="destination nav-link" @click="groupOpen = false">
            <UiIcon :icon="destination.icon" /> {{ destination.label }}
          </RouterLink>
          <span v-else class="destination unavailable" aria-disabled="true">
            <UiIcon :icon="destination.icon" /> {{ destination.label }} <small class="ms-auto">Coming later</small>
          </span>
        </li>
      </ul>
    </UiDialog>
  </div>
</template>

<style scoped>
.app-shell {
  display: grid;
  grid-template: 'header' auto 'main' minmax(0, 1fr) 'bottom' auto / minmax(0, 1fr);
  height: 100vh; height: 100dvh; overflow: hidden;
}
.skip-link { position: absolute; top: 0; left: 0; padding: .75rem; background: var(--app-surface-container-lowest); z-index: 5; }
.sidebar, .planned-label { display: none; }
@media (max-width: 379px) {
  .mobile-brand :deep(.brand-name) { position: absolute; width: 1px; height: 1px; overflow: hidden; clip-path: inset(50%); }
}
.context-header {
  grid-area: header; display: flex; align-items: center; gap: .5rem;
  min-width: 0; min-height: 64px;
  padding: max(.5rem, env(safe-area-inset-top)) max(.75rem, env(safe-area-inset-right)) .5rem max(.75rem, env(safe-area-inset-left));
  background: var(--app-surface-container-lowest); border-bottom: 1px solid var(--app-outline-variant);
}
.context-title, .logout-label { display: none; }
.logout-button { display: flex; align-items: center; justify-content: center; gap: .5rem; min-width: 44px; padding-inline: .625rem; }
.main-content { grid-area: main; overflow-y: auto; min-width: 0; min-height: 0; padding: 1rem max(1rem, env(safe-area-inset-right)) 1rem max(1rem, env(safe-area-inset-left)); overflow-wrap: anywhere; }
.bottom-nav {
  grid-area: bottom; display: grid; grid-template-columns: repeat(5, minmax(0, 1fr));
  padding: .25rem env(safe-area-inset-right) max(.25rem, env(safe-area-inset-bottom)) env(safe-area-inset-left);
  background: var(--app-surface-container-lowest); border-top: 1px solid var(--app-outline-variant);
}
.bottom-item { display: flex; flex-direction: column; align-items: center; justify-content: center; gap: .125rem; min-height: 48px; border: 0; background: transparent; color: var(--bs-body-color); font-size: .75rem; text-decoration: none; padding: .25rem 0; border-radius: var(--app-radius); }
.destination { display: flex; align-items: center; gap: .75rem; color: var(--bs-body-color); padding: .625rem .75rem; border-radius: var(--app-radius); min-height: 44px; }
.destination :deep(svg) { flex-shrink: 0; }
.destination.active, .bottom-item.active { background: var(--app-accent); color: var(--app-on-accent); font-weight: 600; }
.unavailable { color: var(--bs-secondary-color); }
.unavailable :deep(svg) { opacity: .7; }
.sidebar-user { display: flex; align-items: center; gap: .5rem; border-top: 1px solid var(--app-outline-variant); padding: .75rem 0 0; margin-top: auto; min-width: 0; }
.avatar { display: grid; place-items: center; flex: 0 0 32px; height: 32px; border-radius: 50%; background: var(--app-accent); color: var(--app-on-accent); }
@media (min-width: 768px) {
  .app-shell { grid-template: 'sidebar header' 64px 'sidebar main' minmax(0, 1fr) / 76px minmax(0, 1fr); }
  .sidebar { grid-area: sidebar; display: flex; flex-direction: column; gap: 1rem; overflow-y: auto; background: var(--app-surface-container-low); border-right: 1px solid var(--app-outline-variant); padding: 1rem .5rem; }
  .sidebar-brand { justify-content: center; }
  .sidebar-brand :deep(.brand-name), .destination-label, .user-name { position: absolute; width: 1px; height: 1px; overflow: hidden; clip-path: inset(50%); white-space: nowrap; }
  .side-nav .destination { justify-content: center; }
  .sidebar-user { justify-content: center; }
  .bottom-nav, .mobile-brand { display: none; }
  .context-title, .logout-label { display: block; }
  .context-header { padding: .5rem 1.5rem; }
  .main-content { padding: 1.5rem; }
}
@media (min-width: 1200px) {
  .app-shell { grid-template-columns: 240px minmax(0, 1fr); }
  .sidebar { padding: 1rem; }
  .sidebar-brand { justify-content: start; padding-inline: .5rem; }
  .sidebar-brand :deep(.brand-name), .destination-label, .user-name { position: static; width: auto; height: auto; overflow: hidden; clip-path: none; }
  .side-nav .destination, .sidebar-user { justify-content: start; }
  .planned-label { display: block; color: var(--bs-secondary-color); padding: .5rem .75rem 0; }
}
</style>
