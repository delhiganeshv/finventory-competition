<script setup lang="ts" generic="T extends Dashboard | FinancialReport">
import { computed, onUnmounted, ref, shallowRef, watch } from 'vue'
import { apiRequest } from '../../api/client'
import UiLoadingState from '../../components/ui/UiLoadingState.vue'
import UiErrorState from '../../components/ui/UiErrorState.vue'
import { formatCurrency } from '../../utils/formatters'
import type { Dashboard } from './dashboard'
import type { FinancialReport } from '../reports/reports'

const props = defineProps<{ resource: 'dashboard' | 'reports'; title: string }>()
const period = ref('CURRENT_MONTH')
const currency = ref('')
const currencies = ref<string[]>([])
const from = ref('')
const to = ref('')
const data = shallowRef<T>()
const loading = ref(false)
const failed = ref(false)
const invalid = computed(() => period.value === 'CUSTOM' && (
  !from.value || !to.value || from.value > to.value || from.value.length !== 10 || to.value.length !== 10
))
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
    const result = await apiRequest<T>(`/${props.resource}?${query}`, { cache: 'no-store', signal })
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

const positions = {
  netWorth: 'Net worth', assets: 'Assets', liabilities: 'Liabilities', cash: 'Account position',
  portfolio: 'Investments', borrowed: 'Borrowed', lent: 'Lent',
}
const flows = { income: 'Income', expenses: 'Net expenses', interestPaid: 'Interest paid', interestReceived: 'Interest received' }

function money(amount: string | null) {
  if (amount == null) return 'Unavailable'
  return formatCurrency(amount, data.value?.currency)
}
</script>

<template>
  <div class="financial-view">
    <div class="filters d-flex align-items-center flex-wrap gap-2 mb-3">
      <h1 class="me-auto mb-0">{{ title }}</h1>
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
    <UiLoadingState v-else-if="loading" :message="'Loading ' + resource + '...'" />
    <UiErrorState v-else-if="failed" :title="'Could not load ' + resource" retryable @retry="load" />
    <template v-else-if="data">
      <section v-if="data.converted" class="card p-3 mb-3">
        <div class="d-flex flex-wrap gap-2 align-items-center">
          <h2 class="h6 mb-0 me-auto">Consolidated today · {{ data.converted.currency }}</h2>
          <RouterLink to="/debts">Debts</RouterLink>
          <RouterLink to="/investments?rates=1">Exchange rates</RouterLink>
        </div>
        <div class="d-flex flex-wrap gap-3 mt-2 align-items-baseline">
          <span v-for="(label, key) in positions" :class="{ 'h5 mb-0': key === 'netWorth' }" :key="key">
            {{ label }} <strong>{{ data.converted[key] == null ? 'Unavailable' : formatCurrency(data.converted[key], data.converted.currency) }}</strong>
          </span>
        </div>
        <div class="d-flex flex-wrap gap-3 mt-2 small">
          <RouterLink to="/investments">Investment returns</RouterLink>
          <span v-for="(label, key) in { realized: 'Realized to date', unrealized: 'Unrealized today' }" :key="key">
            {{ label }} <strong>{{ data.converted[key] == null ? 'Unavailable' : formatCurrency(data.converted[key], data.converted.currency) }}</strong>
          </span>
        </div>
        <div class="d-flex flex-wrap gap-3 mt-2 pt-2 border-top small">
          <span>Selected period · interest included in income and expenses</span>
          <span v-for="(label, key) in flows" :key="key">
            {{ label }} <strong>{{ data.converted[key] == null ? 'Unavailable' : formatCurrency(data.converted[key], data.converted.currency) }}</strong>
          </span>
        </div>
        <small v-if="data.converted.missing.length" role="status">Incomplete valuation · {{ data.converted.missing.join(', ') }}</small>
      </section>
      <p v-if="currencies.length > 1" class="small text-body-secondary">
        Breakdown in {{ data.currency }} only
      </p>
      <slot :data="data" :money="money" />
    </template>
  </div>
</template>

<style scoped>
.financial-view { overflow-wrap: anywhere; }
.filters :is(select, input) { width: auto; max-width: 100%; }
.filters label { min-width: 0; }
</style>
