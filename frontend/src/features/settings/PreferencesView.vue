<script setup lang="ts">
import DataManagement from './DataManagement.vue'
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { Check, Monitor, Moon, Sun } from '@lucide/vue'
import { ApiError } from '../../api/client'
import UiIcon from '../../components/ui/UiIcon.vue'
import { useAuthStore } from '../../stores/auth'
import { deepTeal, editable, usePreferencesStore } from '../../stores/preferences'

const props = defineProps<{ onboarding?: boolean }>()
const auth = useAuthStore()
const preferences = usePreferencesStore()
const router = useRouter()
const draft = ref(editable(preferences.current!))
const error = ref('')
const saved = ref(false)
const signingOut = ref(false)
const modes = [
  { value: 'LIGHT', label: 'Light', icon: Sun },
  { value: 'DARK', label: 'Dark', icon: Moon },
  { value: 'SYSTEM', label: 'System', icon: Monitor },
] as const
const accents = [
  { label: 'Deep teal', value: deepTeal },
  { label: 'Blue', value: '#245CB0' },
  { label: 'Violet', value: '#675791' },
  { label: 'Berry', value: '#A33160' },
  { label: 'Amber', value: '#9A5500' },
]
const currencies = [...new Set(['INR', draft.value.reportingCurrency, ...Intl.supportedValuesOf('currency')])]
const zones = [...new Set(['Asia/Kolkata', 'UTC', draft.value.timezone, ...Intl.supportedValuesOf('timeZone')])]
const initials = computed(() => auth.user?.displayName.trim().split(/\s+/).slice(0, 2)
  .map(part => part.charAt(0)).join('').toUpperCase())
const changed = computed(() => {
  const current = preferences.current
  return current && (Object.keys(draft.value) as (keyof typeof draft.value)[])
    .some(key => current[key] !== draft.value[key])
})

watch(draft, () => {
  saved.value = false
  error.value = ''
}, { deep: true, flush: 'sync' })

async function submit() {
  error.value = ''
  saved.value = false
  try {
    if (!await preferences.save(draft.value, props.onboarding)) return
    if (props.onboarding) await router.replace({ name: 'dashboard' })
    else {
      draft.value = editable(preferences.current!)
      saved.value = true
    }
  } catch (failure) {
    error.value = failure instanceof ApiError && failure.problem.status === 400
      ? 'Check your reporting currency, timezone, theme and accent, then try again.'
      : 'We couldn’t confirm your changes. Check your connection and try again.'
  }
}

async function signOut() {
  signingOut.value = true
  try { await auth.logout() }
  catch { error.value = 'Unable to sign out. Please try again.' }
  finally { signingOut.value = false }
}
</script>

