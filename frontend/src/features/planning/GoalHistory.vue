<script setup lang="ts">
import { ref, watch } from 'vue'
import { apiRequest } from '../../api/client'
import { formatBusinessDate, formatCurrency } from '../../utils/formatters'
import UiDialog from '../../components/ui/UiDialog.vue'
import UiLoadingState from '../../components/ui/UiLoadingState.vue'
import UiEmptyState from '../../components/ui/UiEmptyState.vue'
import UiErrorState from '../../components/ui/UiErrorState.vue'
import { usePlanData, type Goal, type GoalEntry, type Page } from './planning'

const { goal } = defineProps<{ goal: Goal }>()
const open = defineModel<boolean>({ required: true })
const page = ref(0)
const { data, loading, failed, refresh } = usePlanData(signal =>
  apiRequest<Page<GoalEntry>>(`/goals/${goal.id}/entries?page=${page.value}`, { signal, cache: 'no-store' }))
watch(page, refresh, { immediate: true })
</script>

<template>
  <UiDialog v-model="open" title="Savings history">
    <h3 class="h5 text-break">{{ goal.name }}</h3>
    <p>{{ formatCurrency(goal.saved, goal.currency) }} saved · {{ goal.percentage }}% of target</p>
    <UiLoadingState v-if="loading" message="Loading entries…" />
    <UiErrorState v-else-if="failed" title="Could not load history" retryable @retry="refresh" />
    <template v-else-if="data">
      <UiEmptyState v-if="!data.items.length" title="No savings entries yet" />
      <ul v-else class="list-unstyled mb-0">
        <li v-for="entry in data.items" :key="entry.id" class="d-flex justify-content-between gap-2 border-top py-3 flex-wrap">
          <div>{{ entry.kind === 'CONTRIBUTION' ? 'Contribution' : 'Withdrawal' }}
            <small class="d-block text-body-secondary">{{ formatBusinessDate(entry.date) }}</small>
          </div>
          <strong class="numeric text-break" :class="entry.kind === 'WITHDRAWAL' ? 'text-danger' : 'text-success'">
            {{ entry.kind === 'WITHDRAWAL' ? '−' : '+' }}{{ formatCurrency(entry.amount, goal.currency) }}
          </strong>
        </li>
      </ul>
      <nav v-if="data.totalElements > data.size" class="d-flex gap-2 justify-content-between" aria-label="History pages">
        <button class="btn btn-outline-primary" :disabled="!page" @click="page--">Previous</button>
        <button class="btn btn-outline-primary" :disabled="(page + 1) * data.size >= data.totalElements" @click="page++">Next</button>
      </nav>
    </template>
  </UiDialog>
</template>
