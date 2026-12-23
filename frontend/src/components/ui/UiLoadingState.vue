<script setup lang="ts">
defineProps<{ message?: string }>()
</script>

<template>
  <div role="status" class="d-flex align-items-center justify-content-center gap-2 py-4">
    <span class="spinner-border spinner-border-sm text-primary" aria-hidden="true" />
    <span>{{ message ?? 'Loading…' }}</span>
  </div>
</template>
