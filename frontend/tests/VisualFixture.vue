<script setup lang="ts">
import { ref } from 'vue'
import { useAppearance } from '../src/composables/useAppearance'
import UiDialog from '../src/components/ui/UiDialog.vue'
import UiLoadingState from '../src/components/ui/UiLoadingState.vue'
import UiErrorState from '../src/components/ui/UiErrorState.vue'
import UiEmptyState from '../src/components/ui/UiEmptyState.vue'
import UiCurrencyAmount from '../src/components/ui/UiCurrencyAmount.vue'
const { appearance, accent, setAppearance, setAccent } = useAppearance()
const open = ref(false)
</script>

<template>
  <main class="container py-4">
    <h1>Design foundation test fixture</h1>
    <div class="row g-3">
      <section class="col-md-6">
        <div class="card h-100"><div class="card-body">
          <h2>Appearance</h2>
          <label for="appearance" class="form-label">Appearance</label>
          <select id="appearance" class="form-select mb-3" :value="appearance"
            @change="setAppearance(($event.target as HTMLSelectElement).value as typeof appearance)">
            <option>system</option><option>light</option><option>dark</option>
          </select>
          <label for="accent" class="form-label">Accent</label>
          <input id="accent" class="form-control form-control-color mb-3" type="color" :value="accent ?? '#005151'"
            @input="setAccent(($event.target as HTMLInputElement).value)">
          <button class="btn btn-outline-primary" @click="setAccent(null)">Reset accent</button>
          <div class="form-check mt-3"><input id="checked" class="form-check-input" type="checkbox" checked><label for="checked">Checked</label></div>
        </div></div>
      </section>
      <section class="col-md-6">
        <div class="card h-100"><div class="card-body">
          <h2>Financial presentation</h2>
          <UiCurrencyAmount class="financial-kpi d-block mb-3" amount="1245680.50" />
          <p><UiCurrencyAmount class="text-success" amount="1000" signed /> · <UiCurrencyAmount class="text-danger" amount="-1000" signed /></p>
          <label for="amount" class="form-label">Amount</label>
          <input id="amount" class="form-control mb-3" inputmode="decimal" value="1000.00">
          <div class="d-flex flex-wrap gap-2">
            <button class="btn btn-primary" @click="open = true">Open dialog</button>
            <a href="#amount" class="btn btn-outline-primary">Button link</a>
            <button class="btn btn-sm btn-secondary">Small</button>
          </div>
        </div></div>
      </section>
      <section class="col-md-6"><div class="card"><UiEmptyState title="No records" description="Start by adding a record." /></div></section>
      <section class="col-md-6"><UiErrorState title="Unable to load" description="Check your connection." retryable /><UiLoadingState /></section>
    </div>
    <UiDialog v-model="open" title="Confirm action">
      <p>Test keyboard focus and Escape.</p>
      <template #footer><button class="btn btn-primary" @click="open = false">Confirm</button></template>
    </UiDialog>
  </main>
</template>
