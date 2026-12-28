<script setup lang="ts">
import DataDownload from '../settings/DataDownload.vue'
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
import { useRoute, useRouter } from 'vue-router'
import SchedulePanel from './SchedulePanel.vue'
import TransactionFilters from './TransactionFilters.vue'
import TransactionDialog from './TransactionDialog.vue'
import { postingTypes, invalidAmount, actions, statuses, labels, transactions, type Action, type Entry, type History } from './transactions'

const timezone = usePreferencesStore().current!.timezone
const icons = { BORROW: ArrowDownLeft, LEND: ArrowUpRight, REPAY: ArrowUpRight, COLLECT: ArrowDownLeft,
  BUY: ArrowUpRight, SELL: ArrowDownLeft, REFUND: ArrowDownLeft, EXPENSE: ArrowUpRight, INCOME: ArrowDownLeft, OPENING_BALANCE: Landmark,
  TRANSFER: ArrowRightLeft, CREDIT_CARD_REPAYMENT: CreditCard }
const history = ref<History>()
const page = ref(0)
const loading = ref(true)
const failed = ref(false)
const adding = ref(false)
const editing = ref<Entry>()
const duplicate = ref<Entry>()
const query = ref('')
const tagRevision = ref(0)
const route = useRoute()
const router = useRouter()
const activeRule = computed(() => route?.query?.rule)
const upcoming = computed(() => route?.query?.upcoming === '1')
const scheduled = ref(!!activeRule.value || upcoming.value)
watch(upcoming, active => { if (active) scheduled.value = true })
const scheduleRevision = ref(0)
watch(activeRule, id => { if (id) scheduled.value = true })

function filter(value: string) {
  query.value = value
  page.value = 0
}

function tagsChanged() {
  tagRevision.value++
  load()
}
const action = ref<Action | 'refund'>()
const refundAmount = ref('')
const refundNotes = ref('')
const refundKeys = new Map<string, string>()
const acting = ref(false)
const actionError = ref('')
const actualDate = ref('')
const today = () => new Intl.DateTimeFormat('sv-SE', { timeZone: timezone }).format(new Date())
const outstanding = computed(() => detail.value?.status === 'UPCOMING' || detail.value?.status === 'PENDING')
const message = ref('')
const detailOpen = ref(false)
const detail = ref<Entry>()
const hasRefunds = computed(() => !!detail.value?.refundedAmount && detail.value.refundedAmount !== '0')
const posted = computed(() => detail.value?.status === 'POSTED' && detail.value.type !== 'OPENING_BALANCE')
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
    const result = await transactions.list(page.value, signal, query.value)
    if (signal.aborted) return
    if (page.value && !result.items.length) page.value = 0
    else history.value = result
  } catch {
    if (!signal.aborted) failed.value = true
  } finally {
    if (!signal.aborted) loading.value = false
  }
}
watch([page, query], load, { immediate: true })

