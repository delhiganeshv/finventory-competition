<script setup lang="ts">
import { useReminderFocus } from '../planning/useReminderFocus'
import { computed, ref, watch } from 'vue'
import { apiRequest } from '../../api/client'
import UiToast from '../../components/ui/UiToast.vue'
import UiEmptyState from '../../components/ui/UiEmptyState.vue'
import UiLoadingState from '../../components/ui/UiLoadingState.vue'
import UiErrorState from '../../components/ui/UiErrorState.vue'
import { formatBusinessDate, formatCurrency } from '../../utils/formatters'
import { usePreferencesStore } from '../../stores/preferences'
import { businessToday, usePlanData } from '../planning/planning'
import PlanDialog from '../planning/PlanDialog.vue'
import { directions, states, loadDebts, type Debt, type Posting } from './debts'

const reminder = useReminderFocus()
const { data, loading, failed, refresh } = usePlanData(loadDebts)
const today = ref(businessToday())
const base = usePreferencesStore().current!.reportingCurrency
const codes = [...new Set([base, ...Intl.supportedValuesOf('currency')])]
const filter = ref('')
const status = ref('')
watch(data, reminder.reveal)
watch(reminder.focus, () => { filter.value = ''; status.value = '' })
const message = ref('')
const visible = computed(() => data.value?.debts.items.filter(d => (!filter.value || d.type === filter.value)
  && (!status.value || d.status === status.value)))
const mode = ref<'New debt' | 'Edit details' | 'Record settlement' | 'Void posting'>()
const selected = ref<Debt>()
const reversal = ref<Posting>()
const type = ref<Debt['type']>('BORROWED')
const title = ref('')
const counterparty = ref('')
const dueDate = ref('')
const currency = ref(base)
const accountId = ref<number>()
const date = ref(today.value)
const rate = ref('')
const principal = ref('')
const interest = ref('0')
const categoryId = ref<number>()
const account = computed(() => data.value?.accounts.find(a => a.id === accountId.value))
const earliest = computed(() => {
  const start = selected.value?.date
  const opening = account.value?.openingDate
  return start && (!opening || start > opening) ? start : opening
})
const cross = computed(() => account.value && account.value.currency !== currency.value)
const quote = computed(() => data.value?.quotes.find(q => q.source === currency.value
  && q.target === account.value?.currency && q.date <= date.value))
const withInterest = computed(() => /[1-9]/.test(interest.value))
const choices = computed(() => type.value === 'BORROWED' ? data.value?.expense : data.value?.income)
const operations = new Map<string, string>()

function open(action: NonNullable<typeof mode.value>, debt?: Debt, entry?: Posting) {
  selected.value = debt
  reversal.value = entry
  mode.value = action
  title.value = debt?.title ?? ''
  counterparty.value = debt?.counterparty ?? ''
  dueDate.value = debt?.dueDate ?? ''
  type.value = debt?.type ?? 'BORROWED'
  currency.value = debt?.currency ?? base
  accountId.value = data.value?.accounts[0]?.id
  today.value = businessToday()
  date.value = today.value
  rate.value = ''
  principal.value = debt?.outstanding ?? ''
  interest.value = '0'
  categoryId.value = undefined
}

function save() {
  const row = selected.value
  if (reversal.value) return apiRequest(`/transactions/${reversal.value.id}/void`,
    { method: 'POST', json: { version: reversal.value.version } })
  const details = { title: title.value, counterparty: counterparty.value || null, dueDate: dueDate.value || null, version: row?.version }
  if (mode.value === 'Edit details') return apiRequest(`/debts/${row!.id}`, { method: 'PUT', json: details })
  const payment = { principal: principal.value, interest: interest.value, accountId: accountId.value,
    date: date.value, categoryId: withInterest.value ? categoryId.value : null,
    rate: cross.value && rate.value ? rate.value : undefined }
  const path: `/${string}` = row ? `/debts/${row.id}/settlements` : '/debts'
  const json = row ? payment : { details, type: type.value, currency: currency.value, payment }
  const payload = path + JSON.stringify(json)
  const key = operations.get(payload) ?? crypto.randomUUID()
  operations.set(payload, key)
  return apiRequest(path, { method: 'POST', json, headers: { 'Idempotency-Key': key } })
}

function reload(saved = false) {
  if (saved) {
    message.value = mode.value + ' · Saved.'
    filter.value = status.value = ''
  }
  mode.value = undefined
  operations.clear()
  refresh()
}
refresh()
</script>

