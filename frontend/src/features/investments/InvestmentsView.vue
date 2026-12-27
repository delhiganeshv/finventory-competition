<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute } from 'vue-router'
import { formatBusinessDate, formatCurrency } from '../../utils/formatters'
import { apiRequest } from '../../api/client'
import UiToast from '../../components/ui/UiToast.vue'
import UiEmptyState from '../../components/ui/UiEmptyState.vue'
import UiLoadingState from '../../components/ui/UiLoadingState.vue'
import UiErrorState from '../../components/ui/UiErrorState.vue'
import PlanDialog from '../planning/PlanDialog.vue'
import { businessToday, usePlanData } from '../planning/planning'
import { assetTypes, loadMarket, type Position, type Quote, type Trade } from './portfolio'

const { data, loading, failed, refresh } = usePlanData(loadMarket)
const overview = computed(() => data.value?.portfolio)
const rates = ref(useRoute().query.rates === '1')
const message = ref('')
const today = businessToday()
const metrics = { value: 'Market value', cost: 'Invested cost', unrealized: 'Unrealized P/L', realized: 'Realized P/L' }
const mode = ref<'Add asset' | 'Edit asset' | 'Exchange rate' | 'Buy' | 'Sell' | 'Update price' | 'Void trade'>()
const selected = ref<Position>()
const reversal = ref<Trade>()
const accountId = ref<number>()
const funding = computed(() => data.value?.funding.find(a => a.id === accountId.value))
const name = ref('')
const symbol = ref('')
const type = ref<keyof typeof assetTypes>('STOCK')
const currency = ref('')
const target = ref('')
const codes = computed(() => [...new Set([overview.value!.currency, ...Intl.supportedValuesOf('currency')])])
const date = ref(today)
const rate = ref('')
const quantity = ref('')
const price = ref('')
const fees = ref('0')
const operations = new Map<string, string>()
const cross = computed(() => funding.value && selected.value?.currency !== funding.value.currency)
const quote = computed(() => data.value?.quotes.find(row => row.source === selected.value?.currency
  && row.target === funding.value?.currency && row.date <= date.value))
const conflict = computed(() => {
  if (mode.value === 'Buy' || mode.value === 'Sell') {
    return 'Check available funds, units and the dated exchange rate. Sales require units on the selected date.'
  }
  if (mode.value === 'Void trade') return 'Check for later sales that depend on this purchase, then refresh.'
  return 'Check the asset name and refresh to review recent changes.'
})

function display(value: string | null, code: string) {
  return value == null ? 'Unavailable' : formatCurrency(value, code)
}

function open(action: NonNullable<typeof mode.value>, asset?: Position, row?: Quote, trade?: Trade) {
  mode.value = action
  selected.value = asset
  reversal.value = trade
  accountId.value = undefined
  date.value = row?.date ?? today
  currency.value = row?.source ?? asset?.currency ?? overview.value!.currency
  target.value = row?.target ?? overview.value!.currency
  if (action === 'Exchange rate' && !row) currency.value = target.value === 'USD' ? 'INR' : 'USD'
  name.value = asset?.name ?? ''
  symbol.value = asset?.symbol ?? ''
  quantity.value = ''
  price.value = action === 'Update price' ? asset?.price ?? '' : ''
  rate.value = row?.rate ?? ''
  fees.value = '0'
  type.value = asset?.type ?? 'STOCK'
}

function save() {
  if (mode.value === 'Add asset' || mode.value === 'Edit asset') {
    const asset = selected.value
    const json = { name: name.value.trim(), symbol: symbol.value.trim() || null, type: type.value,
      currency: currency.value, version: asset?.version }
    return asset ? apiRequest(`/investments/${asset.id}`, { method: 'PUT', json })
      : apiRequest('/investments', { method: 'POST', json })
  }
  if (mode.value === 'Exchange rate') return apiRequest('/exchange-rates', { method: 'PUT',
    json: { source: currency.value, target: target.value, rate: rate.value, date: date.value } })
  if (mode.value === 'Void trade') {
    const trade = reversal.value!
    return apiRequest(`/transactions/${trade.id}/void`, { method: 'POST', json: { version: trade.version } })
  }
  const path = `/investments/${selected.value!.id}` as const
  if (mode.value === 'Update price') return apiRequest(`${path}/prices`, { method: 'PUT',
    json: { price: price.value, date: date.value } })
  const json = { side: mode.value === 'Buy' ? 'BUY' : 'SELL', date: date.value, accountId: accountId.value,
    quantity: quantity.value, unitPrice: price.value, fees: fees.value, rate: cross.value && rate.value ? rate.value : undefined }
  const payload = path + JSON.stringify(json)
  const key = operations.get(payload) ?? crypto.randomUUID()
  operations.set(payload, key)
  return apiRequest(`${path}/trades`, { method: 'POST', json, headers: { 'Idempotency-Key': key } })
}

