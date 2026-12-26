<script setup lang="ts">
import { computed, nextTick, onUnmounted, ref, watch } from 'vue'
import { ApiError } from '../../api/client'
import { usePreferencesStore } from '../../stores/preferences'
import UiDialog from '../../components/ui/UiDialog.vue'
import UiErrorState from '../../components/ui/UiErrorState.vue'
import UiLoadingState from '../../components/ui/UiLoadingState.vue'
import { accounts, type Account } from '../accounts/accounts'
import { categories, type Category } from '../categories/categories'
import { postingTypes, transactions, type Entry, type Posting } from './transactions'

const emit = defineEmits<{ close: []; saved: [entry: Entry] }>()
const settings = usePreferencesStore().current!
const today = new Intl.DateTimeFormat('sv-SE', { timeZone: settings.timezone }).format(new Date())
const type = ref<Posting['type']>('EXPENSE')
const title = ref('')
const date = ref(today)
const amount = ref('')
const notes = ref('')
const accountId = ref<number>()
const categoryId = ref<number>()
const destinationId = ref<number>()
const moving = computed(() => type.value === 'TRANSFER' || type.value === 'CREDIT_CARD_REPAYMENT')
const available = ref<Account[]>([])
const choices = ref<Category[]>([])
const sources = computed(() => moving.value ? available.value.filter(a => a.type !== 'CREDIT_CARD') : available.value)
const account = computed(() => sources.value.find(item => item.id === accountId.value))
const destinations = computed(() => available.value.filter(a => a.id !== accountId.value
  && a.currency === account.value?.currency && (a.type === 'CREDIT_CARD') === (type.value === 'CREDIT_CARD_REPAYMENT')))
const destination = computed(() => destinations.value.find(item => item.id === destinationId.value))
const earliest = computed(() => {
  const start = account.value?.openingDate ?? '0001-01-01'
  return destination.value && destination.value.openingDate > start ? destination.value.openingDate : start
})
const digits = computed(() => new Intl.NumberFormat('en', { style: 'currency',
  currency: account.value?.currency ?? settings.reportingCurrency }).resolvedOptions().maximumFractionDigits ?? 2)
const amountError = computed(() => amount.value && (!/^\d{1,15}(\.\d{1,4})?$/.test(amount.value)
  || !/[1-9]/.test(amount.value) || (amount.value.split('.')[1]?.length ?? 0) > digits.value))
const dateError = computed(() => !date.value || date.value > today || date.value < earliest.value)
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
  if (saving.value || !visible.value) return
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
  loading.value = true
  failed.value = false
  try {
    const [list, expenses, income] = await Promise.all([
      activeAccounts(), categories.list('EXPENSE', false, signal), categories.list('INCOME', false, signal),
    ])
    if (signal.aborted) return
    available.value = list
    if (!account.value) accountId.value = sources.value[0]?.id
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
  if (!account.value) accountId.value = sources.value[0]?.id
})
watch(destinations, () => { if (!destination.value) destinationId.value = undefined })
load()

// An unconfirmed draft may be changed and then restored before retrying.
const operations = new Map<string, string>()
async function submit() {
  if (saving.value || loading.value || failed.value) return
  error.value = ''
  if (!title.value.trim()) error.value = 'Enter a title.'
  else if (!account.value) error.value = 'Choose an account.'
  else if (!amount.value || amountError.value || dateError.value) error.value = 'Check the amount and transaction date.'
  if (error.value || !account.value) return

  const fields = { accountId: account.value.id, title: title.value.trim(), amount: amount.value,
    notes: notes.value.trim() || null, date: date.value }
  let request: Posting
  if (type.value === 'TRANSFER' || type.value === 'CREDIT_CARD_REPAYMENT') {
    if (!destination.value) {
      error.value = 'Choose a destination account.'
      return
    }
    request = { ...fields, type: type.value, destinationAccountId: destination.value.id }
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
    const key = operations.get(payload) ?? crypto.randomUUID()
    operations.set(payload, key)
    const entry = await transactions.create(request, key, signal)
    if (signal.aborted) return
    saving.value = false
    await close(entry)
  } catch (failure) {
    if (signal.aborted) return
    saving.value = false
    const status = failure instanceof ApiError ? failure.problem.status : undefined
    if (status === 400) error.value = 'Check the title, amount, currency precision and date.'
    else if (status === 409 || status === 404) {
      error.value = 'Check that your selections are still active and use the same currency.'
      await load()
    } else error.value = 'Save unconfirmed. Retry with the same details to check this transaction safely.'
  }
}
</script>