<template>
  <div class="debts">
    <div class="d-flex align-items-center gap-2 flex-wrap mb-3">
      <h1 class="me-auto mb-0">Debts</h1>
      <button v-if="data" class="btn btn-primary" @click="open('New debt')">New debt</button>
    </div>
    <UiToast v-if="message" class="mb-3" :message="message" @dismiss="message = ''" />
    <UiLoadingState v-if="loading" message="Loading debts…" />
    <UiErrorState v-else-if="failed" title="Could not load debts" retryable @retry="refresh" />
    <template v-else-if="data">
      <UiEmptyState v-if="!data.debts.items.length" title="No debts yet" description="Record money you borrowed or lent to track repayments." />
      <template v-else>
        <div class="tiles mb-3">
          <section v-for="row in data.debts.totals" :key="row.currency" class="card p-3">
            <h2 class="h6">Outstanding · {{ row.currency }}</h2>
            <div class="line"><span>Borrowed</span><strong>{{ formatCurrency(row.borrowed, row.currency) }}</strong></div>
            <div class="line"><span>Lent</span><strong>{{ formatCurrency(row.lent, row.currency) }}</strong></div>
          </section>
        </div>
        <div class="d-flex gap-2 flex-wrap mb-3">
          <select v-model="filter" aria-label="Debt type" class="form-select w-auto">
            <option value="">All debts</option><option v-for="(label, key) in directions" :key="key" :value="key">{{ label }}</option>
          </select>
          <select v-model="status" aria-label="Debt status" class="form-select w-auto">
            <option value="">All statuses</option><option v-for="(label, key) in states" :key="key" :value="key">{{ label }}</option>
          </select>
        </div>
        <p v-if="!visible?.length" role="status">No debts match these filters.</p>
        <article v-for="debt in visible" :key="debt.id" :id="'plan-' + debt.id" tabindex="-1" class="card p-3 mb-3">
          <div class="line">
            <div>
              <small>{{ directions[debt.type] }} · <strong :class="{ 'text-danger': debt.status === 'OVERDUE' }">{{ states[debt.status] }}</strong></small>
              <h2 class="h5 mb-1">{{ debt.title }}</h2>
              <span v-if="debt.counterparty">{{ debt.counterparty }} · </span>{{ formatBusinessDate(debt.date) }}
              <span v-if="debt.dueDate"> · Due {{ formatBusinessDate(debt.dueDate) }}</span>
            </div>
            <div><small class="d-block">Outstanding</small><strong class="financial-kpi">{{ formatCurrency(debt.outstanding, debt.currency) }}</strong></div>
          </div>
          <progress :value="debt.progress" max="100" :aria-label="'Principal settled for ' + debt.title" class="my-2" />
          <div class="line small">
            <span>{{ debt.progress }}% of {{ formatCurrency(debt.principal, debt.currency) }} settled</span>
            <span>Interest {{ debt.type === 'BORROWED' ? 'paid' : 'received' }} · {{ formatCurrency(debt.interest, debt.currency) }}</span>
          </div>
          <div class="line mt-3">
            <button class="btn btn-outline-primary" @click="open('Edit details', debt)">Edit details</button>
            <button v-if="debt.status !== 'SETTLED'" class="btn btn-primary" @click="open('Record settlement', debt)">
              {{ debt.type === 'BORROWED' ? 'Record payment' : 'Record collection' }}
            </button>
          </div>
          <details class="mt-3">
            <summary>History ({{ debt.history.length }})</summary>
            <div v-for="entry in debt.history" :key="entry.id" class="line border-top mt-2 pt-2">
              <div>
                <strong>{{ entry.opening ? directions[debt.type] : 'Settlement' }} · {{ formatBusinessDate(entry.date) }}</strong>
                <span v-if="entry.status === 'VOIDED'"> · Voided</span>
                <div>Principal {{ formatCurrency(entry.principal, debt.currency) }} · Interest {{ formatCurrency(entry.interest, debt.currency) }}</div>
                <small>{{ entry.account }} · {{ formatCurrency(entry.cash, entry.currency) }}
                  <template v-if="entry.currency !== debt.currency"> · 1 {{ debt.currency }} = {{ entry.rate }} {{ entry.currency }}</template>
                </small>
              </div>
              <button v-if="entry.status === 'POSTED' && (!entry.opening || !debt.history.some(e => !e.opening && e.status === 'POSTED'))"
                class="btn btn-outline-danger" @click="open('Void posting', debt, entry)">Void</button>
            </div>
          </details>
        </article>
      </template>
      <PlanDialog v-if="mode" :title="mode + (selected ? ' · ' + selected.title : '')" :currency="currency" :action="mode"
        :submit="save" :destructive="!!reversal" @close="mode = undefined" @saved="reload(true)" @refresh="reload()"
        conflict="Check the account balance, outstanding principal and exchange rate. Refresh for the latest history.">
        <p v-if="reversal">Reverse {{ formatCurrency(reversal.cash, reversal.currency) }} on {{ reversal.account }}
          dated {{ formatBusinessDate(reversal.date) }}? The voided posting stays in transaction history.</p>
        <template v-else>
          <template v-if="mode === 'New debt' || mode === 'Edit details'">
            <label v-if="!selected">Direction<select v-model="type" class="form-select">
              <option value="BORROWED">Borrowed · I owe</option><option value="LENT">Lent · Owed to me</option>
            </select></label>
            <label>Title<input v-model.trim="title" class="form-control" required maxlength="80" /></label>
            <label>Display name (optional)<input v-model.trim="counterparty" class="form-control" maxlength="60" autocomplete="off" /></label>
            <small>Use a short label. Keep account numbers, IDs and credentials private.</small>
            <label>Due date (optional)<input v-model="dueDate" type="date" :min="selected?.date ?? date" class="form-control" /></label>
          </template>
          <template v-if="mode !== 'Edit details'">
            <label v-if="!selected">Debt currency<select v-model="currency" class="form-select" @change="rate = ''">
              <option v-for="code in codes" :key="code">{{ code }}</option>
            </select></label>
            <label>Cash account<select v-model="accountId" required class="form-select" @change="rate = ''">
              <option v-for="a in data.accounts" :value="a.id" :key="a.id">{{ a.name }} · {{ formatCurrency(a.balance, a.currency) }}</option>
            </select></label>
            <small v-if="!data.accounts.length">Add an active cash account under Accounts first.</small>
            <label>Date<input v-model="date" type="date" required :min="earliest" :max="today" class="form-control" /></label>
            <label>Principal ({{ currency }})<input v-model.trim="principal" required inputmode="decimal" class="form-control" maxlength="20" pattern="[0-9]{1,15}([.][0-9]{1,4})?" /></label>
            <template v-if="selected">
              <small>Outstanding {{ formatCurrency(selected.outstanding, currency) }} · Use zero principal for interest only.</small>
              <label>Interest ({{ currency }})<input v-model.trim="interest" required inputmode="decimal" class="form-control" maxlength="20" pattern="[0-9]{1,15}([.][0-9]{1,4})?" /></label>
              <label v-if="withInterest">Interest {{ type === 'BORROWED' ? 'expense' : 'income' }} category
                <small v-if="!choices?.length" class="d-block">Create an active interest category in Categories first.</small>
                <select v-model="categoryId" required class="form-select">
                  <option disabled :value="undefined">Select category</option>
                  <option v-for="c in choices" :key="c.id" :value="c.id">{{ c.parentName ? c.parentName + ' / ' : '' }}{{ c.name }}</option>
                </select>
              </label>
            </template>
            <label v-if="cross">Rate · {{ account?.currency }} per {{ currency }}
              <input v-model.trim="rate" :placeholder="quote?.rate ?? 'Missing rate'" :required="!quote" inputmode="decimal" class="form-control" maxlength="31" pattern="[0-9]{1,15}([.][0-9]{1,15})?" />
              <small>{{ quote ? 'Leave blank for the rate from ' + formatBusinessDate(quote.date) : 'Enter the actual rate.' }}</small>
            </label>
          </template>
        </template>
      </PlanDialog>
    </template>
  </div>
</template>

<style scoped>
[id^="plan-"]:focus { outline: 3px solid var(--app-primary); outline-offset: -3px; }
.debts { overflow-wrap: anywhere; }
.tiles { display: grid; gap: 1rem; grid-template-columns: repeat(auto-fit, minmax(min(100%, 16rem), 1fr)); }
.line { display: flex; align-items: center; justify-content: space-between; gap: .5rem; flex-wrap: wrap; }
.line > * { min-width: 0; }
progress { width: 100%; accent-color: var(--bs-primary); }
</style>
