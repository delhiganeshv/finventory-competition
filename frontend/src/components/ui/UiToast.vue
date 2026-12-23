<script setup lang="ts">
defineProps<{ message: string; error?: boolean }>()
defineEmits<{ dismiss: [] }>()
</script>

<template>
  <div class="toast show" :role="error ? 'alert' : 'status'" aria-atomic="true">
    <div class="d-flex align-items-center">
      <div class="toast-body">{{ message }}</div>
      <button type="button" class="btn-close me-2 ms-auto" aria-label="Dismiss notification"
        @click="$emit('dismiss')" />
    </div>
  </div>
</template>
