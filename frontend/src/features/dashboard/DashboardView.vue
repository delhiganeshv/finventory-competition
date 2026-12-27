<script setup lang="ts">
import { computed, onUnmounted, ref, watch } from 'vue'
import { apiRequest } from '../../api/client'
import UiCurrencyAmount from '../../components/ui/UiCurrencyAmount.vue'
import UiLoadingState from '../../components/ui/UiLoadingState.vue'
import UiErrorState from '../../components/ui/UiErrorState.vue'
import UiEmptyState from '../../components/ui/UiEmptyState.vue'
import { formatBusinessDate, formatCurrency } from '../../utils/formatters'
import DashboardCharts from './DashboardCharts.vue'
import DashboardActivity from './DashboardActivity.vue'
import type { Dashboard } from './dashboard'

const period = ref('CURRENT_MONTH')
const currency = ref('')
const currencies = ref<string[]>([])
const from = ref('')
const to = ref('')
const data = ref<Dashboard>()
const loading = ref(false)
const failed = ref(false)
const invalid = computed(() => period.value === 'CUSTOM' && (!from.value || !to.value || from.value > to.value))
let request: AbortController | undefined

async function load() {
  request?.abort()
  failed.value = false
  loading.value = false
  data.value = undefined
  if (invalid.value) return
  request = new AbortController()
  const { signal } = request
  loading.value = true
  const query = new URLSearchParams({ period: period.value })
  if (currency.value) query.set('currency', currency.value)
  if (period.value === 'CUSTOM') {
    query.set('from', from.value)
    query.set('to', to.value)
  }
  try {
    const result = await apiRequest<Dashboard>(`/dashboard?${query}`, { cache: 'no-store', signal })
    if (signal.aborted) return
    data.value = result
    currencies.value = result.currencies
  } catch {
    if (!signal.aborted) failed.value = true
  } finally {
    if (!signal.aborted) loading.value = false
  }
}

watch([period, from, to, currency], load, { immediate: true })
onUnmounted(() => request?.abort())
function money(value: string) {
  return formatCurrency(value, data.value?.currency)
}
</script>

<template>
  <div class="dashboard">
    <div class="filters d-flex align-items-center flex-wrap gap-2 mb-3">
      <h1 class="me-auto mb-0">Dashboard</h1>
      <select v-if="currencies.length > 1" class="form-select" aria-label="Currency" :value="currency || currencies[0]"
        @change="currency = ($event.target as HTMLSelectElement).value">
        <option v-for="code in currencies" :key="code">{{ code }}</option>
      </select>
      <select v-model="period" class="form-select" aria-label="Reporting period">
        <option value="CURRENT_MONTH">Current month</option>
        <option value="PREVIOUS_MONTH">Previous month</option>
        <option value="CURRENT_YEAR">Current year</option>
        <option value="CUSTOM">Custom range</option>
      </select>
      <template v-if="period === 'CUSTOM'">
        <label>From <input v-model="from" class="form-control" type="date" required :max="to || '9999-12-31'" /></label>
        <label>To <input v-model="to" class="form-control" type="date" required :min="from" max="9999-12-31" /></label>
      </template>
    </div>
    <p v-if="invalid" role="status">Choose a start and end date in chronological order.</p>
    <UiLoadingState v-else-if="loading" message="Loading dashboard…" />
    <UiErrorState v-else-if="failed" title="Could not load dashboard" retryable @retry="load" />
    <template v-else-if="data">
      <p v-if="currencies.length > 1" class="small text-body-secondary">
        Showing {{ data.currency }} only. Accounts in other currencies are listed separately in the currency selector.
      </p>
      <div class="summary">
        <section class="card p-3 position-card">
          <h2 class="h6">Current net worth · {{ data.currency }}</h2>
          <strong class="financial-kpi my-auto">{{ money(data.netWorth) }}</strong>
          <div class="d-flex flex-wrap gap-2 small mt-2">
            <span>Assets <strong>{{ money(data.assets) }}</strong></span>
            <span>Liabilities <strong>{{ money(data.liabilities) }}</strong></span>
          </div>
        </section>
        <section class="card p-3 report">
          <h2 class="h6 mb-3">{{ formatBusinessDate(data.from) }} – {{ formatBusinessDate(data.to) }}</h2>
          <div class="metrics">
            <div>Income<strong class="text-success">{{ money(data.income) }}</strong></div>
            <div>Net expenses<strong :class="data.netExpenses.startsWith('-') ? 'text-success' : 'text-danger'">
              {{ money(data.netExpenses) }}</strong></div>
            <div>Net Income<strong>{{ money(data.netIncome) }}</strong></div>
          </div>
          <small class="mt-2 text-body-secondary">Gross expenses {{ money(data.grossExpenses) }} · Refunds {{ money(data.refunds) }}</small>
        </section>
      </div>
      <div class="widgets mt-3">
        <DashboardCharts :data="data" />
        <DashboardActivity :entries="data.recent" :currency="data.currency" />
        <DashboardActivity :entries="data.outstanding" :currency="data.currency" outstanding />
      </div>
      <section class="card p-3 mt-3">
        <div class="d-flex justify-content-between align-items-center mb-2">
          <h2 class="h6 mb-0">Accounts today</h2>
          <RouterLink :to="{ name: 'accounts' }">Accounts</RouterLink>
        </div>
        <UiEmptyState v-if="!data.accounts.length" :title="'No accounts in ' + data.currency">
          <RouterLink class="btn btn-primary" to="/accounts">Manage accounts</RouterLink>
        </UiEmptyState>
        <RouterLink v-for="item in data.accounts" :key="item.id" class="balance"
          :to="{ name: 'accounts', params: { id: item.id }, query: { archived: item.archived ? 'true' : undefined } }">
          <strong>{{ item.name }} <small v-if="item.archived">(archived)</small></strong>
          <span>Actual <UiCurrencyAmount :amount="item.balance" :currency="data.currency" /></span>
          <span class="text-body-secondary">Projected <UiCurrencyAmount :amount="item.projectedBalance" :currency="data.currency" /></span>
        </RouterLink>
      </section>
    </template>
  </div>
</template>

<style scoped>
.dashboard { overflow-wrap: anywhere; }
.filters :is(select, input) { width: auto; max-width: 100%; }
.filters label { min-width: 0; }
.summary, .widgets, .metrics, .balance { display: grid; gap: 1rem; }
.summary, .widgets { grid-template-columns: minmax(0, 1fr); }
.metrics { grid-template-columns: repeat(2, minmax(0, 1fr)); font-size: var(--app-font-body-md); }
.metrics strong { display: block; font-size: 1.1rem; }
.metrics > :last-child { grid-column: 1 / -1; }
.balance { padding: .75rem 0; gap: .25rem; color: inherit; border-top: 1px solid var(--app-outline-variant); text-decoration: none; }
.balance:hover strong { text-decoration: underline; }
@media (min-width: 768px) {
  .metrics, .balance { grid-template-columns: repeat(3, minmax(0, 1fr)); }
  .metrics > :last-child { grid-column: auto; }
  .metrics strong { font-size: 1.25rem; }
  .balance span { text-align: end; }
}
@media (min-width: 1100px) {
  .summary { grid-template-columns: minmax(0, 4fr) minmax(0, 7fr); }
  .widgets { grid-template-columns: minmax(0, 7fr) minmax(0, 5fr); }
}
</style>
