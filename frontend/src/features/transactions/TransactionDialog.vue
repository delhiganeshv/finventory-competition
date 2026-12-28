<script setup lang="ts">
import { computed, nextTick, onUnmounted, ref, watch } from 'vue'
import { frequencies, type Rule } from './recurring'
import { apiRequest, ApiError } from '../../api/client'
import { usePreferencesStore } from '../../stores/preferences'
import UiDialog from '../../components/ui/UiDialog.vue'
import UiErrorState from '../../components/ui/UiErrorState.vue'
import UiLoadingState from '../../components/ui/UiLoadingState.vue'
import TransactionTags from './TransactionTags.vue'
import { accounts, type Account } from '../accounts/accounts'
import { categories, type Category } from '../categories/categories'
import { invalidAmount, postingTypes, statuses, transactions, type InitialStatus, type Entry, type Posting } from './transactions'

const { existing, duplicate, recurring, rule } = defineProps<{
  existing?: Entry; duplicate?: Entry; recurring?: boolean; rule?: Rule
}>()
const frequency = ref(rule?.frequency ?? 'MONTHLY')
const automatic = ref(rule?.automatic ?? false)
const endDate = ref(rule?.endDate ?? '')
const types = computed(() => recurring
  ? { INCOME: postingTypes.INCOME, EXPENSE: postingTypes.EXPENSE, TRANSFER: postingTypes.TRANSFER }
  : postingTypes)
const emit = defineEmits<{ close: []; scheduled: []; tagsChanged: []; saved: [entry: Entry] }>()
const settings = usePreferencesStore().current!
const today = new Intl.DateTimeFormat('sv-SE', { timeZone: settings.timezone }).format(new Date())
const source = existing ?? duplicate ?? rule
const tagIds = ref((existing ?? duplicate)?.tags?.map(tag => tag.id) ?? [])
const managing = ref(false)
const type = ref<Posting['type']>(source && source.type in postingTypes
  ? source.type as Posting['type'] : 'EXPENSE')
const locked = !!existing?.refundedAmount && existing.refundedAmount !== '0'
const status = ref<InitialStatus>(recurring ? 'UPCOMING' : existing?.status === 'UPCOMING' || existing?.status === 'PENDING' ? existing.status : 'POSTED')
const title = ref(source?.title ?? '')
const date = ref(rule?.startDate ?? (existing ? existing.date ?? existing.expectedDate ?? '' : today))
const amount = ref(source?.amount ?? '')
const notes = ref((existing ?? duplicate)?.notes ?? '')
const accountId = ref(source?.accountId)
const categoryId = ref(source?.categoryId ?? undefined)
const destinationId = ref(source?.destinationAccountId ?? undefined)
watch(status, value => { date.value = value === 'PENDING' ? '' : today })
const moving = computed(() => type.value === 'TRANSFER' || type.value === 'CREDIT_CARD_REPAYMENT')
const available = ref<Account[]>([])
const choices = ref<Category[]>([])
const sources = computed(() => moving.value ? available.value.filter(a => a.type !== 'CREDIT_CARD') : available.value)
const account = computed(() => sources.value.find(item => item.id === accountId.value))
const destinations = computed(() => available.value.filter(a => a.id !== accountId.value
  && (type.value === 'TRANSFER' || a.currency === account.value?.currency) && (a.type === 'CREDIT_CARD') === (type.value === 'CREDIT_CARD_REPAYMENT')))
const destination = computed(() => destinations.value.find(item => item.id === destinationId.value))
const cross = computed(() => type.value === 'TRANSFER' && !!destination.value && destination.value.currency !== account.value?.currency)
const rate = ref((existing ?? duplicate)?.rate ?? '')
const received = ref(existing?.rate ? existing.destinationSignedAmount ?? '' : '')
watch(amount, () => { received.value = '' })
watch([accountId, destinationId], () => { rate.value = ''; received.value = '' })
const earliest = computed(() => {
  const start = account.value?.openingDate ?? '0001-01-01'
  return destination.value && destination.value.openingDate > start ? destination.value.openingDate : start
})
const digits = computed(() => new Intl.NumberFormat('en', { style: 'currency',
  currency: account.value?.currency ?? source?.currency ?? settings.reportingCurrency }).resolvedOptions().maximumFractionDigits ?? 2)
const amountError = computed(() => amount.value && invalidAmount(amount.value, digits.value))
const dateError = computed(() => date.value
  ? (status.value === 'POSTED' && date.value > today) || date.value < earliest.value
  : status.value !== 'PENDING')
const loading = ref(true)
const failed = ref(false)
const saving = ref(false)
const error = ref('')
const visible = ref(true)
const open = computed({ get: () => visible.value, set: show => { if (!show) close() } })
const lifetime = new AbortController()
const { signal } = lifetime
onUnmounted(() => lifetime.abort())

