<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { Bell } from '@lucide/vue'
import { apiRequest } from '../../api/client'
import { formatBusinessDate } from '../../utils/formatters'
import UiDialog from '../ui/UiDialog.vue'
import UiIcon from '../ui/UiIcon.vue'
import UiLoadingState from '../ui/UiLoadingState.vue'
import UiErrorState from '../ui/UiErrorState.vue'

interface Notice {
  id: number
  kind: string
  entityId: number
  transactionId: number | null
  dueDate: string
  title: string
  message: string
  seen: boolean
}
interface Settings { leadDays: number; budgetPercent: number }
interface Inbox { settings: Settings; items: Notice[]; unread: number }

const router = useRouter()
const open = ref(false)
const inbox = ref<Inbox>()
const options = ref<Settings>()
const page = ref(0)
const busy = ref(false)
const error = ref(false)
const saved = ref(false)
const lifetime = new AbortController()
const { signal } = lifetime
let timer: number

async function update(action?: () => Promise<void>, target = page.value) {
  if (busy.value) return
  busy.value = true
  error.value = false
  saved.value = false
  try {
    if (action) await action()
    const result = await apiRequest<Inbox>(`/notifications?page=${target}`, { signal, cache: 'no-store' })
    if (signal.aborted) return
    inbox.value = result
    page.value = target
    options.value ??= { ...result.settings }
  } catch {
    if (!signal.aborted) error.value = true
  } finally { busy.value = false }
}
function check() {
  return update(() => apiRequest('/notifications/refresh', { method: 'POST', signal }), 0)
}
function mark(item: Notice, dismiss = false) {
  return update(() => dismiss
    ? apiRequest(`/notifications/${item.id}`, { method: 'DELETE', signal })
    : apiRequest(`/notifications/${item.id}/read`, { method: 'POST', signal }))
}
function readAll() {
  return update(() => apiRequest('/notifications/read-all', { method: 'POST', signal }))
}
async function configure() {
  await update(async () => {
    await apiRequest('/notifications/settings', { method: 'PUT', json: options.value, signal })
    await apiRequest('/notifications/refresh', { method: 'POST', signal })
  }, 0)
  saved.value = !error.value
}
async function visit(item: Notice) {
  if (!item.seen) await mark(item)
  if (error.value || signal.aborted) return
  open.value = false
  const id = item.entityId
  if (item.transactionId || item.kind === 'TRANSACTION') {
    await router.push({ path: '/transactions', query: { entry: item.transactionId ?? id } })
  } else if (item.kind === 'RULE') {
    await router.push({ path: '/transactions', query: { rule: id } })
  } else {
    const path = item.kind === 'GOAL' ? '/goals' : item.kind === 'DEBT' ? '/debts' : '/budgets'
    await router.push({ path, query: { focus: id, month: item.dueDate.slice(0, 7) } })
  }
}
onMounted(() => {
  update()
  timer = window.setInterval(() => { if (!open.value && !document.hidden) update(undefined, 0) }, 60000)
})
onUnmounted(() => { lifetime.abort(); clearInterval(timer) })
</script>

<template>
  <button type="button" class="btn btn-outline-primary position-relative d-grid place-items-center bell"
    :aria-label="`Notifications, ${inbox?.unread ?? 0} unread`" title="Notifications" @click="open = true; check()">
    <UiIcon :icon="Bell" />
    <span v-if="inbox?.unread" class="position-absolute top-0 end-0 badge rounded-pill bg-danger">{{ inbox.unread > 99 ? '99+' : inbox.unread }}</span>
  </button>
  <UiDialog v-model="open" title="Notifications">
    <div class="d-grid gap-3">
      <UiErrorState v-if="error" title="Could not update notifications" retryable @retry="check" />
      <UiLoadingState v-if="busy && !inbox" message="Checking reminders…" />
      <template v-if="inbox">
        <div class="d-flex flex-wrap gap-2 align-items-center">
          <strong class="me-auto" aria-live="polite">{{ inbox.unread }} unread</strong>
          <button class="btn btn-outline-primary" :disabled="busy || !inbox.unread" @click="readAll">Mark all as read</button>
        </div>
        <details v-if="options">
          <summary class="py-2 fw-semibold">Reminder settings</summary>
          <form class="d-grid gap-2 py-2" @submit.prevent="configure">
            <label>Days before a payment or deadline
              <input v-model.number="options.leadDays" class="form-control" type="number" min="0" max="90" required />
            </label>
            <label>Monthly budget used (%)
              <input v-model.number="options.budgetPercent" class="form-control" type="number" min="1" max="100" required />
            </label>
            <button class="btn btn-primary" :disabled="busy">Save settings</button>
            <small v-if="saved" role="status">Reminder settings saved.</small>
          </form>
        </details>
        <p v-if="!inbox.items.length" role="status">{{ page ? 'No more reminders.' : 'You’re caught up.' }}</p>
        <article v-for="item in inbox.items" :key="item.id" class="border-top pt-2">
          <button class="btn text-start p-0 w-100 text-break" :disabled="busy" @click="visit(item)">
            <span v-if="!item.seen" class="badge text-bg-primary me-2">New</span>
            <strong>{{ item.title }}</strong>
            <small class="d-block">{{ item.message }} · {{ formatBusinessDate(item.dueDate) }}</small>
          </button>
          <div class="d-flex flex-wrap gap-2 mt-2">
            <button v-if="!item.seen" class="btn btn-outline-primary" :disabled="busy" @click="mark(item)">Mark as read</button>
            <button class="btn btn-outline-secondary" :disabled="busy" @click="mark(item, true)">Dismiss</button>
          </div>
        </article>
        <nav v-if="page || inbox.items.length === 30" class="d-flex gap-2" aria-label="Notifications">
          <button v-if="page" class="btn btn-outline-primary" :disabled="busy" @click="update(undefined, page - 1)">Previous</button>
          <button v-if="inbox.items.length === 30" class="btn btn-outline-primary" :disabled="busy" @click="update(undefined, page + 1)">Next</button>
        </nav>
      </template>
    </div>
  </UiDialog>
</template>

<style scoped>
.bell { place-items: center; width: 44px; height: 44px; padding: 0; }
.bell .badge { transform: translate(25%, -15%); }
</style>
