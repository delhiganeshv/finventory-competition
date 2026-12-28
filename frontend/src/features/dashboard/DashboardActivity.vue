<script setup lang="ts">
import { ArrowDownLeft, ArrowUpRight, ArrowRightLeft } from '@lucide/vue'
import UiIcon from '../../components/ui/UiIcon.vue'
import UiCurrencyAmount from '../../components/ui/UiCurrencyAmount.vue'
import { formatBusinessDate } from '../../utils/formatters'
import { statuses, labels } from '../transactions/transactions'
import type { Activity } from './dashboard'

defineProps<{ entries: Activity[]; currency: string; outstanding?: boolean }>()
function incoming(item: Activity) {
  return item.type === 'BORROW' || item.type === 'COLLECT' || item.type === 'SELL' || item.type === 'INCOME' || item.type === 'REFUND'
}
</script>

<template>
  <section class="card p-3">
    <div class="d-flex justify-content-between align-items-center gap-2 mb-2">
      <h2 class="h6 mb-0">{{ outstanding ? 'Pending & upcoming' : 'Recent transactions' }}</h2>
      <RouterLink v-if="outstanding" :to="{ name: 'transactions', query: { upcoming: 1 } }" class="small">Payment schedule</RouterLink>
      <RouterLink v-else :to="{ name: 'transactions' }" class="small">View all</RouterLink>
    </div>
    <p v-if="!entries.length" class="text-body-secondary my-3">
      {{ outstanding ? 'No pending or upcoming transactions.' : 'No posted activity yet.' }}
    </p>
    <div v-else :class="{ activity: outstanding }">
      <RouterLink v-for="entry in entries" :key="entry.id" class="item"
        :to="{ name: 'transactions', query: { entry: entry.id } }">
        <UiIcon :icon="incoming(entry) ? ArrowDownLeft : entry.type === 'EXPENSE' ? ArrowUpRight : ArrowRightLeft" />
        <span>
          <strong>{{ entry.title || labels[entry.type] }}</strong>
          <small class="d-block text-body-secondary">
            {{ labels[entry.type] }} · {{ outstanding ? statuses[entry.status] : 'Posted' }}
            {{ entry.date ? ' · ' + formatBusinessDate(entry.date) : '' }}
          </small>
        </span>
        <UiCurrencyAmount :currency="currency" :amount="entry.amount"
          :class="{ 'text-success': incoming(entry), 'text-danger': entry.type === 'EXPENSE' }" />
      </RouterLink>
    </div>
  </section>
</template>

<style scoped>
.activity { max-height: 24rem; overflow: auto; }
.item { display: grid; grid-template-columns: auto 1fr auto; gap: .75rem; align-items: center;
  padding: .75rem .2rem; color: inherit; text-decoration: none; }
.item + .item { border-top: 1px solid var(--app-outline-variant); }
.item:hover strong { text-decoration: underline; }
@media (max-width: 575px) {
  .item { grid-template-columns: auto 1fr; gap: .25rem .5rem; }
  .numeric { grid-column: 2; }
}
</style>
