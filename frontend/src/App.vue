<script setup lang="ts">
import { watch } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { sessionRedirect } from './router'
import { useAuthStore } from './stores/auth'
import { usePreferencesStore } from './stores/preferences'
import AuthLayout from './layouts/AuthLayout.vue'
import UiLoadingState from './components/ui/UiLoadingState.vue'
import UiErrorState from './components/ui/UiErrorState.vue'

const auth = useAuthStore()
const preferences = usePreferencesStore()
const router = useRouter()
const route = useRoute()

watch(() => auth.status, () => {
  if (!route.matched.length) return
  const redirect = sessionRedirect(route, auth, preferences)
  if (redirect) void router.replace(redirect)
})
</script>

<template>
  <AuthLayout v-if="auth.status === 'loading' || auth.status === 'error'">
    <section class="card p-4">
      <UiLoadingState v-if="auth.status === 'loading'" message="Checking your session…" />
      <UiErrorState v-else title="Unable to check your session" description="Check your connection and try again."
        retryable @retry="auth.restore()" />
    </section>
  </AuthLayout>
  <RouterView v-else-if="(auth.status === 'authenticated' && route.meta.requiresAuth &&
    (route.name === 'onboarding' || preferences.current?.onboardingCompleted)) ||
    (auth.status === 'unauthenticated' && route.meta.guestOnly)" />
</template>
