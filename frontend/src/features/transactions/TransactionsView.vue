<script setup lang="ts">
import { computed, onUnmounted, ref, watch } from 'vue'
import { ArrowDownLeft, ArrowUpRight, ArrowRightLeft, CreditCard, Landmark, Plus, ChevronRight } from '@lucide/vue'
import UiIcon from '../../components/ui/UiIcon.vue'
import UiToast from '../../components/ui/UiToast.vue'
import UiCurrencyAmount from '../../components/ui/UiCurrencyAmount.vue'
import UiEmptyState from '../../components/ui/UiEmptyState.vue'
import UiErrorState from '../../components/ui/UiErrorState.vue'
import UiLoadingState from '../../components/ui/UiLoadingState.vue'
import UiDialog from '../../components/ui/UiDialog.vue'
import { usePreferencesStore } from '../../stores/preferences'
import { formatBusinessDate, formatCurrency, formatTimestamp } from '../../utils/formatters'
import { accounts } from '../accounts/accounts'
import TransactionDialog from './TransactionDialog.vue'
import { labels, transactions, type Entry, type History } from './transactions'

const timezone = usePreferencesStore().current!.timezone
const icons = { EXPENSE: ArrowUpRight, INCOME: ArrowDownLeft, OPENING_BALANCE: Landmark,
  TRANSFER: ArrowRightLeft, CREDIT_CARD_REPAYMENT: CreditCard }
const history = ref<History>()
const page = ref(0)
const loading = ref(true)
const failed = ref(false)
const adding = ref(false)
const message = ref('')
const detailOpen = ref(false)
const detail = ref<Entry>()
const detailFailed = ref(false)
const selected = ref<number>()
const pageCount = computed(() => history.value ? Math.ceil(history.value.totalElements / history.value.size) : 0)
let listRequest: AbortController | undefined
let detailRequest: AbortController | undefined
let balanceRequest: AbortController | undefined
onUnmounted(() => {
  balanceRequest?.abort()
  listRequest?.abort()
  detailRequest?.abort()
})

async function load() {
  listRequest?.abort()
  listRequest = new AbortController()
  const { signal } = listRequest
  loading.value = true
  failed.value = false
  try {
    const result = await transactions.list(page.value, signal)
    if (signal.aborted) return
    if (page.value && !result.items.length) page.value = 0
    else history.value = result
  } catch {
    if (!signal.aborted) failed.value = true
  } finally {
    if (!signal.aborted) loading.value = false
  }
}
watch(page, load, { immediate: true })

async function show(id: number) {
  detailRequest?.abort()
  detailRequest = new AbortController()
  const { signal } = detailRequest
  selected.value = id
  detail.value = undefined
  detailOpen.value = true
  detailFailed.value = false
  try {
    const result = await transactions.get(id, signal)
    if (!signal.aborted) detail.value = result
  } catch {
    if (!signal.aborted) detailFailed.value = true
  }
}
watch(detailOpen, visible => { if (!visible) detailRequest?.abort() })

async function saved(entry: Entry) {
  balanceRequest?.abort()
  balanceRequest = new AbortController()
  const { signal } = balanceRequest
  adding.value = false
  message.value = labels[entry.type] + ' saved.'
  if (page.value) page.value = 0
  else load()
  try {
    const ids = [entry.accountId]
    if (entry.destinationAccountId) ids.push(entry.destinationAccountId)
    const updated = await Promise.all(ids.map(id => accounts.get(String(id), signal)))
    if (!signal.aborted && message.value) {
      for (const account of updated) {
        const balance = formatCurrency(account.balance, account.currency).replace(/^-/, '−')
        message.value += ' ' + account.name + ' balance ' + balance + '.'
      }
    }
  } catch {
    if (!signal.aborted && message.value) message.value += ' Reopen Accounts to check the balance.'
  }
}
</script>

