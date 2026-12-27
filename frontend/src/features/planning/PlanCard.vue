<script setup lang="ts">
import { computed } from 'vue'
import { formatCurrency } from '../../utils/formatters'
import type { Budget, Goal } from './planning'

const { plan } = defineProps<{ plan: Budget | Goal }>()
const money = (value: string) => formatCurrency(value, plan.currency)
const over = computed(() => 'overspent' in plan && plan.overspent !== '0')
const complete = computed(() => 'completed' in plan && plan.completed)
</script>

<template>
  <section class="card p-3 d-flex flex-column gap-3">
    <header class="d-flex gap-2 align-items-start flex-wrap">
      <h2 class="h5 me-auto mb-0">{{ 'name' in plan ? plan.name : plan.categoryName ?? 'Overall spending' }}</h2>
      <span v-if="'archived' in plan && plan.archived" class="badge text-bg-secondary">Archived</span>
      <span v-if="complete" class="badge text-bg-success">Completed</span>
      <span v-if="over" class="badge text-bg-danger">Over budget</span>
      <slot name="menu" />
    </header>
    <slot />
    <div>
      <div class="d-flex align-items-baseline flex-wrap gap-2 mb-2">
        <strong class="h3 mb-0 numeric">{{ money('saved' in plan ? plan.saved : plan.utilized) }}</strong>
        <span class="text-body-secondary me-auto">{{ 'saved' in plan ? 'saved' : 'used' }}</span>
        <strong class="numeric" :class="{ 'text-danger': over }">{{ plan.percentage }}%</strong>
      </div>
      <progress :class="{ over }" :value="Math.min(100, Math.max(0, Number(plan.percentage)))" max="100"
        :aria-label="'saved' in plan ? 'Target progress' : 'Budget usage'" :aria-valuetext="plan.percentage + '%'" />
    </div>
    <div class="d-flex flex-wrap justify-content-between gap-2">
      <span>{{ 'target' in plan ? 'Target' : 'Allocated' }}
        <strong class="d-block numeric">{{ money('target' in plan ? plan.target : plan.amount) }}</strong>
      </span>
      <span v-if="'overspent' in plan && over" class="text-danger">Overspent
        <strong class="d-block numeric">{{ money(plan.overspent) }}</strong>
      </span>
      <span>{{ 'target' in plan ? 'Left to save' : 'Remaining' }} <strong class="d-block numeric">{{ money(plan.remaining) }}</strong></span>
    </div>
    <div class="mt-auto d-flex gap-2 flex-wrap"><slot name="actions" /></div>
  </section>
</template>

<style scoped>
.card { overflow-wrap: anywhere; min-width: 0; }
progress { display: block; width: 100%; height: .6rem; accent-color: var(--bs-primary); }
.over { accent-color: var(--bs-danger); }
</style>