async function show(id: number) {
  refundKeys.clear()
  detailRequest?.abort()
  detailRequest = new AbortController()
  const { signal } = detailRequest
  action.value = undefined
  actionError.value = ''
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
watch(detailOpen, visible => {
  if (visible) return
  detailRequest?.abort()
  if (route?.query?.entry && !scheduled.value) router.replace({ query: {} })
})

const props = defineProps<{ entryId?: number }>()
watch(() => props.entryId, id => {
  if (id && Number.isSafeInteger(id) && id > 0) { scheduled.value = false; show(id) }
}, { immediate: true })

function confirmAction(next: Action | 'refund') {
  action.value = next
  actionError.value = ''
  actualDate.value = today()
  refundAmount.value = detail.value?.refundableAmount ?? ''
  refundNotes.value = ''
}

// Compare decimal strings exactly at the ledger's four-place scale.
function scaledAmount(value: string) {
  const [whole, fraction = ''] = value.split('.')
  return BigInt(whole + fraction.padEnd(4, '0'))
}

async function applyAction() {
  if (!action.value || !detail.value || acting.value || !detailRequest) return
  const { signal } = detailRequest
  acting.value = true
  actionError.value = ''
  try {
    let result: Entry
    if (action.value === 'refund') {
      const entry = detail.value
      const digits = new Intl.NumberFormat('en', { style: 'currency', currency: entry.currency })
        .resolvedOptions().maximumFractionDigits ?? 2
      if (!entry.canRefund || !entry.refundableAmount || invalidAmount(refundAmount.value, digits)
        || scaledAmount(refundAmount.value) > scaledAmount(entry.refundableAmount)) {
        actionError.value = 'Enter a positive amount within the remaining refund and currency precision.'
        return
      }
      const request = { version: entry.version, amount: refundAmount.value, date: actualDate.value,
        notes: refundNotes.value.trim() || null }
      const payload = JSON.stringify([entry.id, request])
      const key = refundKeys.get(payload) ?? crypto.randomUUID()
      refundKeys.set(payload, key)
      result = await transactions.refund(entry.id, request, key, signal)
      refundKeys.delete(payload)
    } else {
      result = await transactions.act(detail.value, action.value,
        action.value === 'post' ? actualDate.value : undefined, signal)
    }
    if (!signal.aborted) await saved(result)
  } catch {
    if (!signal.aborted) {
      actionError.value = action.value === 'void'
        ? 'Reload to check the latest status and linked refunds before trying again.'
        : 'Check the date and active accounts or category. Reload to verify the latest status.'
    }
  } finally {
    acting.value = false
  }
}

function edit(entry: Entry) {
  detailOpen.value = false
  editing.value = entry
  adding.value = true
}

async function saved(entry: Entry) {
  scheduleRevision.value++
  detailOpen.value = false
  duplicate.value = undefined
  const previous = editing.value
  editing.value = undefined
  balanceRequest?.abort()
  balanceRequest = new AbortController()
  const { signal } = balanceRequest
  adding.value = false
  message.value = labels[entry.type] + ' saved · ' + statuses[entry.status] + '.'
  if (page.value) page.value = 0
  else load()
  try {
    const ids = new Set([entry.accountId])
    if (entry.destinationAccountId) ids.add(entry.destinationAccountId)
    if (previous) {
      ids.add(previous.accountId)
      if (previous.destinationAccountId) ids.add(previous.destinationAccountId)
    }
    const updated = await Promise.all([...ids].map(id => accounts.get(String(id), signal)))
    if (!signal.aborted && message.value) {
      for (const account of updated) {
        const balance = formatCurrency(account.balance, account.currency).replace(/^-/, '−')
        message.value += ' ' + account.name + ' balance ' + balance + '.'
        if (account.projectedBalance && account.projectedBalance !== account.balance) {
          message.value += ' Projected ' + formatCurrency(account.projectedBalance, account.currency) + '.'
        }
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
    <div class="d-flex gap-2 mb-3 flex-wrap">
      <button class="btn" :class="scheduled ? 'btn-outline-primary' : 'btn-primary'" :aria-current="!scheduled ? 'page' : undefined"
        @click="scheduled = false; if (upcoming) $router.replace({ query: {} }); load()">History</button>
      <button class="btn" :class="scheduled ? 'btn-primary' : 'btn-outline-primary'" :aria-current="scheduled ? 'page' : undefined"
        @click="scheduled = true">Upcoming &amp; recurring</button>
    </div>
    <SchedulePanel v-if="scheduled" :revision="scheduleRevision" @show="show" />
    <div v-show="!scheduled">
    <DataDownload :path="`/data/transactions.csv?${query}`" label="Export filtered history" />
    <TransactionFilters :revision="tagRevision" @change="filter" />
    <UiToast v-if="message" class="mb-3 mw-100" :message="message" @dismiss="message = ''" />
    <UiLoadingState v-if="loading" message="Loading transactions…" />
    <UiErrorState v-else-if="failed" title="Could not load transactions" retryable @retry="load" />
    <UiEmptyState v-else-if="!history?.items.length" :title="query ? 'No matching transactions' : 'No transactions yet'"
      :description="query ? 'Try another search or clear filters.' : 'Add a transaction to start your history.'" />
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
                <small v-if="entry.ruleId" class="d-block text-primary">Recurring · #{{ entry.ruleId }}</small>
                <small v-if="entry.postingIssue" class="d-block text-danger">{{ entry.postingIssue }}</small>
                <small v-if="entry.tags?.length" class="d-block text-primary">{{ entry.tags.map(tag => '#' + tag.name).join(' ') }}</small>
                <small v-if="entry.title" class="d-block text-body-secondary">{{ labels[entry.type] }}</small>
                <small class="d-block" :class="entry.overdue ? 'text-danger fw-semibold' : 'text-body-secondary'">
                  {{ statuses[entry.status] }}{{ entry.overdue ? ' · Overdue' : '' }}
                </small>
              </span>
            </span>
            <span class="category text-break">{{ entry.categoryName ?? '—' }}</span>
            <span class="account text-break">
              {{ entry.accountName }}<template v-if="entry.destinationAccountId"> → {{ entry.destinationAccountName }}</template>
            </span>
            <span class="date">
              <small v-if="!entry.date && entry.expectedDate" class="d-block">Expected</small>
              {{ entry.date || entry.expectedDate ? formatBusinessDate((entry.date ?? entry.expectedDate)!) : '—' }}
            </span>
            <UiCurrencyAmount class="value text-end fw-semibold" :class="{ 'text-body-secondary': entry.status !== 'POSTED',
                'text-decoration-line-through': entry.status === 'CANCELLED' || entry.status === 'VOIDED' }" :currency="entry.currency"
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
    </div>
    <TransactionDialog v-if="adding" :existing="editing" :duplicate="duplicate" @tags-changed="tagsChanged"
      @close="adding = false; editing = undefined; duplicate = undefined" @saved="saved" />
    <UiDialog :model-value="detailOpen" @update:model-value="!acting && (detailOpen = $event)" title="Transaction details">
      <UiErrorState v-if="detailFailed" title="Could not load this transaction" retryable @retry="show(selected!)" />
      <UiLoadingState v-else-if="!detail" message="Loading transaction…" />
      <div v-else :class="detail.type" class="text-break">
        <p class="mb-1">{{ labels[detail.type] }} · {{ statuses[detail.status] }}{{ detail.overdue ? ' · Overdue' : '' }}</p>
        <p v-if="outstanding" class="text-body-secondary">Included in projected balances only.</p>
        <p v-if="detail.status === 'CANCELLED' || detail.status === 'VOIDED'">Excluded from actual and projected balances.</p>
        <p v-if="detail.postingIssue" class="alert alert-warning">{{ detail.postingIssue }}</p>
        <button v-if="detail.ruleId" class="btn btn-link px-0" @click="detailOpen = false; scheduled = true; $router.replace({ query: { rule: detail.ruleId } })">
          Rule #{{ detail.ruleId }} · {{ formatBusinessDate(detail.scheduledDate!) }}
        </button>
        <h3 v-if="detail.title" class="h5">{{ detail.title }}</h3>
        <UiCurrencyAmount class="value h2 d-block mb-4" :currency="detail.currency"
          :amount="detail.destinationAccountId ? detail.amount : detail.signedAmount" :signed="!detail.destinationAccountId" />
        <dl v-if="action !== 'refund'" class="mb-0">
          <template v-if="detail.date"><dt>Transaction date</dt><dd>{{ formatBusinessDate(detail.date) }}</dd></template>
          <template v-if="detail.expectedDate"><dt>Expected date</dt><dd>{{ formatBusinessDate(detail.expectedDate) }}</dd></template>
          <template v-if="detail.destinationSignedAmount">
            <dt>From</dt><dd>{{ detail.accountName }} · <UiCurrencyAmount :amount="detail.signedAmount" :currency="detail.currency" signed /></dd>
            <dt>To</dt><dd>{{ detail.destinationAccountName }} · <UiCurrencyAmount :amount="detail.destinationSignedAmount" :currency="detail.destinationCurrency ?? detail.currency" signed /></dd>
          </template>
          <template v-else><dt>Account</dt><dd>{{ detail.accountName }}</dd></template>
          <template v-if="detail.rate && detail.destinationCurrency">
            <dt>Applied rate</dt><dd>1 {{ detail.currency }} = {{ detail.rate }} {{ detail.destinationCurrency }}</dd>
          </template>
          <template v-if="detail.categoryName"><dt>Category</dt><dd>{{ detail.categoryName }}</dd></template>
          <template v-if="!detail.destinationAccountId">
            <dt>Original amount</dt><dd><UiCurrencyAmount :amount="detail.amount" :currency="detail.currency" /></dd>
          </template>
          <template v-if="detail.tags?.length"><dt>Tags</dt><dd>{{ detail.tags.map(tag => tag.name).join(', ') }}</dd></template>
          <template v-if="detail.notes"><dt>Notes</dt><dd class="notes">{{ detail.notes }}</dd></template>
          <template v-if="detail.originalExpenseId">
            <dt>Original expense</dt>
            <dd><button class="btn btn-link p-0" :disabled="acting" @click="show(detail.originalExpenseId)">
              View expense #{{ detail.originalExpenseId }}</button></dd>
          </template>
          <template v-if="detail.refundableAmount != null && detail.refundedAmount != null">
            <dt>Refunded</dt><dd>{{ formatCurrency(detail.refundedAmount, detail.currency) }}</dd>
            <dt>Remaining refundable</dt><dd>{{ formatCurrency(detail.refundableAmount, detail.currency) }}</dd>
          </template>
          <dt>Recorded</dt><dd>{{ formatTimestamp(detail.createdAt, timezone) }}</dd>
        </dl>
        <button v-if="!action && detail.type in postingTypes"
          class="btn btn-outline-secondary mt-3" @click="duplicate = detail; detailOpen = false; adding = true">
          Duplicate transaction
        </button>
        <div v-if="outstanding || posted" class="mt-3 pt-3 border-top">
          <p v-if="!action && hasRefunds" class="text-body-secondary">Only the title and notes can change until you void all posted refunds.</p>
          <div v-if="!action" class="d-flex flex-wrap gap-2">
            <button v-if="outstanding" class="btn btn-primary" @click="confirmAction('post')">Post transaction</button>
            <button v-if="detail.status === 'UPCOMING'" class="btn btn-outline-primary"
              @click="confirmAction('mark-pending')">Mark pending</button>
            <button v-if="detail.type in postingTypes" class="btn btn-outline-primary" @click="edit(detail)">Edit</button>
            <button v-if="outstanding" class="btn btn-outline-danger" @click="confirmAction('cancel')">Cancel transaction</button>
            <button v-if="posted && detail.canRefund"
              class="btn btn-primary" @click="confirmAction('refund')">Add refund</button>
            <button v-if="posted && !hasRefunds" class="btn btn-outline-danger" @click="confirmAction('void')">Void transaction</button>
          </div>
          <form v-else @submit.prevent="applyAction">
            <h3 class="h5">{{ action === 'refund' ? 'Add refund' : actions[action] + '?' }}</h3>
            <p v-if="action === 'refund' && detail.refundableAmount">
              {{ detail.accountName }} · {{ formatCurrency(detail.refundableAmount, detail.currency) }} available
            </p>
            <fieldset v-if="action === 'refund'" class="d-grid gap-3 mb-3" :disabled="acting">
              <label>Refund amount ({{ detail.currency }})
                <input v-model="refundAmount" inputmode="decimal" maxlength="20" class="form-control numeric" required />
              </label>
              <label>Refund date
                <input v-model="actualDate" type="date" class="form-control" :min="detail.date!" :max="today()" required />
              </label>
              <label>Notes (optional)
                <textarea v-model="refundNotes" class="form-control" maxlength="1000" rows="2"></textarea>
              </label>
            </fieldset>
            <p v-else-if="action === 'void'">This permanently reverses the balance changes. The transaction stays in history.</p>
            <label v-else-if="action === 'post'" class="mb-3">Actual transaction date
              <input v-model="actualDate" type="date" class="form-control" :max="today()" :disabled="acting" required />
              <small>Posting updates actual balances immediately.</small>
            </label>
            <p v-else-if="action === 'cancel'">This removes the amount from projections permanently. The record stays in history.</p>
            <p v-else>Confirm that this transaction has started. It will stay in projected balances until posted or cancelled.</p>
            <div v-if="actionError" role="alert" class="alert alert-danger">
              {{ actionError }} <button type="button" class="btn btn-link" @click="show(detail.id)">Reload</button>
            </div>
            <div class="d-flex flex-wrap gap-2">
              <button type="button" class="btn btn-outline-primary" :disabled="acting" @click="action = undefined">Back</button>
              <button :class="action === 'cancel' || action === 'void' ? 'btn btn-danger' : 'btn btn-primary'" :disabled="acting">
                {{ acting ? 'Saving…' : actions[action] }}
              </button>
            </div>
          </form>
        </div>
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
