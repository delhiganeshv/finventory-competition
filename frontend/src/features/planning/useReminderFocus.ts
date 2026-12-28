import { computed, nextTick, watch } from 'vue'
import { useRoute } from 'vue-router'

export function useReminderFocus() {
  const route = useRoute()
  const focus = computed(() => Number(route?.query?.focus))
  const month = computed(() => {
    const value = String(route?.query?.month)
    return /^\d{4}-(0[1-9]|1[0-2])$/.test(value) ? value : undefined
  })
  function reveal() {
    if (!focus.value) return
    nextTick(() => document.getElementById('plan-' + focus.value)?.focus())
  }
  watch(focus, reveal)
  return { focus, month, reveal }
}