<template>
  <form class="preferences" :class="{ welcome: onboarding }" @submit.prevent="submit">
    <div v-if="onboarding">
      <h1 class="h3 mb-2">Welcome, {{ auth.user?.displayName }}</h1>
      <p class="text-body-secondary mb-0">Choose how Finventory displays your reports. You can change these settings later.</p>
    </div>
    <h1 v-else class="settings-title h3 mb-0">Settings</h1>
    <fieldset class="panels" :disabled="preferences.saving || signingOut">
      <section class="card p-3 p-sm-4 d-grid gap-3 align-content-start">
        <div v-if="!onboarding" class="d-flex align-items-center gap-3">
          <span class="profile-initials" aria-hidden="true">{{ initials }}</span>
          <div>
            <h2 class="h5 mb-1">{{ auth.user?.displayName }}</h2>
            <span v-if="auth.user?.email" class="small text-body-secondary">{{ auth.user.email }}</span>
          </div>
        </div>
        <h2 v-else class="h5 mb-0">Regional preferences</h2>
        <div class="regional">
          <label>Reporting currency
            <select v-model="draft.reportingCurrency" required class="form-select mt-1">
              <option v-for="code in currencies" :key="code">{{ code }}</option>
            </select>
          </label>
          <label>Timezone
            <select v-model="draft.timezone" required class="form-select mt-1">
              <option v-for="zone in zones" :key="zone">{{ zone }}</option>
            </select>
          </label>
        </div>
      </section>
      <section class="card p-3 p-sm-4 d-grid gap-3 align-content-start">
        <h2 class="h5 mb-0">Appearance</h2>
        <div class="d-flex align-items-center flex-wrap gap-2 justify-content-between">
          Theme
          <div class="btn-group" role="group" aria-label="Theme">
            <button v-for="mode in modes" :key="mode.value" type="button" class="btn d-flex align-items-center justify-content-center gap-1"
              :aria-pressed="draft.appearance === mode.value" @click="draft.appearance = mode.value">
              <UiIcon :icon="mode.icon" :size="16" />{{ mode.label }}
            </button>
          </div>
        </div>
        <div v-if="!onboarding" class="border-top pt-3 d-flex flex-wrap gap-2 align-items-center justify-content-between">
          Accent color
          <div role="group" aria-label="Accent color" class="d-flex flex-wrap align-items-center gap-1">
            <button v-for="color in accents" :key="color.value" type="button" class="swatch"
              :style="{ '--swatch': color.value }" :aria-label="color.label" :title="color.label"
              :aria-pressed="draft.accent === color.value" @click="draft.accent = color.value">
              <UiIcon v-if="draft.accent === color.value" :icon="Check" :size="18" />
            </button>
            <input type="color" class="form-control form-control-color" :value="draft.accent"
              aria-label="Custom accent color" title="Custom accent color"
              @input="draft.accent = ($event.target as HTMLInputElement).value.toUpperCase()" />
          </div>
        </div>
      </section>
    </fieldset>
    <div class="d-flex align-items-center flex-wrap gap-3">
      <button v-if="onboarding" type="button" class="btn btn-link" :disabled="preferences.saving || signingOut"
        @click="signOut">Sign out</button>
      <span v-if="error" role="alert" class="text-danger">{{ error }}</span>
      <span v-if="saved" role="status" class="text-primary">Changes saved</span>
      <button type="submit" class="btn btn-primary ms-auto"
        :disabled="preferences.saving || signingOut || (!onboarding && !changed)">
        {{ preferences.saving ? 'Saving…' : onboarding ? 'Continue to dashboard' : 'Save changes' }}
      </button>
    </div>
  </form>
  <DataManagement v-if="!onboarding" />
</template>

<style scoped>
.preferences { display: grid; gap: 1.5rem; width: min(100%, 68.75rem); min-width: 0; overflow-wrap: anywhere; }
.welcome { max-width: 32rem; gap: 1rem; }
.panels, .regional { display: grid; grid-template-columns: minmax(0, 1fr); gap: 1rem; }
.regional label { font-size: .875rem; font-weight: 500; }
.profile-initials { display: grid; place-items: center; flex: 0 0 48px; height: 48px; border-radius: 50%; background: var(--app-accent); color: var(--app-on-accent); font-weight: 600; }
.btn-group { background: var(--app-surface-container); border-radius: var(--app-radius); }
.btn-group .btn { color: var(--bs-body-color); font-size: .875rem; padding-inline: .625rem; }
.btn-group .btn[aria-pressed="true"] { background: var(--app-accent); color: var(--app-on-accent); }
.swatch { width: 44px; height: 44px; border-radius: 50%; background: var(--swatch); border: 5px solid var(--app-surface-container-lowest); color: white; padding: 0; }
.swatch[aria-pressed="true"] { outline: 2px solid var(--bs-body-color); outline-offset: -2px; }
@media (min-width: 576px) {
  .regional { grid-template-columns: minmax(8rem, 2fr) minmax(0, 3fr); }
}
@media (min-width: 768px) {
  .settings-title { position: absolute; clip-path: inset(50%); }
}
@media (min-width: 992px) {
  .preferences:not(.welcome) .panels { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 1.5rem; align-items: start; }
}
</style>
