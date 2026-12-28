<script setup lang="ts">
import { useReminderFocus } from '../planning/useReminderFocus'
import { ref, watch } from 'vue'
import { apiRequest } from '../../api/client'
import { formatBusinessDate } from '../../utils/formatters'
import UiEmptyState from '../../components/ui/UiEmptyState.vue'
import UiLoadingState from '../../components/ui/UiLoadingState.vue'
import UiErrorState from '../../components/ui/UiErrorState.vue'
import UiToast from '../../components/ui/UiToast.vue'
import PlanCard from './PlanCard.vue'
import GoalDialog from './GoalDialog.vue'
import GoalHistory from './GoalHistory.vue'
import { usePlanData, type Goal, type GoalEntry, type Page } from './planning'

const reminder = useReminderFocus()
const findingGoal = ref(!!reminder.focus.value)
const archived = ref(false)
const page = ref(0)
const message = ref('')
const history = ref<Goal>()
const dialog = ref<{ mode: 'create' | 'edit' | 'archive' | GoalEntry['kind']; goal?: Goal }>()
const { data, loading, failed, refresh } = usePlanData(signal =>
  apiRequest<Page<Goal>>(`/goals?archived=${archived.value}&page=${page.value}`, { signal, cache: 'no-store' }))

watch(reminder.focus, id => {
  findingGoal.value = !!id
  if (page.value || archived.value) {
    archived.value = false
    page.value = 0
  } else if (data.value && id) locateGoal(data.value)
})
watch(archived, () => { page.value = 0; message.value = '' })
watch([page, archived], refresh, { immediate: true })
function locateGoal(result: Page<Goal>) {
  if (result.items.some(goal => goal.id === reminder.focus.value)) {
    findingGoal.value = false
    reminder.reveal()
  } else if ((page.value + 1) * result.size < result.totalElements) {
    page.value++
  } else {
    findingGoal.value = false
    message.value = 'This goal is no longer in the active list.'
  }
}

watch(data, result => {
  if (result && findingGoal.value) locateGoal(result)
  if (result && !result.items.length && page.value) page.value--
})

function reload(saved = false) {
  message.value = saved ? ({ create: 'Goal added.', edit: 'Goal updated.', archive: 'Goal archived.',
    CONTRIBUTION: 'Contribution recorded.', WITHDRAWAL: 'Withdrawal recorded.' })[dialog.value!.mode] : ''
  dialog.value = undefined
  refresh()
}
</script>

<template>
  <div>
    <div class="d-flex gap-2 align-items-center flex-wrap mb-3">
      <h1 class="me-auto mb-0">Goals</h1>
      <select v-model="archived" class="form-select w-auto" aria-label="Goal status">
        <option :value="false">Active</option>
        <option :value="true">Archived</option>
      </select>
      <button v-if="!archived" class="btn btn-primary" @click="dialog = { mode: 'create' }">Add goal</button>
    </div>
    <p class="text-body-secondary">Track savings separately from account balances and cash flow.</p>
    <UiToast v-if="message" class="mb-3 mw-100" :message="message" @dismiss="message = ''" />
    <UiLoadingState v-if="loading" message="Loading goals…" />
    <UiErrorState v-else-if="failed" title="Could not load goals" retryable @retry="refresh" />
    <template v-else-if="data">
      <UiEmptyState v-if="!data.items.length" :title="archived ? 'No archived goals' : 'No savings goals yet'"
        :description="archived ? undefined : 'Add a goal to start tracking contributions and withdrawals.'" />
      <div class="plans">
        <PlanCard v-for="goal in data.items" :key="goal.id" :id="'plan-' + goal.id" tabindex="-1" :plan="goal">
          <div v-if="goal.description || goal.targetDate" class="text-body-secondary">
            <p v-if="goal.description" class="description mb-1">{{ goal.description }}</p>
            <span v-if="goal.targetDate">By {{ formatBusinessDate(goal.targetDate) }}</span>
          </div>
          <template #actions>
            <template v-if="!goal.archived">
              <button class="btn btn-primary" @click="dialog = { mode: 'CONTRIBUTION', goal }">Contribute</button>
              <button class="btn btn-outline-primary" :disabled="goal.saved === '0'"
                @click="dialog = { mode: 'WITHDRAWAL', goal }">Withdraw</button>
            </template>
            <button class="btn btn-link" @click="history = goal">History</button>
            <template v-if="!goal.archived">
              <button class="btn btn-link" @click="dialog = { mode: 'edit', goal }">Edit</button>
              <button class="btn btn-link text-danger" @click="dialog = { mode: 'archive', goal }">Archive</button>
            </template>
          </template>
        </PlanCard>
      </div>
      <nav v-if="data.totalElements > data.size" class="d-flex align-items-center justify-content-center gap-2 mt-3"
        aria-label="Goal pages">
        <button class="btn btn-outline-primary" :disabled="!page" @click="page--">Previous</button>
        <span>Page {{ page + 1 }}</span>
        <button class="btn btn-outline-primary" :disabled="(page + 1) * data.size >= data.totalElements" @click="page++">Next</button>
      </nav>
    </template>
    <GoalDialog v-if="dialog" v-bind="dialog" @saved="reload(true)" @refresh="reload()" @close="dialog = undefined" />
    <GoalHistory v-if="history" :goal="history" :model-value="true" @update:model-value="history = undefined" />
  </div>
</template>

<style scoped>
[id^="plan-"]:focus { outline: 3px solid var(--app-primary); outline-offset: -3px; }
.plans { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 22rem), 1fr)); gap: 1rem; }
.description { white-space: pre-wrap; }
</style>
