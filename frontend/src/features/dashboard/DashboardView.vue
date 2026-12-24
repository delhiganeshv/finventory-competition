<script setup lang="ts">
import { useAuthStore } from '../../stores/auth'
import UiEmptyState from '../../components/ui/UiEmptyState.vue'
const auth = useAuthStore()
</script>

<template>
  <section aria-labelledby="welcome-heading">
    <h1 id="welcome-heading" class="mb-2">Welcome, {{ auth.user?.displayName }}</h1>
    <p class="text-body-secondary mb-4">Your personal finance workspace</p>
    <div class="card p-3">
      <UiEmptyState title="Your dashboard is ready" description="Financial summaries and activity will appear as each feature becomes available." />
    </div>
  </section>
</template>
