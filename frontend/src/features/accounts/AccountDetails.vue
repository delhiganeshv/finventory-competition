<script setup lang="ts">
import { labels } from '../transactions/transactions'
import { ref, watch } from 'vue'
import { Pencil, Archive, ArchiveRestore, ArrowLeft } from '@lucide/vue'
import UiIcon from '../../components/ui/UiIcon.vue'
import UiCurrencyAmount from '../../components/ui/UiCurrencyAmount.vue'
import UiErrorState from '../../components/ui/UiErrorState.vue'
import UiLoadingState from '../../components/ui/UiLoadingState.vue'
import UiEmptyState from '../../components/ui/UiEmptyState.vue'
import { formatBusinessDate } from '../../utils/formatters'
import { accounts, positionLabel, types, type Account, type History } from './accounts'

const props = defineProps<{ account: Account }>()
defineEmits<{ back: []; action: [mode: 'edit' | 'archive' | 'restore' | 'correct'] }>()
const history = ref<History>()
const loading = ref(false)
const failed = ref(false)
const page = ref(0)

async function load() {
  failed.value = false
  loading.value = true
  try { history.value = await accounts.history(props.account.id, page.value) }
  catch { failed.value = true }
  finally { loading.value = false }
}
watch(page, load, { immediate: true })
</script>

<template>
  <section class="card p-3 p-md-4 gap-3" aria-label="Account details">
    <div class="d-flex align-items-center justify-content-between gap-2">
      <button class="btn btn-link px-0 d-xl-none" @click="$emit('back')"><UiIcon :icon="ArrowLeft" /> All accounts</button>
      <span class="small text-body-secondary d-none d-xl-inline">{{ account.archived ? 'Archived' : 'Selected account' }}</span>
      <div class="d-flex gap-1">
        <button class="btn btn-outline-primary" @click="$emit('action', 'edit')"><UiIcon :icon="Pencil" :size="16" /> Edit</button>
        <button class="btn btn-outline-primary" @click="$emit('action', account.archived ? 'restore' : 'archive')">
          <UiIcon :icon="account.archived ? ArchiveRestore : Archive" :size="16" /> {{ account.archived ? 'Restore' : 'Archive' }}
        </button>
      </div>
    </div>
    <div>
      <h2 id="account-heading" tabindex="-1" class="mb-1">{{ account.name }}</h2>
      <span class="text-body-secondary">{{ types[account.type] }} · {{ account.currency }} {{ account.archived ? '· Archived' : '' }}</span>
    </div>
    <div class="position p-3">
      <div class="d-flex justify-content-between flex-wrap align-items-center gap-2 mb-2">
        <span>{{ positionLabel(account) }}</span>
        <UiCurrencyAmount class="h2 mb-0" :class="{ 'text-danger': account.balance.startsWith('-') }"
          :currency="account.currency" :amount="account.type === 'CREDIT_CARD' ? account.balance.replace(/^-/, '') : account.balance" />
      </div>
      <small v-if="account.projectedBalance && account.projectedBalance !== account.balance" class="d-block text-body-secondary">
        Projected position <UiCurrencyAmount :currency="account.currency" :amount="account.projectedBalance" signed />
      </small>
      <div v-if="account.creditLimit !== null" class="small">Limit
        <UiCurrencyAmount :currency="account.currency" :amount="account.creditLimit" />
      </div>
      <div v-if="account.openingDate" class="small">
        Opening <UiCurrencyAmount :currency="account.currency" :amount="account.openingBalance" />
        · {{ formatBusinessDate(account.openingDate) }}
      </div>
      <button v-if="account.canCorrectOpening" class="btn btn-link px-0" @click="$emit('action', 'correct')">Correct opening balance</button>
    </div>
    <h3 class="h6 mb-0">Transaction history</h3>
    <UiLoadingState v-if="loading" message="Loading history…" />
    <UiErrorState v-else-if="failed" title="Could not load history" retryable @retry="load" />
    <UiEmptyState v-else-if="!history?.items.length" title="No transactions" />
    <template v-else>
      <ul class="list-unstyled mb-0">
        <li v-for="entry in history.items" :key="entry.id" class="border-top py-2 d-flex flex-wrap gap-2 justify-content-between">
          <div>{{ labels[entry.kind] }}
            <small class="d-block text-body-secondary">{{ formatBusinessDate(entry.date) }} · {{ entry.status.toLowerCase() }}</small>
          </div>
          <UiCurrencyAmount :currency="entry.currency" :amount="entry.signedAmount" signed
            :class="{ 'text-danger': entry.signedAmount.startsWith('-') }" />
        </li>
      </ul>
      <nav v-if="history.totalElements > history.size" class="d-flex justify-content-between" aria-label="Transaction pages">
        <button class="btn btn-outline-primary" :disabled="!page" @click="page--">Previous</button>
        <button class="btn btn-outline-primary" :disabled="(page + 1) * history.size >= history.totalElements" @click="page++">Next</button>
      </nav>
    </template>
  </section>
</template>

<style scoped>
#account-heading:focus { outline: none; }
.position { background: var(--app-surface-container); border-radius: var(--app-radius); }
@media (max-width: 460px) {
  .btn { padding-inline: .5rem; }
  .btn :deep(svg) { display: none; }
}
</style>