<template>
  <section>
    <div class="d-flex justify-content-between align-items-center mb-3 gap-2 flex-wrap">
      <h1 class="mb-0">Transactions</h1>
      <button class="btn btn-primary d-flex align-items-center gap-1 add" aria-label="Add transaction"
        @click="balanceRequest?.abort(); adding = true; message = ''">
        <UiIcon :icon="Plus" /><span class="d-none d-sm-inline">Add transaction</span>
      </button>
    </div>
    <UiToast v-if="message" class="mb-3 mw-100" :message="message" @dismiss="message = ''" />
    <UiLoadingState v-if="loading" message="Loading transactions…" />
    <UiErrorState v-else-if="failed" title="Could not load transactions" retryable @retry="load" />
    <UiEmptyState v-else-if="!history?.items.length" title="No transactions yet"
      description="Add a transaction to start your history." />
    <div v-else class="card overflow-hidden">
      <div aria-hidden="true" class="columns heading small fw-semibold text-body-secondary">
        <span>Transaction</span><span>Category</span><span>Account</span><span>Date</span><span class="text-end">Amount</span>
      </div>
      <ul class="list-unstyled mb-0">
        <li v-for="entry in history.items" :key="entry.id">
          <button class="columns w-100 text-start" :class="entry.type" @click="show(entry.id)">
            <span class="identity d-flex align-items-center gap-2">
              <span class="symbol"><UiIcon :icon="icons[entry.type]" /></span>
              <span class="text-break">
                <strong>{{ entry.title ?? labels[entry.type] }}</strong>
                <small v-if="entry.title" class="d-block text-body-secondary">{{ labels[entry.type] }}</small>
              </span>
            </span>
            <span class="category text-break">{{ entry.categoryName ?? '—' }}</span>
            <span class="account text-break">
              {{ entry.accountName }}<template v-if="entry.destinationAccountId"> → {{ entry.destinationAccountName }}</template>
            </span>
            <time class="date" :datetime="entry.date">{{ formatBusinessDate(entry.date) }}</time>
            <UiCurrencyAmount class="value text-end fw-semibold" :currency="entry.currency"
              :amount="entry.destinationAccountId ? entry.amount : entry.signedAmount" :signed="!entry.destinationAccountId" />
            <UiIcon :icon="ChevronRight" :size="16" class="arrow" />
          </button>
        </li>
      </ul>
      <nav v-if="pageCount > 1" class="p-3 border-top d-flex align-items-center justify-content-between gap-1" aria-label="Transaction pages">
        <button class="btn btn-outline-primary" :disabled="!page" @click="page--">Previous</button>
        <span class="small" aria-live="polite">{{ page + 1 }} / {{ pageCount }}</span>
        <button class="btn btn-outline-primary" :disabled="page + 1 >= pageCount" @click="page++">Next</button>
      </nav>
    </div>
    <TransactionDialog v-if="adding" @close="adding = false" @saved="saved" />
    <UiDialog v-model="detailOpen" title="Transaction details">
      <UiErrorState v-if="detailFailed" title="Could not load this transaction" retryable @retry="show(selected!)" />
      <UiLoadingState v-else-if="!detail" message="Loading transaction…" />
      <div v-else :class="detail.type" class="text-break">
        <p class="mb-1">{{ labels[detail.type] }} · Posted</p>
        <h3 v-if="detail.title" class="h5">{{ detail.title }}</h3>
        <UiCurrencyAmount class="value h2 d-block mb-4" :currency="detail.currency"
          :amount="detail.destinationAccountId ? detail.amount : detail.signedAmount" :signed="!detail.destinationAccountId" />
        <dl class="mb-0">
          <dt>Transaction date</dt><dd>{{ formatBusinessDate(detail.date) }}</dd>
          <template v-if="detail.destinationSignedAmount">
            <dt>From</dt><dd>{{ detail.accountName }} · <UiCurrencyAmount :amount="detail.signedAmount" :currency="detail.currency" signed /></dd>
            <dt>To</dt><dd>{{ detail.destinationAccountName }} · <UiCurrencyAmount :amount="detail.destinationSignedAmount" :currency="detail.currency" signed /></dd>
          </template>
          <template v-else><dt>Account</dt><dd>{{ detail.accountName }}</dd></template>
          <template v-if="detail.categoryName"><dt>Category</dt><dd>{{ detail.categoryName }}</dd></template>
          <template v-if="!detail.destinationAccountId">
            <dt>Original amount</dt><dd><UiCurrencyAmount :amount="detail.amount" :currency="detail.currency" /></dd>
          </template>
          <template v-if="detail.notes"><dt>Notes</dt><dd class="notes">{{ detail.notes }}</dd></template>
          <dt>Recorded</dt><dd>{{ formatTimestamp(detail.createdAt, timezone) }}</dd>
        </dl>
      </div>
    </UiDialog>
  </section>
</template>

<style scoped>
.columns {
  display: grid;
  grid-template-columns: minmax(0, 2fr) minmax(0, 1fr) minmax(0, 1fr) 7rem minmax(8rem, 1.4fr) 1rem;
  align-items: center;
  padding: 1rem;
  gap: 1rem;
  color: inherit;
  background: transparent;
  border: 0;
  border-top: 1px solid var(--app-outline-variant);
}
.heading { background: var(--app-surface-container); border: 0; padding-block: .75rem; }
button.columns:hover { background: var(--app-surface-container); }
button.columns:focus-visible { outline: 3px solid var(--app-accent); outline-offset: -3px; }
.symbol {
  display: grid; place-items: center; width: 40px; height: 40px; flex: none;
  border-radius: var(--bs-border-radius); background: var(--tone, var(--app-surface-container));
}
.EXPENSE { --sign: var(--app-error); --tone: var(--app-error-container); }
.INCOME { --sign: var(--app-success); --tone: var(--app-success-container); }
.value, .symbol { color: var(--sign, var(--bs-body-color)); }
.value { overflow-wrap: anywhere; }
.notes { white-space: pre-wrap; }
@media (max-width: 1199px) {
  .heading, .arrow { display: none; }
  .columns:not(.heading) {
    grid-template-columns: minmax(0, 1fr) fit-content(45%);
    grid-template-areas: "identity amount" "category date" "account account";
    gap: .25rem .5rem;
  }
  .identity { grid-area: identity; }
  .value { grid-area: amount; }
  .date { grid-area: date; text-align: right; }
  .category { grid-area: category; }
  .account { grid-area: account; }
  .category, .account, .date { font-size: .875rem; color: var(--bs-secondary-color); }
  .category, .account { padding-left: 3rem; }
}
@media (max-width: 575px) {
  .add { flex: none; width: 52px; height: 52px; justify-content: center; border-radius: 50%; }
  .columns { padding: .875rem .75rem; }
}
</style>
