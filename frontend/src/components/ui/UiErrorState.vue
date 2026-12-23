<script setup lang="ts">
import { AlertCircle } from '@lucide/vue'
import UiIcon from './UiIcon.vue'

defineProps<{ title: string; description?: string; retryable?: boolean }>()
defineEmits<{ retry: [] }>()
</script>

<template>
  <div class="alert alert-danger" role="alert">
    <h2 class="h6 d-flex align-items-center gap-2">
      <UiIcon :icon="AlertCircle" /> {{ title }}
    </h2>
    <p v-if="description">{{ description }}</p>
    <button v-if="retryable" type="button" class="btn btn-outline-danger" @click="$emit('retry')">
      Try again
    </button>
  </div>
</template>
