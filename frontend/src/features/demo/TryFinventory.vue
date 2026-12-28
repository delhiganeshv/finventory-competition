<script setup lang="ts">
import { ref } from 'vue'
const emit = defineEmits<{ close: [] }>()
const sections = ['Dashboard', 'Accounts', 'Transactions', 'Budgets', 'Goals', 'Reports'] as const
const selected = ref<typeof sections[number]>('Dashboard')
const rows = [{ name: 'Salary', amount: 50000 }, { name: 'Rent', amount: -12000 }, { name: 'Groceries', amount: -3000 }]
const income = rows.reduce((sum, row) => sum + Math.max(row.amount, 0), 0)
const expenses = rows.reduce((sum, row) => sum + Math.max(-row.amount, 0), 0)
const money = (amount: number) => new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', maximumFractionDigits: 0 }).format(amount)
</script>
<template>
  <section class="card p-3 p-md-4">
    <p class="small text-body-secondary mb-1">Finventory · Sample workspace</p>
    <h1 class="h3">Explore Finventory</h1>
    <p class="text-body-secondary">Read-only fictional financial data.</p>
    <nav class="d-flex flex-wrap gap-2 mb-4" aria-label="Sample workspace">
      <button v-for="section in sections" :key="section" class="btn btn-sm"
        :class="selected === section ? 'btn-primary' : 'btn-outline-secondary'"
        :aria-current="selected === section ? 'page' : undefined" @click="selected = section">{{ section }}</button>
    </nav>
    <h2 class="h4">{{ selected }}</h2>
    <div v-if="selected === 'Dashboard' || selected === 'Reports'" class="row g-3">
      <div v-for="metric in [{ label: 'Income', value: income }, { label: 'Expenses', value: expenses }, { label: 'Net income', value: income - expenses }]"
        :key="metric.label" class="col-12 col-sm-4">
        <div class="card p-3"><span>{{ metric.label }}</span><strong class="fs-4">{{ money(metric.value) }}</strong></div>
      </div>
    </div>
    <ul v-else-if="selected === 'Accounts'" class="list-group">
      <li class="list-group-item">Everyday bank · {{ money(42000) }}</li>
      <li class="list-group-item">Cash wallet · {{ money(3000) }}</li>
    </ul>
    <ul v-else-if="selected === 'Transactions'" class="list-group">
      <li v-for="row in rows" :key="row.name" class="list-group-item">{{ row.name }} · {{ money(row.amount) }}</li>
    </ul>
    <div v-else-if="selected === 'Budgets'" class="card p-3">
      <strong>Food</strong><span>{{ money(3000) }} of {{ money(5000) }} spent</span>
      <progress value="3000" max="5000" aria-label="Food budget used"></progress>
    </div>
    <div v-else class="card p-3">
      <strong>Emergency fund</strong><span>{{ money(20000) }} of {{ money(60000) }} saved</span>
      <progress value="20000" max="60000" aria-label="Savings goal progress"></progress>
    </div>
    <button class="btn btn-outline-secondary mt-4 align-self-start" @click="emit('close')">Back to sign-in</button>
  </section>
</template>
