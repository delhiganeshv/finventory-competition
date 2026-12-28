<script setup lang="ts">
import DataDownload from '../settings/DataDownload.vue'
import { formatBusinessDate } from '../../utils/formatters'
import UiEmptyState from '../../components/ui/UiEmptyState.vue'
import PeriodView from '../dashboard/PeriodView.vue'
import DashboardCharts from '../dashboard/DashboardCharts.vue'
import PlanCard from '../planning/PlanCard.vue'
import type { FinancialReport } from './reports'

const monthLabel = new Intl.DateTimeFormat('en-IN', { month: 'long', year: 'numeric', timeZone: 'UTC' })
</script>

<template>
  <!-- @vue-generic {FinancialReport} -->
  <PeriodView v-slot="{ data, money }" resource="reports" title="Reports">
    <p class="text-body-secondary">{{ formatBusinessDate(data.from) }} – {{ formatBusinessDate(data.to) }} · {{ data.currency }}</p>
    <DataDownload :path="`/data/reports.csv?period=CUSTOM&from=${data.from}&to=${data.to}&currency=${data.currency}`"
      label="Export report CSV" />
    <div class="metrics">
      <section class="card p-3">
        <h2 class="h6">Income</h2>
        <strong class="financial-kpi text-success">{{ money(data.income) }}</strong>
      </section>
      <section class="card p-3">
        <h2 class="h6">Net expenses</h2>
        <strong class="financial-kpi">{{ money(data.netExpenses) }}</strong>
        <small class="text-body-secondary">Gross {{ money(data.grossExpenses) }} ·
          Refunds {{ money(data.refunds) }}</small>
      </section>
      <section class="card p-3 cash-flow">
        <h2 class="h6">Net cash flow</h2>
        <strong class="financial-kpi" :class="{ 'text-danger': data.netCashFlow.startsWith('-') }">
          {{ money(data.netCashFlow) }}
        </strong>
      </section>
    </div>
    <UiEmptyState v-if="data.income === '0' && !data.categories.length" title="No posted income or expenses"
      description="Try another reporting period or currency." />
    <div class="charts my-3">
      <DashboardCharts :data="data" />
    </div>
    <section>
      <h2 class="h5">Budget performance</h2>
      <p class="small text-body-secondary">Each budget covers its full calendar month, including days outside a custom range.
        Overall spending includes all categories.</p>
      <UiEmptyState v-if="!data.budgets.length" title="No budgets for these months" />
      <div v-else class="limits">
        <PlanCard v-for="budget in data.budgets" :key="budget.id" :plan="budget">
          <strong class="small text-body-secondary">{{ monthLabel.format(new Date(budget.month + '-01T00:00:00Z')) }}</strong>
        </PlanCard>
      </div>
    </section>
  </PeriodView>
</template>

<style scoped>
.metrics, .charts, .limits { display: grid; gap: 1rem; grid-template-columns: minmax(0, 1fr); }
.cash-flow { background: var(--app-surface-container-high); }
.limits { grid-template-columns: repeat(auto-fit, minmax(min(100%, 19rem), 1fr)); }
@media (min-width: 768px) {
  .metrics { grid-template-columns: repeat(3, minmax(0, 1fr)); }
}
@media (min-width: 1100px) {
  .charts { grid-template-columns: minmax(0, 7fr) minmax(0, 5fr); }
}
</style>
