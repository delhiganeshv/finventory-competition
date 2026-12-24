import { defineStore } from 'pinia'
import { ref } from 'vue'
import { apiRequest, ApiError } from '../api/client'
import { useAppearance, type Appearance } from '../composables/useAppearance'

export const deepTeal = '#005151'
export interface EditablePreferences {
  reportingCurrency: string
  timezone: string
  appearance: Uppercase<Appearance>
  accent: string
}

interface Preferences extends EditablePreferences {
  language: string
  locale: string
  onboardingCompleted: boolean
}

export function editable(values: EditablePreferences): EditablePreferences {
  const { reportingCurrency, timezone, appearance, accent } = values
  return { reportingCurrency, timezone, appearance, accent }
}

export const usePreferencesStore = defineStore('preferences', () => {
  const current = ref<Preferences | null>(null)
  const saving = ref(false)
  let generation = 0

  function apply(values: Preferences) {
    const theme = useAppearance()
    theme.setAppearance(values.appearance.toLowerCase() as Appearance)
    theme.setAccent(values.accent === deepTeal ? null : values.accent)
    current.value = values
  }

  function reset() {
    generation++
    saving.value = false
    if (current.value) {
      const theme = useAppearance()
      theme.setAppearance('system')
      theme.setAccent(null)
    }
    current.value = null
  }

  async function load() {
    const session = generation
    const values = await apiRequest<Preferences>('/users/me/preferences', { cache: 'no-store' })
    if (session === generation) apply(values)
  }

  async function save(input: EditablePreferences, onboarding = false) {
    if (!current.value || saving.value) return false
    const session = generation
    saving.value = true
    try {
      const values = await apiRequest<Preferences>(onboarding ? '/users/me/onboarding/complete' : '/users/me/preferences', {
        method: onboarding ? 'POST' : 'PUT', json: editable(input),
      })
      if (session !== generation) return false
      apply(values)
      return true
    } catch (error) {
      // Another tab or a lost response may have completed the first request.
      if (onboarding && error instanceof ApiError && error.problem.status === 409 && session === generation) {
        await load()
        return session === generation && current.value?.onboardingCompleted
      }
      throw error
    } finally {
      if (session === generation) saving.value = false
    }
  }

  return { current, saving, load, save, reset }
})
