<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { apiRequest } from '../../api/client'
import { formatBusinessDate, formatCurrency } from '../../utils/formatters'
import { usePlanData } from '../planning/planning'
import UiDialog from '../../components/ui/UiDialog.vue'
import UiErrorState from '../../components/ui/UiErrorState.vue'
import UiLoadingState from '../../components/ui/UiLoadingState.vue'
import TransactionDialog from './TransactionDialog.vue'
import { frequencies, states, type Calendar, type Payment, type Rule } from './recurring'
import { postingTypes, statuses, type Entry } from './transactions'

const props = defineProps<{ revision: number }>()
const emit = defineEmits<{ show: [id: number] }>()
const route = useRoute()
const router = useRouter()
const { data, loading, failed, refresh } = usePlanData(signal =>
  apiRequest<Calendar>('/recurring', { signal, cache: 'no-store' }))
const editing = ref<Rule>()
const form = ref(false)
const selected = ref<Rule>()
const ending = ref<Rule>()
const busy = ref(false)
const message = ref('')
const error = ref('')
const page = ref(0)
const history = usePlanData(signal =>
  apiRequest<Payment[]>(`/recurring/${selected.value!.id}/history?page=${page.value}`, { signal }))
function dueLabel(item: Pick<Payment, 'date' | 'ruleId' | 'status'>, today: string) {
  if (item.date < today) return item.status === 'PENDING' && !item.ruleId ? 'Expected' : 'Overdue'
  return item.date === today ? 'Due today' : 'Upcoming'
}

const rows = computed(() => {
  if (!data.value) return []
  const forecasts = data.value.rules.flatMap(rule => rule.state === 'ACTIVE' && rule.nextDate
    ? [{ id: rule.id, ruleId: rule.id, date: rule.nextDate, title: rule.title, amount: rule.amount,
        currency: rule.currency, status: 'Scheduled', issue: rule.problem, forecast: true }] : [])
  return [...forecasts, ...data.value.payments.map(item => ({ ...item, forecast: false }))]
    .sort((a, b) => a.date.localeCompare(b.date))
})

watch(() => props.revision, refresh, { immediate: true })
watch([selected, page], () => { if (selected.value) history.refresh() })
watch([() => route.query.rule, data], ([id, calendar]) => {
  if (id && calendar) {
    inspect(Number(id))
    router.replace({ query: {} })
  }
})

function inspect(id: number) {
  page.value = 0
  selected.value = data.value?.rules.find(item => item.id === id)
}
function edit(rule?: Rule) {
  selected.value = undefined
  editing.value = rule
  message.value = error.value = ''
  form.value = true
}
async function done() {
  form.value = false
  ending.value = undefined
  selected.value = undefined
  message.value = 'Schedule updated.'
  error.value = ''
  await refresh()
}
async function change(rule: Rule, state: Rule['state']) {
  busy.value = true
  error.value = ''
  try {
    await apiRequest(`/recurring/${rule.id}/state`, { method: 'POST', json: { state, version: rule.version } })
    await done()
  } catch {
    ending.value = undefined
    error.value = 'Could not update this rule. Refresh to check its current state.'
  } finally { busy.value = false }
}
function review(id: number) {
  selected.value = undefined
  emit('show', id)
}
</script>