async function close(saved?: Entry) {
  if (saving.value || managing.value || !visible.value) return
  visible.value = false
  await nextTick()
  if (signal.aborted) return
  if (saved) emit('saved', saved)
  else emit('close')
}

async function activeAccounts() {
  const result: Account[] = []
  for (let page = 0; ; page++) {
    const list = await accounts.list(false, page, signal)
    result.push(...list.items)
    if (!list.items.length || result.length >= list.totalElements) return result
  }
}

async function load() {
  if (locked) {
    // The original selection may have been archived since the refund.
    loading.value = false
    return
  }
  loading.value = true
  failed.value = false
  try {
    const [list, expenses, income] = await Promise.all([
      activeAccounts(), categories.list('EXPENSE', false, signal), categories.list('INCOME', false, signal),
    ])
    if (signal.aborted) return
    available.value = list
    if (!account.value) accountId.value = source ? undefined : sources.value[0]?.id
    choices.value = [...expenses, ...income]
    if (!compatible.value.some(item => item.id === categoryId.value)) categoryId.value = undefined
  } catch {
    if (!signal.aborted) failed.value = true
  } finally {
    if (!signal.aborted) loading.value = false
  }
}
const compatible = computed(() => choices.value.filter(item => item.type === type.value))
watch(type, () => {
  error.value = ''
  categoryId.value = undefined
  destinationId.value = undefined
  if (!account.value) accountId.value = source ? undefined : sources.value[0]?.id
})
watch(destinations, () => { if (!destination.value) destinationId.value = undefined })
load()

// An unconfirmed draft may be changed and then restored before retrying.
const operations = new Map<string, string>()
async function submit() {
  if (managing.value || saving.value || loading.value || failed.value) return
  error.value = ''
  if (recurring && !date.value) error.value = 'Choose a start date.'
  else if (recurring && endDate.value && endDate.value < date.value) error.value = 'Choose an end date on or after the start date.'
  else if (recurring && rule?.lastDate && (date.value !== rule.startDate || frequency.value !== rule.frequency)
    && date.value <= rule.lastDate) error.value = 'Change the start date to a day after the last generated payment.'
  else if (!title.value.trim()) error.value = 'Enter a title.'
  else if (!locked && !account.value) error.value = 'Choose an account.'
  else if (!amount.value || amountError.value || dateError.value) error.value = 'Check the amount and transaction date.'
  if (error.value || !accountId.value) return

  const fields = {
    accountId: accountId.value, title: title.value.trim(), amount: amount.value,
    notes: notes.value.trim() || null,
    ...(locked || recurring ? {} : { tagIds: [...tagIds.value].sort((a, b) => a - b) }),
    ...(recurring ? {} : existing ? { version: existing.version } : { status: status.value }),
    ...(status.value === 'POSTED' ? { date: date.value } : { expectedDate: date.value || undefined }),
  }
  let request: Posting
  if (type.value === 'TRANSFER' || type.value === 'CREDIT_CARD_REPAYMENT') {
    if (!destination.value) {
      error.value = 'Choose a destination account.'
      return
    }
    request = { ...fields, type: type.value, destinationAccountId: destination.value.id,
      ...(cross.value && !recurring ? { rate: rate.value || undefined, destinationAmount: received.value || undefined } : {}) }
  } else {
    if (!categoryId.value) {
      error.value = 'Choose a category.'
      return
    }
    request = { ...fields, type: type.value, categoryId: categoryId.value }
  }
  const canonical = amount.value.replace(/^0+(?=\d)/, '').replace(/(\.\d*?)0+$/, '$1').replace(/\.$/, '')
  const payload = JSON.stringify({ ...request, amount: canonical })
  saving.value = true
  try {
    if (recurring) {
      const json = { transaction: request, frequency: frequency.value, endDate: endDate.value || null,
        automatic: automatic.value, version: rule?.version }
      const identity = JSON.stringify(json)
      const key = operations.get(identity) ?? crypto.randomUUID()
      operations.set(identity, key)
      await apiRequest(rule ? `/recurring/${rule.id}` : '/recurring', {
        method: rule ? 'PUT' : 'POST', signal,
        json, headers: rule ? undefined : { 'Idempotency-Key': key },
      })
      if (!signal.aborted) emit('scheduled')
      return
    }
    const key = operations.get(payload) ?? crypto.randomUUID()
    operations.set(payload, key)
    const entry = existing ? await transactions.edit(existing.id, request, signal)
      : await transactions.create(request, key, signal)
    if (signal.aborted) return
    saving.value = false
    await close(entry)
  } catch (failure) {
    if (signal.aborted) return
    saving.value = false
    const status = failure instanceof ApiError ? failure.problem.status : undefined
    if (recurring) {
      error.value = status === 400 ? 'Check the amount, currency and dates. A new start must follow the last generated date.'
        : 'Check active selections and refresh the schedule before retrying. A due payment may already have been generated.'
    } else if (cross.value && status === 409) error.value = 'Check the account versions and supply a rate or save one for this date.'
    else if (cross.value && status === 400) error.value = 'Check both amounts and the rate. The received amount must match the rounded conversion.'
    else if (status === 400) error.value = 'Check the title, amount, currency precision and date.'
    else if (status === 404 && tagIds.value.length) {
      error.value = 'A tag or selection is unavailable. Reopen the form to refresh your choices.'
    } else if (status === 409 || status === 404) {
      error.value = existing ? 'This transaction or a selection may have changed. Reopen it to review the latest version before saving.'
        : 'Check that your selections are still active and use the same currency.'
      await load()
    } else error.value = 'Save unconfirmed. Retry with the same details to check this transaction safely.'
  }
}
</script>

