<script setup lang="ts">
import { useAuthStore } from '../stores/auth'
import AppBrand from '../components/shared/AppBrand.vue'
import ThemeControl from '../components/shared/ThemeControl.vue'
const auth = useAuthStore()
</script>

<template>
  <div class="auth-layout">
    <header class="auth-header d-flex align-items-center justify-content-between gap-2">
      <AppBrand />
      <ThemeControl v-if="auth.status === 'unauthenticated'" />
    </header>
    <main class="auth-main">
      <slot><RouterView /></slot>
    </main>
    <footer class="auth-footer text-body-secondary small">Finventory · Personal Ledger</footer>
  </div>
</template>

<style scoped>
.auth-layout {
  min-height: 100vh; min-height: 100dvh;
  display: grid; grid-template-rows: auto 1fr auto;
  max-width: 1200px; margin-inline: auto;
  padding: max(1.5rem, env(safe-area-inset-top)) max(1rem, env(safe-area-inset-right)) max(1.5rem, env(safe-area-inset-bottom)) max(1rem, env(safe-area-inset-left));
}
.auth-main { display: grid; align-content: center; justify-items: center; padding-block: 2rem; min-width: 0; }
.auth-main :deep(.card) { width: min(100%, 32rem); }
.auth-footer { border-top: 1px solid var(--app-outline-variant); padding-top: 1rem; }
</style>
