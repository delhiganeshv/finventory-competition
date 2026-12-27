<script setup lang="ts">
import { computed, ref } from 'vue'
import { apiRequest } from '../../api/client'
import { usePreferencesStore } from '../../stores/preferences'
import { formatCurrency } from '../../utils/formatters'
import PlanDialog from './PlanDialog.vue'
import { businessToday, type Goal, type GoalEntry } from './planning'

const { mode, goal } = defineProps<{ mode: 'create' | 'edit' | 'archive' | GoalEntry['kind']; goal?: Goal }>()
const emit = defineEmits<{ saved: []; close: []; refresh: [] }>()
const title = { create: 'Add goal', edit: 'Edit goal', archive: 'Archive goal',
  CONTRIBUTION: 'Add contribution', WITHDRAWAL: 'Withdraw savings' }[mode]
const details = mode === 'create' || mode === 'edit'
const currency = goal?.currency ?? usePreferencesStore().current!.reportingCurrency
const today = businessToday()
const name = ref(goal?.name ?? '')
const description = ref(goal?.description ?? '')
const amount = ref(details ? goal?.target ?? '' : '')
const date = ref(details ? goal?.targetDate ?? '' : today)
const conflict = computed(() => mode === 'WITHDRAWAL'
  ? 'Check available savings and refresh for recent changes.' : 'The goal has changed. Refresh to review it.')
const operations = new Map<string, string>()

function submit() {
  const version = goal?.version
  if (mode === 'archive' && goal) {
    return apiRequest(`/goals/${goal.id}/archive`, { method: 'POST', json: { version } })
  }
  const json = details
    ? { name: name.value.trim(), description: description.value.trim() || null, amount: amount.value, targetDate: date.value || null, version }
    : { kind: mode, amount: amount.value, date: date.value, version }
  if (mode === 'edit' && goal) return apiRequest(`/goals/${goal.id}`, { method: 'PUT', json })
  const payload = JSON.stringify(json)
  const key = operations.get(payload) ?? crypto.randomUUID()
  operations.set(payload, key)
  return apiRequest(goal ? `/goals/${goal.id}/entries` : '/goals', {
    method: 'POST', json, headers: { 'Idempotency-Key': key },
  })
}
</script>

<template>
  <PlanDialog v-model="amount" :title="title" :action="details ? 'Save goal' : title" :currency="currency"
    :amount-label="details ? 'Target amount' : mode === 'archive' ? undefined : 'Amount'"
    :submit="submit" :conflict="conflict" @saved="emit('saved')" @refresh="emit('refresh')" @close="emit('close')">
    <template v-if="details">
      <label>Goal name<input v-model="name" class="form-control" required maxlength="100" pattern=".*\S.*" /></label>
      <label>Description (optional)<textarea v-model="description" class="form-control" maxlength="500" rows="2" /></label>
      <small class="text-body-secondary">Keep account and card identifiers out of these fields.</small>
      <label>Target date (optional)<input v-model="date" class="form-control" type="date" min="0001-01-01" max="9999-12-31" /></label>
    </template>
    <p v-else-if="mode === 'archive'">Archive <strong>{{ goal?.name }}</strong>? You can still view its history.
      Archiving permanently closes it to edits, contributions and withdrawals.</p>
    <template v-else-if="goal">
      <p class="mb-0"><strong>{{ goal.name }}</strong> · {{ formatCurrency(goal.saved, currency) }} saved</p>
      <p class="mb-0 text-body-secondary">This updates virtual savings only. Your account balances stay the same.</p>
      <label>Date<input v-model="date" type="date" required min="0001-01-01" :max="today" class="form-control" /></label>
    </template>
  </PlanDialog>
</template>
