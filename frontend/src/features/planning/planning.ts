import { onUnmounted, ref, shallowRef } from 'vue'
import { usePreferencesStore } from '../../stores/preferences'

interface Plan {
  id: number
  version: number
  currency: string
  remaining: string
  percentage: string
}

export interface Budget extends Plan {
  month: string
  categoryId: number | null
  categoryName: string | null
  amount: string
  utilized: string
  overspent: string
}

export interface Goal extends Plan {
  name: string
  description: string | null
  target: string
  targetDate: string | null
  saved: string
  completed: boolean
  archived: boolean
}

export interface GoalEntry {
  id: number
  kind: 'CONTRIBUTION' | 'WITHDRAWAL'
  amount: string
  date: string
}

export interface Page<T> {
  items: T[]
  page: number
  size: number
  totalElements: number
}

export function businessToday() {
  return new Intl.DateTimeFormat('sv-SE', { timeZone: usePreferencesStore().current!.timezone }).format(new Date())
}

export function usePlanData<T>(fetchData: (signal: AbortSignal) => Promise<T>) {
  const data = shallowRef<T>()
  const loading = ref(false)
  const failed = ref(false)
  let controller: AbortController | undefined

  async function refresh() {
    controller?.abort()
    controller = new AbortController()
    const { signal } = controller
    loading.value = true
    failed.value = false
    data.value = undefined
    try {
      const result = await fetchData(signal)
      if (!signal.aborted) data.value = result
    } catch {
      if (!signal.aborted) failed.value = true
    } finally {
      if (!signal.aborted) loading.value = false
    }
  }

  onUnmounted(() => controller?.abort())
  return { data, loading, failed, refresh }
}
