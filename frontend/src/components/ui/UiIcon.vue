<script setup lang="ts">
import type { Component } from 'vue'

defineProps<{ icon: Component; size?: number; label?: string }>()
</script>

<template>
  <component :is="icon" :size="size ?? 20" :aria-hidden="label ? undefined : true"
    :aria-label="label" :role="label ? 'img' : undefined" focusable="false" />
</template>
