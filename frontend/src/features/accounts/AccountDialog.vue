<script setup lang="ts">
import { computed, nextTick, ref } from 'vue'
import { ApiError } from '../../api/client'
import { usePreferencesStore } from '../../stores/preferences'
import UiDialog from '../../components/ui/UiDialog.vue'
import UiCurrencyAmount from '../../components/ui/UiCurrencyAmount.vue'
import UiIcon from '../../components/ui/UiIcon.vue'
import { accounts, icons, types, type Account } from './accounts'

const props = defineProps<{ mode: 'create' | 'edit' | 'correct' | 'archive' | 'restore'; account?: Account }>()
const emit = defineEmits<{ close: []; saved: [account: Account]; reload: [] }>()
const titles = { create: 'Create account', edit: 'Edit account', correct: 'Correct opening balance',
  archive: 'Archive account', restore: 'Restore account' }
const settings = usePreferencesStore().current!
const today = new Intl.DateTimeFormat('sv-SE', { timeZone: settings.timezone }).format(new Date())
const currencies = [...new Set([settings.reportingCurrency, ...Intl.supportedValuesOf('currency')])]
const current = props.account
const name = ref(current?.name ?? '')
const type = ref<Account['type']>(current?.type ?? 'BANK')
const currency = ref(current?.currency ?? settings.reportingCurrency)
const opening = ref(current?.openingBalance ?? '0')
const date = ref(current?.openingDate ?? today)
const limit = ref(current?.creditLimit ?? '')
const icon = ref<Account['icon']>(current?.icon ?? null)
const color = ref(current?.color ?? null)
const saving = ref(false)
const error = ref('')
const conflict = ref(false)
const digits = computed(() => new Intl.NumberFormat('en', { style: 'currency', currency: currency.value })
  .resolvedOptions().maximumFractionDigits ?? 2)
const visible = ref(true)
const open = computed({ get: () => visible.value, set: show => { if (!show) close() } })

async function close() {
  if (saving.value || !visible.value) return
  // Let UiDialog close natively and restore focus before unmounting the form.
  visible.value = false
  await nextTick()
  emit('close')
}
let operation: { payload: string; key: string } | undefined

function validAmount(input: string) {
  return /^-?\d{1,15}(\.\d{1,4})?$/.test(input) && (input.split('.')[1]?.length ?? 0) <= digits.value
}

function canonical(amount: string) {
  const normalized = amount.replace(/^(-?)0+(?=\d)/, '$1').replace(/(\.\d*?)0+$/, '$1').replace(/\.$/, '')
  return normalized === '-0' ? '0' : normalized
}

