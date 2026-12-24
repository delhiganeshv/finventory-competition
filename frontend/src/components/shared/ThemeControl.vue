<script setup lang="ts">
import { useAppearance, type Appearance } from '../../composables/useAppearance'
import { ref } from 'vue'
import { usePreferencesStore } from '../../stores/preferences'

const preferences = usePreferencesStore()
const { appearance, setAppearance } = useAppearance()
const failed = ref(false)

async function change(select: HTMLSelectElement) {
  failed.value = false
  const value = select.value as Appearance
  if (!preferences.current) return setAppearance(value)
  select.value = appearance.value
  try {
    await preferences.save({ ...preferences.current, appearance: value.toUpperCase() as Uppercase<Appearance> })
  } catch {
    failed.value = true
  }
}
</script>

<template>
  <select class="form-select theme-control" aria-label="Appearance" :value="appearance"
    :disabled="preferences.saving" @change="change($event.target as HTMLSelectElement)">
    <option value="system">System</option>
    <option value="light">Light</option>
    <option value="dark">Dark</option>
  </select>
  <span v-if="failed" role="alert" class="small text-danger">Theme save failed. Retry.</span>
</template>

<style scoped>
.theme-control { width: auto; font-size: var(--app-font-body-md); }
</style>
