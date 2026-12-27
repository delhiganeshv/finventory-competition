<script setup lang="ts">
import { computed } from 'vue'
import { formatCurrency } from '../../utils/formatters'
import UiEmptyState from '../../components/ui/UiEmptyState.vue'
import type { Dashboard } from './dashboard'

const props = defineProps<{ data: Dashboard }>()
// Only scale pixels with Number. Labels use the server's exact decimal strings.
function scale(values: string[]) {
  let min = 0
  let max = 0
  for (const value of values) {
    min = Math.min(min, Number(value))
    max = Math.max(max, Number(value))
  }
  const span = max - min || 1
  const zero = -min / span * 100
  function bar(value: string) {
    const size = Math.abs(Number(value)) / span * 100
    return { '--offset': (value.startsWith('-') ? zero - size : zero) + '%', '--size': size + '%' }
  }
  return { zero: zero + '%', bar }
}

const flow = computed(() => scale(props.data.series.flatMap(item => [item.income, item.netExpenses])))
const category = computed(() => scale(props.data.categories.map(item => item.netExpenses)))
const dates = computed(() => new Intl.DateTimeFormat('en-IN', {
  timeZone: 'UTC', year: props.data.grouping === 'day' ? undefined : 'numeric',
  month: props.data.grouping === 'year' ? undefined : 'short',
  day: props.data.grouping === 'day' ? 'numeric' : undefined,
}))
function label(start: string) {
  return dates.value.format(new Date(start + 'T00:00:00Z'))
}
</script>

<template>
  <section class="card p-3">
    <h2 class="h6">Income vs net expenses</h2>
    <UiEmptyState v-if="!data.series.length" title="No posted income or expenses" description="Try another reporting period." />
    <template v-else>
      <div class="small d-flex gap-3 mb-3">
        <span><i class="key bg-primary" /> Income</span>
        <span><i class="key expense" /> Net expenses</span>
      </div>
      <div class="plot" role="region" aria-label="Comparison by reporting period" tabindex="0">
        <div class="columns" :style="{ '--zero': flow.zero }">
          <div v-for="row in data.series" :key="row.start" class="pair" tabindex="0"
            :title="label(row.start) + ' · Income ' + formatCurrency(row.income, data.currency) +
              ' · Net expenses ' + formatCurrency(row.netExpenses, data.currency)">
            <div class="bars" aria-hidden="true">
              <i class="bg-primary" :style="flow.bar(row.income)" />
              <i class="expense" :style="flow.bar(row.netExpenses)" />
            </div>
            <span>{{ label(row.start) }}</span>
            <span class="visually-hidden">Income {{ formatCurrency(row.income, data.currency) }},
              net expenses {{ formatCurrency(row.netExpenses, data.currency) }}</span>
          </div>
        </div>
      </div>
      <details class="mt-2 small">
        <summary>View amounts by {{ data.grouping }}</summary>
        <table class="table mt-2">
          <thead><tr><th>Date</th><th>Income</th><th>Net expenses</th></tr></thead>
          <tbody><tr v-for="row in data.series" :key="row.start">
            <th scope="row">{{ label(row.start) }}</th>
            <td>{{ formatCurrency(row.income, data.currency) }}</td>
            <td>{{ formatCurrency(row.netExpenses, data.currency) }}</td>
          </tr></tbody>
        </table>
      </details>
    </template>
  </section>
  <section class="card p-3">
    <h2 class="h6">Net expenses by category</h2>
    <UiEmptyState v-if="!data.categories.length" title="No expenses or refunds this period" />
    <div v-else class="category-list" :style="{ '--zero': category.zero }">
      <div v-for="item in data.categories" :key="item.id" class="mt-3">
        <div class="d-flex flex-wrap justify-content-between gap-1 small">
          <span>{{ item.name }}</span>
          <strong>{{ formatCurrency(item.netExpenses, data.currency) }}</strong>
        </div>
        <div class="track mt-1" aria-hidden="true">
          <i :style="category.bar(item.netExpenses)" :class="item.netExpenses.startsWith('-') ? 'bg-success' : 'bg-primary'" />
        </div>
      </div>
    </div>
  </section>
</template>

<style scoped>
.key { display: inline-block; width: .7rem; height: .7rem; border-radius: 50%; }
.expense { background: var(--app-secondary); }
.plot { overflow-x: auto; padding: .3rem; }
.columns { display: flex; min-width: max-content; }
.pair { flex: 1; min-width: 3.5rem; text-align: center; font-size: var(--app-font-label); }
.bars { position: relative; height: 9rem; display: flex; justify-content: center; gap: .2rem;
  background: repeating-linear-gradient(to bottom, var(--app-outline-variant) 0 1px, transparent 1px 25%); }
.bars::after, .track::after { content: ''; position: absolute; background: var(--bs-body-color); }
.bars::after { left: 0; right: 0; bottom: var(--zero); height: 1px; }
.bars i { position: relative; bottom: var(--offset); align-self: end; height: var(--size); width: 1.2rem; border-radius: .2rem; }
.track { position: relative; height: .5rem; background: var(--app-surface-container-high); }
.track::after { top: 0; left: var(--zero); width: 1px; height: 100%; }
.track i { display: block; position: relative; left: var(--offset); width: var(--size); height: 100%; }
.category-list { max-height: 19rem; overflow: auto; }
table { table-layout: fixed; }
</style>