<template>
  <UiDialog v-model="open" title="Add transaction">
    <UiLoadingState v-if="loading" message="Loading accounts and categories…" />
    <UiErrorState v-else-if="failed" title="Could not load accounts and categories" retryable @retry="load" />
    <div v-else-if="!available.length">
      <p>You need an active account to record a transaction.</p>
      <RouterLink class="btn btn-primary" to="/accounts">Manage accounts</RouterLink>
    </div>
    <form v-else class="d-grid gap-3" @submit.prevent="submit">
      <fieldset :disabled="saving" class="fields d-grid" :class="{ moving }">
        <div class="type-options full" role="group" aria-label="Transaction type">
          <button v-for="(label, key) in postingTypes" :key="key" type="button" class="btn" :aria-pressed="key === type"
            :class="type === key ? 'btn-primary' : 'btn-outline-primary'" @click="type = key">{{ label }}</button>
        </div>
        <label>{{ moving ? 'From account' : 'Account' }}
          <select v-model="accountId" class="form-select" required>
            <option disabled :value="undefined">Select account</option>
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
          <p v-else>Choose another source or add {{ type === 'TRANSFER' ? 'a second asset account' : 'a credit card' }} in {{ account?.currency }}.</p>
          <RouterLink class="btn btn-outline-primary" to="/accounts">Manage accounts</RouterLink>
        </div>
        <label>Amount ({{ account?.currency }})
          <input v-model="amount" inputmode="decimal" class="form-control fs-4 numeric" required maxlength="20" autocomplete="off"
            placeholder="0" aria-describedby="precision" :aria-invalid="!!amountError" />
          <small id="precision" :class="amountError ? 'text-danger' : 'text-body-secondary'" aria-live="polite">
            {{ digits ? 'Enter a positive amount with up to ' + digits + ' decimal places.' : 'Enter a positive whole amount.' }}
          </small>
        </label>
        <label class="full">Title
          <input v-model="title" class="form-control" required maxlength="120" autocomplete="off" aria-describedby="privacy" />
        </label>
        <label v-if="!moving && compatible.length">Category
          <select v-model="categoryId" required class="form-select">
            <option disabled :value="undefined">Select category</option>
            <option v-for="item in compatible" :key="item.id" :value="item.id">
              {{ item.parentName ? item.parentName + ' / ' : '' }}{{ item.name }}
            </option>
          </select>
        </label>
        <div v-else-if="!moving" role="status">
          <p>No active {{ postingTypes[type].toLowerCase() }} categories.</p>
          <RouterLink class="btn btn-outline-primary" to="/categories">Manage categories</RouterLink>
        </div>
        <label>Transaction date
          <input v-model="date" type="date" class="form-control" required :min="earliest" :max="today"
            :aria-invalid="dateError" aria-describedby="date-range" />
          <small v-if="dateError" id="date-range" class="text-danger" role="alert">Choose a date from {{ earliest }} to {{ today }}.</small>
        </label>
        <label class="full">Notes (optional)
          <textarea v-model="notes" rows="2" class="form-control" maxlength="1000" aria-describedby="privacy"></textarea>
        </label>
        <small id="privacy" class="full text-body-secondary">Leave out card and account numbers, passwords and personal IDs.</small>
      </fieldset>
      <p v-if="error" class="alert alert-danger mb-0" role="alert">{{ error }}</p>
      <div class="d-flex gap-2 justify-content-end">
        <button type="button" class="btn btn-outline-primary" :disabled="saving" @click="close()">Cancel</button>
        <button class="btn btn-primary" :disabled="saving || !account || (moving ? !destination : !compatible.length)">
          {{ saving ? 'Saving…' : 'Save transaction' }}
        </button>
      </div>
    </form>
  </UiDialog>
</template>

<style scoped>
fieldset, label, input { min-width: 0; }
.fields { gap: 1rem; }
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