<template>
  <div class="d-grid gap-3">
    <div class="d-flex flex-wrap align-items-center gap-2">
      <button class="btn btn-primary" @click="edit()">New recurring rule</button>
      <button class="btn btn-outline-primary" :disabled="loading || busy" @click="refresh()">Refresh</button>
    </div>
    <UiLoadingState v-if="loading" message="Loading payment dates…" />
    <UiErrorState v-else-if="failed" title="Could not load rules and payments" retryable @retry="refresh" />
    <template v-else-if="data">
      <p v-if="error" class="alert alert-danger mb-0" role="alert">{{ error }}</p>
      <p v-else-if="message" class="mb-0" role="status">{{ message }}</p>
      <section class="card p-3">
        <h2 class="h5 mb-2">Upcoming payments</h2>
        <p v-if="!rows.length" class="mt-3 mb-0">No dated payments coming up.</p>
        <button v-for="item in rows" :key="(item.forecast ? 'rule' : 'entry') + item.id"
          class="payment btn text-start border-top rounded-0 py-3 px-0" @click="item.forecast ? inspect(item.id) : review(item.id)">
          <span class="text-break">
            <strong>{{ item.title }}</strong>
            <small class="d-block" :class="dueLabel(item, data.today) === 'Overdue' ? 'text-danger' : 'text-body-secondary'">
              {{ formatBusinessDate(item.date) }} · {{ dueLabel(item, data.today) }}
              · {{ item.forecast ? 'Scheduled' : statuses[item.status as Entry['status']] }}
              {{ item.ruleId ? ' · Rule #' + item.ruleId : '' }}
            </small>
            <small v-if="item.issue" class="d-block text-danger">{{ item.issue }}</small>
          </span>
          <span class="numeric text-break">{{ formatCurrency(item.amount, item.currency) }}</span>
        </button>
      </section>
      <h2 class="h5 mb-0">Recurring rules</h2>
      <p v-if="!data.rules.length">Create a rule to repeat income, expenses or transfers.</p>
      <div class="rules">
        <article v-for="rule in data.rules" :key="rule.id" class="card p-3 gap-2">
          <h3 class="h6 mb-0 text-break">{{ rule.title }} · {{ formatCurrency(rule.amount, rule.currency) }}</h3>
          <small class="text-body-secondary text-break">{{ rule.accountName }} / {{ rule.destinationName ?? rule.categoryName }}</small>
          <span>{{ frequencies[rule.frequency] }} · {{ states[rule.state] }} · {{ rule.automatic ? 'Automatic' : 'Review first' }}</span>
          <span v-if="rule.nextDate">Next {{ formatBusinessDate(rule.nextDate) }}</span>
          <p v-if="rule.problem" role="alert" class="text-danger mb-0">{{ rule.problem }}</p>
          <div class="d-flex flex-wrap gap-2 mt-auto">
            <button class="btn btn-outline-primary" @click="inspect(rule.id)">Details &amp; history</button>
            <template v-if="rule.state !== 'COMPLETED'">
              <button class="btn btn-outline-primary" @click="edit(rule)">Edit</button>
              <button :disabled="busy" class="btn btn-outline-primary" @click="change(rule, rule.state === 'ACTIVE' ? 'PAUSED' : 'ACTIVE')">
                {{ rule.state === 'ACTIVE' ? 'Pause' : 'Resume & catch up' }}
              </button>
              <button :disabled="busy" class="btn btn-outline-danger" @click="ending = rule">End</button>
            </template>
          </div>
        </article>
      </div>
    </template>
    <TransactionDialog v-if="form" recurring :rule="editing" @close="form = false" @scheduled="done" />
    <UiDialog :model-value="!!ending" title="End recurring rule?" @update:model-value="ending = undefined">
      <p>Stop all future payments for {{ ending?.title }}? Existing entries stay in your history. This rule will be completed permanently.</p>
      <div class="d-flex gap-2">
        <button class="btn btn-outline-primary" :disabled="busy" @click="ending = undefined">Keep rule</button>
        <button v-if="ending" class="btn btn-danger" :disabled="busy" @click="change(ending, 'COMPLETED')">End rule</button>
      </div>
    </UiDialog>
    <UiDialog :model-value="!!selected" title="Recurring rule" @update:model-value="selected = undefined">
      <template v-if="selected">
        <h3 class="h5 text-break">{{ selected.title }}</h3>
        <p>{{ postingTypes[selected.type] }} · {{ formatCurrency(selected.amount, selected.currency) }} · {{ frequencies[selected.frequency] }}
          <br />{{ formatBusinessDate(selected.startDate) }} – {{ selected.endDate ? formatBusinessDate(selected.endDate) : 'No end date' }}
          <br />{{ selected.accountName }} / {{ selected.destinationName ?? selected.categoryName }}
          <br />{{ states[selected.state] }} · {{ selected.automatic ? 'Automatic posting' : 'Pending review' }}</p>
        <p v-if="selected.nextDate">Next date {{ formatBusinessDate(selected.nextDate) }}</p>
        <p v-if="selected.problem" class="alert alert-warning">{{ selected.problem }}</p>
        <button v-if="selected.state !== 'COMPLETED'" class="btn btn-outline-primary mb-3" @click="edit(selected)">Edit rule</button>
        <h3 class="h6">Generated transactions</h3>
        <UiLoadingState v-if="history.loading.value" message="Loading history…" />
        <UiErrorState v-else-if="history.failed.value" title="History unavailable" retryable @retry="history.refresh" />
        <p v-else-if="!history.data.value?.length">No transactions on this page.</p>
        <button v-for="entry in history.data.value" :key="entry.id" class="btn text-start border-top w-100 py-2 text-break" @click="review(entry.id)">
          {{ formatBusinessDate(entry.date) }} · {{ entry.title }} · {{ formatCurrency(entry.amount, entry.currency) }}
          <small class="d-block">{{ statuses[entry.status as Entry['status']] }} {{ entry.issue }}</small>
        </button>
        <div v-if="page || history.data.value?.length === 20" class="d-flex gap-2 mt-2">
          <button v-if="page" class="btn btn-outline-primary" @click="page--">Previous</button>
          <button v-if="history.data.value?.length === 20" class="btn btn-outline-primary" @click="page++">Next</button>
        </div>
      </template>
    </UiDialog>
  </div>
</template>

<style scoped>
.rules { display: grid; gap: 1rem; grid-template-columns: repeat(auto-fit, minmax(min(100%, 21rem), 1fr)); }
.payment { display: flex; flex-wrap: wrap; justify-content: space-between; gap: .5rem; align-items: center; }
.payment:hover { background: var(--app-surface-container); }
</style>
