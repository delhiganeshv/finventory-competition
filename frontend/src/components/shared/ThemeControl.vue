<script setup lang="ts">
import { useAppearance, type Appearance } from '../../composables/useAppearance'
const { appearance, setAppearance } = useAppearance()
</script>

<template>
  <select class="form-select theme-control" aria-label="Appearance" :value="appearance"
    @change="setAppearance(($event.target as HTMLSelectElement).value as Appearance)">
    <option value="system">System</option>
    <option value="light">Light</option>
    <option value="dark">Dark</option>
  </select>
</template>

<style scoped>
.theme-control { width: auto; font-size: var(--app-font-body-md); }
</style>
