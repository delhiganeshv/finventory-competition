<script setup lang="ts">
import { useReminderFocus } from '../planning/useReminderFocus'
import { ref, watch } from 'vue'
import { apiRequest } from '../../api/client'
import { usePreferencesStore } from '../../stores/preferences'
import UiLoadingState from '../../components/ui/UiLoadingState.vue'
import UiErrorState from '../../components/ui/UiErrorState.vue'
import UiEmptyState from '../../components/ui/UiEmptyState.vue'
import UiToast from '../../components/ui/UiToast.vue'
import { categories } from '../categories/categories'
import { businessToday, usePlanData, type Budget, type Page } from './planning'
import PlanCard from './PlanCard.vue'
import PlanDialog from './PlanDialog.vue'

const reminder = useReminderFocus()
const settings = usePreferencesStore().current!
const month = ref(reminder.month.value ?? businessToday().slice(0, 7))
async function monthlyLimits(value: string, signal: AbortSignal) {
  const limits: Budget[] = []
  for (let page = 0; ; page++) {
    const result = await apiRequest<Page<Budget>>(`/budgets?month=${value}&page=${page}&size=100`, { signal, cache: 'no-store' })
    limits.push(...result.items)
    if (!result.items.length || limits.length >= result.totalElements) return limits
  }
}

const { data, loading, failed, refresh } = usePlanData(async signal => {
  const [limits, expenses] = await Promise.all([
    monthlyLimits(month.value, signal),
    categories.list('EXPENSE', false, signal),
  ])
  return { limits, expenses }
})
const mode = ref<'create' | 'edit' | 'delete'>()
const current = ref<Budget>()
const amount = ref('')
const categoryId = ref<number | null>(null)
const selectedMonth = ref('')
const message = ref('')
watch(data, reminder.reveal)
watch(reminder.month, value => { if (value) month.value = value })
watch(month, () => {
  if (month.value) refresh()
}, { immediate: true })

function show(action: NonNullable<typeof mode.value>, budget?: Budget) {
  current.value = budget
  categoryId.value = budget?.categoryId ?? null
  amount.value = budget?.amount ?? ''
  selectedMonth.value = month.value
  mode.value = action
}

function save() {
  const item = current.value
  if (mode.value === 'delete' && item) {
    return apiRequest(`/budgets/${item.id}?version=${item.version}`, { method: 'DELETE' })
  }
  return apiRequest(item ? `/budgets/${item.id}` : '/budgets', {
    method: item ? 'PUT' : 'POST',
    json: { month: selectedMonth.value, categoryId: categoryId.value, amount: amount.value, version: item?.version },
  })
}

function reload(saved = false) {
  const action = { create: 'Budget added.', edit: 'Budget updated.', delete: 'Budget deleted.' }
  message.value = saved && mode.value ? action[mode.value] : ''
  mode.value = undefined
  if (saved && selectedMonth.value !== month.value) month.value = selectedMonth.value
  else refresh()
}
</script>

<template>
  <div>
    <div class="d-flex gap-2 align-items-center flex-wrap mb-3">
      <h1 class="me-auto mb-0">Budgets</h1>
      <input v-model="month" type="month" min="0001-01" max="9999-12" class="form-control w-auto mw-100" aria-label="Budget month" />
      <button class="btn btn-primary" :disabled="loading || failed || !month" @click="show('create')">Add budget</button>
    </div>
    <UiToast v-if="message" class="mb-3 mw-100" :message="message" @dismiss="message = ''" />
    <p v-if="!month" role="alert">Select a calendar month.</p>
    <UiLoadingState v-else-if="loading" message="Loading budgets…" />
    <UiErrorState v-else-if="failed" title="Could not load budgets" retryable @retry="refresh" />
    <template v-else-if="data">
      <UiEmptyState v-if="!data.limits.length" title="No budgets this month"
        description="Set a limit for overall spending or an expense category." />
      <template v-else>
        <p class="text-body-secondary">Posted expenses less refunds in each budget’s currency. Category limits track the selected category only.</p>
        <div class="plans">
          <PlanCard v-for="budget in data.limits" :key="budget.id" :id="'plan-' + budget.id" tabindex="-1" :plan="budget">
            <template #actions>
              <button class="btn btn-outline-primary" @click="show('edit', budget)">Edit</button>
              <button class="btn btn-link text-danger" @click="show('delete', budget)">Delete</button>
            </template>
          </PlanCard>
        </div>
      </template>
      <PlanDialog v-if="mode" v-model="amount" :currency="current?.currency ?? settings.reportingCurrency"
        :title="mode === 'delete' ? 'Delete budget' : current ? 'Edit budget' : 'Add budget'"
        :action="mode === 'delete' ? 'Delete budget' : 'Save budget'" :destructive="mode === 'delete'"
        :amount-label="mode === 'delete' ? undefined : 'Monthly limit'" :submit="save"
        conflict="Check for a duplicate monthly limit or refresh to review changes."
        @saved="reload(true)" @refresh="reload()" @close="mode = undefined">
        <p v-if="mode === 'delete'">Delete the {{ current?.categoryName ?? 'overall' }} budget for {{ month }}?
          All transactions stay in your history.</p>
        <template v-else>
          <label>Month<input v-model="selectedMonth" type="month" required min="0001-01" max="9999-12" class="form-control" /></label>
          <label>Scope
            <select v-model="categoryId" class="form-select">
              <option :value="null">Overall spending</option>
              <option v-if="current?.categoryId && !data.expenses.some(c => c.id === current?.categoryId)"
                :value="current.categoryId" disabled>{{ current.categoryName }} (archived)</option>
              <option v-for="c in data.expenses" :key="c.id" :value="c.id">{{ c.parentName ? c.parentName + ' / ' : '' }}{{ c.name }}</option>
            </select>
          </label>
        </template>
      </PlanDialog>
    </template>
  </div>
</template>

<style scoped>
[id^="plan-"]:focus { outline: 3px solid var(--app-primary); outline-offset: -3px; }
.plans { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 21rem), 1fr)); gap: 1rem; }
</style>
