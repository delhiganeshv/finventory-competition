<script setup lang="ts">
import { WalletCards } from '@lucide/vue'
import UiIcon from '../ui/UiIcon.vue'
</script>

<template>
  <div class="app-brand">
    <span class="brand-mark"><UiIcon :icon="WalletCards" :size="19" /></span>
    <span class="brand-name">Finventory</span>
  </div>
</template>

<style scoped>
.app-brand { display: flex; align-items: center; gap: .5rem; font: 700 1.125rem var(--app-font-heading); white-space: nowrap; }
.brand-mark {
  width: 36px; height: 36px; flex-shrink: 0;
  display: grid; place-items: center;
  border-radius: 50%; background: var(--app-accent); color: var(--app-on-accent);
}
</style>