function reload(saved = false) {
  message.value = saved ? mode.value + ' · Saved.' : ''
  mode.value = undefined
  operations.clear()
  refresh()
}
refresh()
</script>

<template>
  <div class="market">
    <div class="d-flex align-items-center gap-2 flex-wrap mb-3">
      <h1 class="me-auto mb-0">Investments</h1>
      <button class="btn btn-outline-primary" :aria-pressed="rates" @click="rates = !rates">
        {{ rates ? 'Portfolio' : 'Exchange rates' }}
      </button>
      <button v-if="overview" class="btn btn-primary" @click="rates ? open('Exchange rate') : open('Add asset')">
        {{ rates ? 'Add rate' : 'Add asset' }}
      </button>
    </div>
    <UiToast v-if="message" class="mb-3" :message="message" @dismiss="message = ''" />
    <UiLoadingState v-if="loading" message="Loading investments…" />
    <UiErrorState v-else-if="failed" title="Could not load investments" retryable @retry="refresh" />
    <template v-else-if="data && overview">
      <section v-if="rates" class="card p-3">
        <h2 class="h5">Manual exchange rates</h2>
        <p>Enter destination units for one source unit. Conversions use the latest direct rate on or before the date.</p>
        <UiEmptyState v-if="!data.quotes.length" title="No rates saved" description="Add a currency pair and effective date." />
        <div v-for="row in data.quotes" :key="row.source + row.target + row.date" class="line">
          <div><strong>1 {{ row.source }} = {{ row.rate }} {{ row.target }}</strong>
            <small class="d-block">{{ formatBusinessDate(row.date) }}</small></div>
          <button class="btn btn-outline-primary" @click="open('Exchange rate', undefined, row)">Update</button>
        </div>
      </section>
      <template v-else>
        <p class="text-body-secondary">Manual valuations · {{ overview.currency }} at current rates for open units · Realized gains use sale dates</p>
        <div class="tiles">
          <section v-for="(label, key) in metrics" :key="key" class="card p-3">
            <h2 class="h6">{{ label }}</h2>
            <strong class="financial-kpi">{{ display(overview[key], overview.currency) }}</strong>
          </section>
        </div>
        <p v-if="overview.value == null" role="status" class="alert alert-info mt-3">
          Portfolio value and allocation require a manual price and a reporting rate for each open position.
        </p>
        <section v-if="Object.keys(overview.allocation).length" class="card p-3 mt-3">
          <h2 class="h6">Asset allocation</h2>
          <div v-for="(share, key) in overview.allocation" :key="key" class="allocation">
            <span>{{ assetTypes[key] }}</span><progress :value="share" max="100" :aria-label="assetTypes[key]" />
            <strong>{{ share }}%</strong>
          </div>
        </section>
        <UiEmptyState v-if="!overview.holdings.length" title="No investments yet" description="Add an asset, then record a purchase and a manual price." />
        <h2 v-else class="h5 mt-4">Holdings</h2>
        <section v-for="asset in overview.holdings" :key="asset.id" class="card p-3 mt-3">
          <div class="d-flex gap-2 flex-wrap align-items-center">
            <div class="me-auto">
              <h3 class="h5 mb-1">{{ asset.name }} <small>{{ asset.symbol }}</small></h3>
              <span class="text-body-secondary">{{ assetTypes[asset.type] }} · {{ asset.currency }}</span>
            </div>
            <button class="btn btn-outline-primary" @click="open('Edit asset', asset)">Edit asset</button>
            <button class="btn btn-outline-primary" @click="open('Update price', asset)">Update price</button>
            <button class="btn btn-primary" @click="open('Buy', asset)">Buy</button>
            <button class="btn btn-outline-primary" :disabled="asset.quantity === '0'" @click="open('Sell', asset)">Sell</button>
          </div>
          <div class="tiles my-3">
            <div>Units <strong>{{ asset.quantity }}</strong></div>
            <div>Average cost <strong>{{ asset.average }} {{ asset.currency }}</strong></div>
            <div>Manual price <strong>{{ asset.price ? asset.price + ' ' + asset.currency : 'Missing price' }}</strong>
              <small v-if="asset.priceDate">As of {{ formatBusinessDate(asset.priceDate) }}</small></div>
            <div v-for="(label, key) in metrics" :key="key">{{ label }} <strong>{{ display(asset[key], asset.currency) }}</strong></div>
            <div v-if="asset.currency !== overview.currency">Reporting value
              <strong>{{ asset.quantity === '0' || asset.rate ? display(asset.converted, overview.currency) : 'Missing rate · ' + asset.currency + ' → ' + overview.currency }}</strong>
            </div>
          </div>
          <details>
            <summary class="fw-semibold py-2">Trade history ({{ asset.history.length }})</summary>
            <p v-if="!asset.history.length">No trades yet.</p>
            <article v-for="trade in asset.history" :key="trade.id" class="line">
              <div>
                <strong>{{ trade.side === 'BUY' ? 'Buy' : 'Sell' }} · {{ trade.quantity }} × {{ trade.unitPrice }} {{ asset.currency }}</strong>
                <div>{{ formatBusinessDate(trade.date) }} · {{ trade.account }} · {{ trade.status }}</div>
                <small>Fees {{ display(trade.fees, asset.currency) }} · Settlement {{ display(trade.settlement, asset.currency) }}
                  <template v-if="asset.currency !== trade.currency"> · Rate {{ trade.rate }}</template>
                </small>
              </div>
              <strong>{{ display(trade.amount, trade.currency) }}</strong>
              <button v-if="trade.status === 'POSTED'" class="btn btn-outline-danger"
                @click="open('Void trade', asset, undefined, trade)">Void trade</button>
            </article>
          </details>
        </section>
      </template>

      <PlanDialog v-if="mode" :title="mode + (selected ? ' · ' + selected.name : '')" :currency="currency"
        :action="mode" :submit="save" :conflict="conflict" :destructive="mode === 'Void trade'"
        @close="mode = undefined" @saved="reload(true)" @refresh="reload()">
        <template v-if="mode === 'Add asset' || mode === 'Edit asset'">
          <p v-if="selected">Trades retain their original details in {{ currency }}.</p>
          <label>Name<input v-model.trim="name" class="form-control" required maxlength="80" /></label>
          <label>Symbol (optional)<input v-model.trim="symbol" class="form-control" maxlength="20" /></label>
          <label>Asset type<select v-model="type" class="form-select">
            <option v-for="(label, key) in assetTypes" :key="key" :value="key">{{ label }}</option>
          </select></label>
        </template>
        <label v-if="mode === 'Add asset' || mode === 'Exchange rate'">{{ rates ? 'From' : 'Asset currency' }}
          <select v-model="currency" class="form-select" required @change="rate = ''">
            <option v-for="code in codes" :key="code">{{ code }}</option>
          </select>
        </label>
        <template v-if="mode === 'Exchange rate'">
          <label>To<select v-model="target" required class="form-select">
            <option v-for="code in codes" :key="code" :disabled="code === currency">{{ code }}</option>
          </select></label>
          <label>{{ target }} per {{ currency }}<input v-model.trim="rate" inputmode="decimal" class="form-control" required maxlength="31" /></label>
          <small>Saving the same pair and date replaces that observation. Posted amounts retain their applied rates.</small>
        </template>
        <template v-if="mode === 'Buy' || mode === 'Sell'">
          <p v-if="!data.funding.length">Add a cash account in Accounts to trade.</p>
          <label>Cash account<select v-model="accountId" @change="rate = ''" required class="form-select">
            <option disabled :value="undefined">Select account</option>
            <option v-for="item in data.funding" :key="item.id" :value="item.id">{{ item.name }} · {{ display(item.balance, item.currency) }}</option>
          </select></label>
          <label>Quantity · {{ selected?.quantity }} held<input v-model.trim="quantity" required inputmode="decimal" class="form-control" maxlength="28" /></label>
          <label>Fees ({{ currency }})<input v-model.trim="fees" required inputmode="decimal" class="form-control" maxlength="20" /></label>
          <label v-if="cross">Rate · {{ funding?.currency }} per {{ currency }}
            <input v-model.trim="rate" :placeholder="quote?.rate ?? 'Missing rate'" :required="!quote" inputmode="decimal" class="form-control" maxlength="31" />
            <small>{{ quote ? 'Leave blank to apply the rate from ' + formatBusinessDate(quote.date) : 'Enter the actual execution rate.' }}</small>
          </label>
          <small>Each sale must be covered by units held on its trade date.</small>
        </template>
        <label v-if="mode === 'Buy' || mode === 'Sell' || mode === 'Update price'">Unit price ({{ currency }})
          <input v-model.trim="price" required inputmode="decimal" class="form-control" maxlength="28" />
        </label>
        <label v-if="mode !== 'Add asset' && mode !== 'Edit asset' && mode !== 'Void trade'">{{ rates ? 'Effective date' : 'Date' }}
          <input v-model="date" type="date" required class="form-control" :max="today" />
        </label>
        <p v-if="reversal">Reverse {{ reversal.quantity }} units and the original {{ display(reversal.amount, reversal.currency) }}
          movement on {{ reversal.account }}? The voided trade stays in history.</p>
      </PlanDialog>
    </template>
  </div>
</template>

<style scoped>
.market { overflow-wrap: anywhere; }
.tiles { display: grid; gap: 1rem; grid-template-columns: repeat(auto-fit, minmax(min(100%, 12rem), 1fr)); }
.tiles strong { display: block; }
.line { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: .65rem; padding: .8rem 0; border-top: 1px solid var(--bs-border-color); }
.allocation { display: grid; grid-template-columns: 1fr 2fr 5rem; align-items: center; gap: .75rem; }
.allocation strong { text-align: right; }
progress { width: 100%; accent-color: var(--bs-primary); }
</style>
