<script setup lang="ts">
import { computed } from 'vue'
import { formatCurrency } from '../../utils/formatters'

const props = defineProps<{
  amount: string | number | bigint
  currency?: string
  signed?: boolean
}>()
const formatted = computed(() => formatCurrency(props.amount, props.currency, {
  signDisplay: props.signed ? 'exceptZero' : 'auto',
}))
</script>

<template>
  <span class="numeric">{{ formatted }}</span>
</template>
