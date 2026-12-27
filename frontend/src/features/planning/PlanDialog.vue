<script setup lang="ts">
import { computed, ref } from 'vue'
import UiDialog from '../../components/ui/UiDialog.vue'
import { ApiError } from '../../api/client'
import { invalidAmount } from '../transactions/transactions'

const props = defineProps<{
  title: string
  action: string
  currency: string
  amountLabel?: string
  conflict: string
  destructive?: boolean
  submit: () => Promise<unknown>
}>()
const amount = defineModel<string>({ default: '' })
const emit = defineEmits<{ close: []; saved: []; refresh: [] }>()
const saving = ref(false)
const error = ref('')
const open = computed({ get: () => true, set: show => { if (!show && !saving.value) emit('close') } })
const digits = new Intl.NumberFormat('en', { style: 'currency', currency: props.currency })
  .resolvedOptions().maximumFractionDigits ?? 2

async function save() {
  if (saving.value) return
  if (props.amountLabel && invalidAmount(amount.value, digits)) {
    error.value = 'Enter a positive amount with up to ' + digits + ' decimal places.'
    return
  }
  error.value = ''
  saving.value = true
  try {
    await props.submit()
    emit('saved')
  } catch (failure) {
    const status = failure instanceof ApiError && failure.problem.status
    if (status === 409) error.value = props.conflict
    else if (status === 400) error.value = 'Check the fields, amount precision and dates.'
    else if (status === 404) error.value = 'This item is unavailable. Refresh the list.'
    else error.value = 'Could not confirm the change. Refresh to check before retrying.'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <UiDialog v-model="open" :title="title">
    <form class="d-grid gap-3" @submit.prevent="save">
      <fieldset class="d-grid gap-3" :disabled="saving">
        <slot />
        <label v-if="amountLabel">{{ amountLabel }} ({{ currency }})
          <input v-model.trim="amount" inputmode="decimal" class="form-control" required maxlength="20" autocomplete="off" />
        </label>
      </fieldset>
      <div v-if="error" class="alert alert-danger mb-0" role="alert">{{ error }}</div>
      <div class="d-flex gap-2 justify-content-end flex-wrap">
        <button type="button" class="btn btn-outline-primary" :disabled="saving" @click="emit('close')">Cancel</button>
        <button v-if="error" type="button" class="btn btn-outline-primary" @click="emit('refresh')">Refresh</button>
        <button type="submit" class="btn" :class="destructive ? 'btn-danger' : 'btn-primary'" :disabled="saving">
          {{ saving ? 'Saving…' : action }}
        </button>
      </div>
    </form>
  </UiDialog>
</template>
