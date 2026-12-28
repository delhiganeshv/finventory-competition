<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import { LogIn } from '@lucide/vue'
import { ApiError, apiRequest } from '../../api/client'
import { useAuthStore } from '../../stores/auth'
import TryFinventory from '../demo/TryFinventory.vue'
import UiIcon from '../../components/ui/UiIcon.vue'
import UiLoadingState from '../../components/ui/UiLoadingState.vue'
import UiErrorState from '../../components/ui/UiErrorState.vue'

const auth = useAuthStore()
const demoEnabled = import.meta.env.VITE_PUBLIC_DEMO !== 'false'
const demoOpen = ref(demoEnabled && window.location.hash === '#try')
function showDemo() {
  demoOpen.value = true
  window.location.hash = 'try'
}
function closeDemo() {
  demoOpen.value = false
  window.history.replaceState(null, '', window.location.pathname + window.location.search)
}
function syncDemo() {
  demoOpen.value = demoEnabled && window.location.hash === '#try'
}
type Method = 'local' | 'judge' | 'google' | 'unavailable'
const method = ref<Method | null>(null)
const methodError = ref(false)
const username = ref('demo-one')
const password = ref('')
const submitting = ref(false)
const loginError = ref('')
const controller = new AbortController()

async function loadMethod() {
  methodError.value = false
  try {
    const result = await apiRequest<{ method: Method }>('/auth/method', { signal: controller.signal, cache: 'no-store' })
    if (!['local', 'judge', 'google', 'unavailable'].includes(result.method)) throw new Error('Unknown sign-in method.')
    method.value = result.method
  } catch {
    if (!controller.signal.aborted) methodError.value = true
  }
}

async function signIn() {
  submitting.value = true
  loginError.value = ''
  try {
    if (method.value === 'judge') {
      await auth.judgeLogin(password.value)
    } else if (method.value === 'local') {
      await auth.login(username.value, password.value)
    }
  } catch (error) {
    loginError.value = error instanceof ApiError && error.problem.status === 401
      ? 'The sign-in details were incorrect.'
      : 'Unable to sign in. Please try again.'
  } finally {
    password.value = ''
    submitting.value = false
  }
}

onMounted(() => {
  window.addEventListener('hashchange', syncDemo)
  loadMethod()
})
onUnmounted(() => {
  controller.abort()
  window.removeEventListener('hashchange', syncDemo)
})
</script>

<template>
  <TryFinventory v-if="demoOpen" @close="closeDemo" />
  <section v-else class="card login-card">
    <div class="text-primary small fw-medium mb-2">Personal Finance Workspace</div>
    <h1>Calm clarity for every rupee you manage.</h1>
    <p class="text-body-secondary mb-4">Track bank accounts, UPI wallets, credit cards, budgets, goals and investments in one private ledger.</p>
    <p v-if="auth.expired" role="alert" class="alert alert-warning">Your session expired. Sign in again to continue.</p>
    <UiErrorState v-if="methodError" title="Sign-in is unavailable" description="Unable to contact the server."
      retryable @retry="loadMethod" />
    <UiLoadingState v-else-if="!method" message="Loading sign-in options…" />
    <p v-else-if="method !== 'local' && method !== 'judge'" role="status">Sign-in is temporarily unavailable.</p>
    <form v-else @submit.prevent="signIn" class="d-grid gap-3">
      <div v-if="method === 'judge'">
        <h2 class="h6 mb-1">Judge sign-in</h2>
        <p class="small text-body-secondary mb-0">Use the private competition password. Enter synthetic financial data only.</p>
      </div>
      <div v-else>
        <h2 class="h6 mb-1">Development sign-in</h2>
        <p class="small text-body-secondary mb-0">Use one of the two configured local demo identities.</p>
      </div>
      <div v-if="method === 'local'">
        <label for="identity" class="form-label">Demo identity</label>
        <select id="identity" v-model="username" class="form-select" autocomplete="username" :disabled="submitting">
          <option value="demo-one">Demo One</option>
          <option value="demo-two">Demo Two</option>
        </select>
      </div>
      <div>
        <label for="password" class="form-label">Password</label>
        <input id="password" v-model="password" type="password" autocomplete="current-password" required class="form-control" :disabled="submitting" />
      </div>
      <p v-if="loginError" role="alert" class="alert alert-danger mb-0">{{ loginError }}</p>
      <button class="btn btn-primary d-flex align-items-center justify-content-center gap-2" :disabled="submitting" type="submit">
        <UiIcon :icon="LogIn" /> {{ submitting ? 'Signing in…' : 'Sign in' }}
      </button>
    </form>
    <button v-if="demoEnabled" class="btn btn-outline-primary mt-3" @click="showDemo">Try Finventory</button>
    <p class="small text-body-secondary mt-3 mb-0">Your session is managed securely by Finventory.</p>
  </section>
</template>

<style scoped>
.login-card { padding: 1.5rem; }
h1 { font-size: clamp(1.75rem, 4vw, 2.25rem); line-height: 1.2; margin-bottom: .75rem; font-weight: 700; }
</style>
