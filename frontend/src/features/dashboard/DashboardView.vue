<script setup lang="ts">
import UiCurrencyAmount from '../../components/ui/UiCurrencyAmount.vue'
import UiEmptyState from '../../components/ui/UiEmptyState.vue'
import { formatBusinessDate } from '../../utils/formatters'
import DashboardCharts from './DashboardCharts.vue'
import DashboardActivity from './DashboardActivity.vue'
import PeriodView from './PeriodView.vue'
import type { Dashboard } from './dashboard'
</script>

<template>
  <!-- @vue-generic {Dashboard} -->
  <PeriodView v-slot="{ data, money }" resource="dashboard" title="Dashboard">
    <div class="summary">
      <section class="card p-3 position-card">
        <h2 class="h6">Current net worth · {{ data.currency }}</h2>
        <strong class="financial-kpi my-auto">{{ money(data.netWorth) }}</strong>
        <div class="d-flex flex-wrap gap-2 small mt-2">
          <span>Assets <strong>{{ money(data.assets) }}</strong></span>
          <span>Liabilities <strong>{{ money(data.liabilities) }}</strong></span>
        </div>
      </section>
      <section class="card p-3 report">
        <h2 class="h6 mb-3">{{ formatBusinessDate(data.from) }} – {{ formatBusinessDate(data.to) }}</h2>
        <div class="metrics">
          <div>Income<strong class="text-success">{{ money(data.income) }}</strong></div>
          <div>Net expenses<strong :class="data.netExpenses.startsWith('-') ? 'text-success' : 'text-danger'">
            {{ money(data.netExpenses) }}</strong></div>
          <div>Net Income<strong>{{ money(data.netIncome) }}</strong></div>
        </div>
        <small class="mt-2 text-body-secondary">Gross expenses {{ money(data.grossExpenses) }} · Refunds {{ money(data.refunds) }}</small>
      </section>
    </div>
    <div class="widgets mt-3">
      <DashboardCharts :data="data" />
      <DashboardActivity :entries="data.recent" :currency="data.currency" />
      <DashboardActivity :entries="data.outstanding" :currency="data.currency" outstanding />
    </div>
    <section class="card p-3 mt-3">
      <div class="d-flex justify-content-between align-items-center mb-2">
        <h2 class="h6 mb-0">Accounts today</h2>
        <RouterLink :to="{ name: 'accounts' }">Accounts</RouterLink>
      </div>
      <UiEmptyState v-if="!data.accounts.length" :title="'No accounts in ' + data.currency">
        <RouterLink class="btn btn-primary" to="/accounts">Manage accounts</RouterLink>
      </UiEmptyState>
      <RouterLink v-for="item in data.accounts" :key="item.id" class="balance"
        :to="{ name: 'accounts', params: { id: item.id }, query: { archived: item.archived ? 'true' : undefined } }">
        <strong>{{ item.name }} <small v-if="item.archived">(archived)</small></strong>
        <span>Actual <UiCurrencyAmount :amount="item.balance" :currency="data.currency" /></span>
        <span class="text-body-secondary">Projected <UiCurrencyAmount :amount="item.projectedBalance" :currency="data.currency" /></span>
      </RouterLink>
    </section>
  </PeriodView>
</template>

<style scoped>
.summary, .widgets, .metrics, .balance { display: grid; gap: 1rem; }
.summary, .widgets { grid-template-columns: minmax(0, 1fr); }
.metrics { grid-template-columns: repeat(2, minmax(0, 1fr)); font-size: var(--app-font-body-md); }
.metrics strong { display: block; font-size: 1.1rem; }
.metrics > :last-child { grid-column: 1 / -1; }
.balance { padding: .75rem 0; gap: .25rem; color: inherit; border-top: 1px solid var(--app-outline-variant); text-decoration: none; }
.balance:hover strong { text-decoration: underline; }
@media (min-width: 768px) {
  .metrics, .balance { grid-template-columns: repeat(3, minmax(0, 1fr)); }
  .metrics > :last-child { grid-column: auto; }
  .metrics strong { font-size: 1.25rem; }
  .balance span { text-align: end; }
}
@media (min-width: 1100px) {
  .summary { grid-template-columns: minmax(0, 4fr) minmax(0, 7fr); }
  .widgets { grid-template-columns: minmax(0, 7fr) minmax(0, 5fr); }
}
</style>