<template>
  <UiDialog v-model="open" :title="recurring ? (rule ? 'Edit recurring rule' : 'New recurring rule') : existing ? 'Edit transaction' : duplicate ? 'Duplicate transaction' : 'Add transaction'">
    <UiLoadingState v-if="loading" message="Loading accounts and categories…" />
    <UiErrorState v-else-if="failed" title="Could not load accounts and categories" retryable @retry="load" />
    <div v-else-if="!locked && !available.length">
      <p>You need an active account to record a transaction.</p>
      <RouterLink class="btn btn-primary" to="/accounts">Manage accounts</RouterLink>
    </div>
    <form v-else class="d-grid gap-3" @submit.prevent="submit">
      <fieldset :disabled="saving" class="fields d-grid" :class="{ moving }">
        <p v-if="existing" class="full mb-0 fw-semibold">{{ postingTypes[type] }} · {{ statuses[status] }}</p>
        <div v-else class="type-options full" :class="{ recurring }" role="group" aria-label="Transaction type">
          <button v-for="(label, key) in types" :key="key" type="button" class="btn" :aria-pressed="key === type"
            :class="type === key ? 'btn-primary' : 'btn-outline-primary'" @click="type = key">{{ label }}</button>
        </div>
        <label>{{ moving ? 'From account' : 'Account' }}
          <select v-model="accountId" :disabled="locked" class="form-select" required>
            <option disabled :value="undefined">Select account</option>
            <option v-if="locked" :value="existing!.accountId">{{ existing!.accountName }}</option>
            <option v-for="a in sources" :key="a.id" :value="a.id">{{ a.name }} · {{ a.currency }}</option>
          </select>
        </label>
        <label v-if="moving && destinations.length">{{ type === 'TRANSFER' ? 'To account' : 'Credit card' }}
          <select v-model="destinationId" name="destination" class="form-select" required>
            <option disabled :value="undefined">Select destination</option>
            <option v-for="a in destinations" :key="a.id" :value="a.id">{{ a.name }} · {{ a.currency }}</option>
          </select>
        </label>
        <div v-else-if="moving" role="status">
          <p v-if="!sources.length">Choose a bank, cash, wallet or investment cash account to pay from.</p>
          <p v-else>Choose another source or add {{ type === 'TRANSFER' ? 'a second asset account' : 'a credit card in ' + account?.currency }}.</p>
          <RouterLink class="btn btn-outline-primary" to="/accounts">Manage accounts</RouterLink>
        </div>
        <small v-if="cross && recurring" class="full">Each transfer uses the latest saved direct rate on or before its scheduled date. A missing rate leaves the transfer pending.</small>
        <template v-else-if="cross">
          <label>Rate · {{ destination?.currency }} per {{ account?.currency }}
            <input v-model.trim="rate" inputmode="decimal" class="form-control" maxlength="31" placeholder="Use dated rate" />
            <small>Leave blank to use the latest saved rate on or before the transaction date.</small>
          </label>
          <label>Received ({{ destination?.currency }})
            <input v-model.trim="received" inputmode="decimal" class="form-control" maxlength="20" placeholder="Calculate on save" />
            <small>Optional. Checked against the applied rate.</small>
          </label>
        </template>
        <label>Amount ({{ account?.currency ?? source?.currency }})
          <input v-model="amount" :disabled="locked" inputmode="decimal" class="form-control fs-4 numeric" required maxlength="20" autocomplete="off"
            placeholder="0" aria-describedby="precision" :aria-invalid="!!amountError" />
          <small id="precision" :class="amountError ? 'text-danger' : 'text-body-secondary'" aria-live="polite">
            {{ digits ? 'Enter a positive amount with up to ' + digits + ' decimal places.' : 'Enter a positive whole amount.' }}
          </small>
        </label>
        <label class="full">Title
          <input v-model="title" class="form-control" required maxlength="120" autocomplete="off" aria-describedby="privacy" />
        </label>
        <label v-if="!moving && (locked || compatible.length)">Category
          <select v-model="categoryId" :disabled="locked" required class="form-select">
            <option disabled :value="undefined">Select category</option>
            <option v-if="locked" :value="existing!.categoryId">{{ existing!.categoryName }}</option>
            <option v-for="item in compatible" :key="item.id" :value="item.id">
              {{ item.parentName ? item.parentName + ' / ' : '' }}{{ item.name }}
            </option>
          </select>
        </label>
        <div v-else-if="!moving" role="status">
          <p>No active {{ postingTypes[type].toLowerCase() }} categories.</p>
          <RouterLink class="btn btn-outline-primary" to="/categories">Manage categories</RouterLink>
        </div>
        <template v-if="recurring">
          <label>Repeat
            <select v-model="frequency" class="form-select">
              <option v-for="(label, value) in frequencies" :key="value" :value="value">{{ label }}</option>
            </select>
          </label>
          <label>End date (optional)
            <input v-model="endDate" class="form-control" type="date" :min="date" />
          </label>
          <small v-if="rule?.lastDate" class="full">Last generated on {{ rule.lastDate }}. Edits apply to ungenerated dates only.</small>
        </template>
        <label v-else-if="!existing">Status
          <select v-model="status" class="form-select" name="status">
            <option value="POSTED">Posted</option>
            <option value="PENDING">Pending</option>
            <option value="UPCOMING">Upcoming</option>
          </select>
        </label>
        <label>{{ recurring ? 'Start date' : status === 'POSTED' ? 'Transaction date' : status === 'PENDING' ? 'Expected date (optional)' : 'Expected date' }}
          <input v-model="date" :disabled="locked" type="date" class="form-control" :required="status !== 'PENDING'" :min="earliest" :max="status === 'POSTED' ? today : undefined"
            :aria-invalid="dateError" aria-describedby="date-range" />
          <small v-if="dateError" id="date-range" class="text-danger" role="alert">Choose a date from {{ earliest }}{{ status === 'POSTED' ? ' to ' + today : ' onward' }}.</small>
        </label>
        <div v-if="recurring" class="full">
          <label class="d-flex align-items-center gap-2">
            <input v-model="automatic" class="form-check-input mt-0" type="checkbox" /> Post automatically
          </label>
          <small>Past dates generate catch-up entries. {{ automatic ? 'Eligible payments post on their due dates, including past dates.' : 'Review pending payments before posting.' }}</small>
        </div>
        <small v-else-if="status !== 'POSTED'" class="full text-body-secondary">Included in projected balances until posted or cancelled.</small>
        <label v-if="!recurring" class="full">Notes (optional)
          <textarea v-model="notes" rows="2" class="form-control" maxlength="1000" aria-describedby="privacy"></textarea>
        </label>
        <TransactionTags v-if="!locked && !recurring" v-model="tagIds" class="full" :selected="(existing ?? duplicate)?.tags ?? []"
          @busy="managing = $event" @changed="emit('tagsChanged')" />
        <small id="privacy" class="full text-body-secondary">Leave out card and account numbers, passwords and personal IDs.</small>
      </fieldset>
      <p v-if="error" class="alert alert-danger mb-0" role="alert">{{ error }}</p>
      <div class="d-flex gap-2 justify-content-end">
        <button type="button" class="btn btn-outline-primary" :disabled="saving || managing" @click="close()">Cancel</button>
        <button class="btn btn-primary" :disabled="saving || managing || (!locked && (!account || (moving ? !destination : !compatible.length)))">
          {{ saving ? 'Saving…' : recurring ? 'Save rule' : existing ? 'Save changes' : 'Save transaction' }}
        </button>
      </div>
    </form>
  </UiDialog>
</template>

<style scoped>
fieldset, label, input { min-width: 0; }
.fields { gap: 1rem; }
.type-options.recurring { grid-template-columns: repeat(3, minmax(0, 1fr)); }
.type-options.recurring button { padding-inline: .25rem; }
.type-options { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: .375rem; }
label { display: grid; gap: .375rem; align-content: start; }
input[type=date] { appearance: none; }
@media (max-width: 575px) {
  .fields { row-gap: .625rem; }
  .moving { row-gap: .5rem; }
  .moving label { gap: .125rem; }
  textarea { height: 3rem; }
}
@media (min-width: 576px) {
  .fields { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .full, .fields > [role=status] { grid-column: 1 / -1; }
}
</style>
