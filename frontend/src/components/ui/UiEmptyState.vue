<script setup lang="ts">
import { Inbox } from '@lucide/vue'
import UiIcon from './UiIcon.vue'

defineProps<{ title: string; description?: string }>()
</script>

<template>
  <section class="text-center py-4 px-3">
    <UiIcon :icon="Inbox" :size="32" class="text-body-secondary mb-2" />
    <h2 class="h5">{{ title }}</h2>
    <p v-if="description" class="text-body-secondary">{{ description }}</p>
    <slot />
  </section>
</template>