async function submit() {
  if (saving.value || conflict.value) return
  error.value = ''
  const creditLimit = type.value === 'CREDIT_CARD' && limit.value !== '' ? limit.value : null
  if (props.mode === 'create' || props.mode === 'correct') {
    if (!validAmount(opening.value)) error.value = 'Check the opening balance and currency precision.'
    if (!date.value || date.value > today) error.value = 'Choose an opening date up to today.'
  }
  if (props.mode === 'create' || props.mode === 'edit') {
    if (!name.value.trim()) error.value = 'Enter an account name.'
    if (creditLimit && (creditLimit.startsWith('-') || !validAmount(creditLimit))) {
      error.value = 'Enter a non-negative credit limit in the account currency.'
    }
  }
  if (error.value) return
  saving.value = true
  const metadata = { name: name.value.trim(), icon: icon.value, color: color.value, creditLimit }
  const openingFields = { openingBalance: opening.value, openingDate: date.value }
  try {
    let saved: Account
    if (!current) {
      const request = { ...metadata, ...openingFields, type: type.value, currency: currency.value }
      const payload = JSON.stringify({ ...request, openingBalance: canonical(opening.value),
        creditLimit: creditLimit === null ? null : canonical(creditLimit) })
      if (operation?.payload !== payload) operation = { payload, key: crypto.randomUUID() }
      saved = await accounts.create(request, operation.key)
    } else if (props.mode === 'edit') {
      saved = await accounts.edit(current.id, { ...metadata, version: current.version })
    } else if (props.mode === 'correct') {
      saved = await accounts.correct(current.id, { ...openingFields, version: current.version })
    } else {
      saved = await accounts.archive(current)
    }
    emit('saved', saved)
  } catch (failure) {
    conflict.value = failure instanceof ApiError && [404, 409].includes(failure.problem.status)
    if (conflict.value) error.value = 'This account has changed or is unavailable. Refresh before continuing.'
    else if (failure instanceof ApiError && failure.problem.status === 400) {
      error.value = 'Check the account details, currency precision and date.'
    } else {
      error.value = current ? 'Could not confirm this change. Refresh to check the account.'
        : 'Creation is unconfirmed. Submit again with the same details to retry safely.'
    }
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <UiDialog v-model="open" :title="titles[mode]">
    <form class="d-grid gap-3" @submit.prevent="submit">
      <fieldset :disabled="saving || conflict" class="d-grid gap-3">
        <template v-if="mode === 'create' || mode === 'edit'">
          <label>Account name
            <input v-model="name" class="form-control" maxlength="80" required autocomplete="off" aria-describedby="privacy" />
          </label>
          <small id="privacy" class="text-body-secondary">Use a nickname. Keep account and card numbers, PINs and personal identifiers out of this field.</small>
          <div v-if="!current" class="row g-2">
            <label class="col-7">Account type
              <select v-model="type" class="form-select">
                <option v-for="(label, key) in types" :key="key" :value="key">{{ label }}</option>
              </select>
            </label>
            <label class="col-5">Currency
              <select v-model="currency" class="form-select">
                <option v-for="code in currencies" :key="code">{{ code }}</option>
              </select>
            </label>
          </div>
          <small v-else>{{ types[type] }} · {{ currency }} · Type and currency are fixed after creation.</small>
          <label v-if="type === 'CREDIT_CARD'">Credit limit (optional)
            <input v-model="limit" class="form-control" inputmode="decimal" maxlength="20" />
          </label>
          <div class="d-flex gap-1 flex-wrap align-items-center" role="group" aria-label="Account icon">
            <button class="btn" type="button" :aria-pressed="!icon" @click="icon = null">Default</button>
            <button v-for="(symbol, key) in icons" :key="key" type="button" class="btn"
              :aria-label="key + ' icon'" :aria-pressed="icon === key" @click="icon = key"><UiIcon :icon="symbol" /></button>
          </div>
          <div class="d-flex gap-2 align-items-center">
            <label class="d-flex align-items-center gap-2">Colour
              <input type="color" class="form-control form-control-color" :value="color ?? settings.accent"
                @input="color = ($event.target as HTMLInputElement).value" />
            </label>
            <button type="button" class="btn btn-link" :disabled="!color" @click="color = null">Reset</button>
          </div>
        </template>
        <template v-if="mode === 'create' || mode === 'correct'">
          <label>Opening balance ({{ currency }})
            <input v-model="opening" class="form-control" required maxlength="21" inputmode="text" aria-describedby="precision" />
          </label>
          <small id="precision" class="text-body-secondary">
            Use up to {{ digits }} decimal places. {{ type === 'CREDIT_CARD' ? 'Enter debt as a negative amount.' :
              type === 'INVESTMENT' ? 'Include uninvested cash only.' : 'Use a minus sign for a negative balance.' }}
          </small>
          <label>Opening date
            <input v-model="date" type="date" min="0001-01-01" :max="today" class="form-control" required />
          </label>
        </template>
        <p v-if="current && mode === 'archive'" class="mb-0">
          Archive <strong>{{ current.name }}</strong>? New transactions will be blocked until you restore it.
          <span v-if="current.balance !== '0'" class="d-block alert alert-warning mt-2 mb-0">
            The balance of <UiCurrencyAmount :amount="current.balance" :currency="currency" /> will still count in your totals.
          </span>
        </p>
        <p v-if="current && mode === 'restore'" class="mb-0">Restore {{ current.name }} to active accounts?</p>
      </fieldset>
      <div v-if="error" class="alert alert-danger mb-0" role="alert">{{ error }}</div>
      <div class="d-flex flex-wrap justify-content-end gap-2">
        <button type="button" class="btn btn-outline-primary" :disabled="saving" @click="close">Cancel</button>
        <button v-if="conflict || (current && error)" type="button" class="btn btn-primary" @click="emit('reload')">Refresh</button>
        <button v-if="!conflict" type="submit" class="btn btn-primary" :disabled="saving">
          {{ saving ? 'Saving…' : mode === 'edit' ? 'Save changes' : titles[mode] }}
        </button>
      </div>
    </form>
  </UiDialog>
</template>

<style scoped>
fieldset { min-width: 0; }
[aria-pressed=true] { background: var(--app-accent); color: var(--app-on-accent); }
label { min-width: 0; }
</style>
