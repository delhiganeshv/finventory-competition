<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Plus } from '@lucide/vue'
import UiIcon from '../../components/ui/UiIcon.vue'
import UiCurrencyAmount from '../../components/ui/UiCurrencyAmount.vue'
import UiToast from '../../components/ui/UiToast.vue'
import UiEmptyState from '../../components/ui/UiEmptyState.vue'
import UiLoadingState from '../../components/ui/UiLoadingState.vue'
import UiErrorState from '../../components/ui/UiErrorState.vue'
import AccountDetails from './AccountDetails.vue'
import AccountDialog from './AccountDialog.vue'
import { accounts, types, defaultIcon, icons, positionLabel, type Account, type Overview } from './accounts'

const route = useRoute()
const router = useRouter()
const overview = ref<Overview>()
const selected = ref<Account>()
const archived = computed(() => route.query.archived === 'true')
const page = computed(() => {
  const raw = String(route.query.page ?? '')
  return /^\d{1,8}$/.test(raw) ? Number(raw) : 0
})
const dialog = ref<'create' | 'edit' | 'correct' | 'archive' | 'restore'>()
const loading = ref(true)
const failed = ref(false)
const message = ref('')
const groups = computed(() => Object.entries(types).map(([type, label]) => ({
  label, items: overview.value?.items.filter(item => item.type === type) ?? [],
})).filter(group => group.items.length))

function link(id?: number, archive = archived.value, index = page.value) {
  return { name: 'accounts', params: { id: id ?? '' },
    query: { archived: archive ? 'true' : undefined, page: index ? String(index) : undefined } }
}

let generation = 0
async function refresh() {
  const request = ++generation
  const id = String(route.params.id ?? '')
  dialog.value = undefined
  selected.value = undefined
  failed.value = false
  loading.value = true
  try {
    const [list, detail] = await Promise.all([accounts.list(archived.value, page.value), id ? accounts.get(id) : undefined])
    if (request !== generation) return
    if (page.value && !list.items.length) {
      await router.replace(link(detail?.id, archived.value, 0))
      return
    }
    overview.value = list
    selected.value = detail ?? list.items[0]
    if (detail) {
      await nextTick()
      document.getElementById('account-heading')?.focus()
    }
  } catch {
    if (request === generation) failed.value = true
  } finally {
    if (request === generation) loading.value = false
  }
}

async function saved(result: Account) {
  if (!dialog.value) return
  message.value = ({ create: 'Account created', edit: 'Account updated', correct: 'Opening balance corrected',
    archive: 'Account archived', restore: 'Account restored' })[dialog.value]
  dialog.value = undefined
  const target = link(result.id, result.archived, result.archived === archived.value && result.id === selected.value?.id ? page.value : 0)
  if (router.resolve(target).fullPath === route.fullPath) await refresh()
  else await router.replace(target)
}

watch(() => route.fullPath, refresh, { immediate: true })
</script>

<template>
  <div class="accounts" :class="{ detail: route.params.id }">
    <div class="d-flex align-items-center justify-content-between gap-2 mb-3">
      <h1 class="mb-0">Accounts</h1>
      <button class="btn btn-primary d-flex align-items-center gap-1" :disabled="loading" @click="dialog = 'create'">
        <UiIcon :icon="Plus" /> Create account
      </button>
    </div>
    <UiToast v-if="message" :message="message" class="mb-3 mw-100" @dismiss="message = ''" />
    <RouterLink v-if="failed && route.params.id" to="/accounts">Return to accounts</RouterLink>
    <div class="workspace" :class="{ 'has-selection': selected && !loading && !failed }">
      <section class="overview" aria-label="Accounts overview">
        <div v-if="overview?.totals.length" class="card p-3 mb-3">
          <h2 class="small text-body-secondary mb-1">Net position including archived accounts</h2>
          <div class="d-flex flex-wrap gap-2 column-gap-4">
            <UiCurrencyAmount v-for="total in overview.totals" :key="total.currency" class="h1 mb-0"
              :amount="total.balance" :currency="total.currency" />
          </div>
        </div>
        <nav class="d-flex gap-2 mb-3" aria-label="Account status">
          <RouterLink v-for="state in [false, true]" :key="String(state)" :to="link(undefined, state, 0)"
            class="btn d-flex align-items-center" :class="archived === state ? 'btn-primary' : 'btn-outline-primary'"
            :aria-current="archived === state ? 'true' : undefined">{{ state ? 'Archived' : 'Active' }}</RouterLink>
        </nav>
        <UiLoadingState v-if="loading" message="Loading accounts…" />
        <UiErrorState v-else-if="failed" title="Could not load accounts" retryable @retry="refresh" />
        <UiEmptyState v-else-if="!groups.length" class="accounts-empty" :title="archived ? 'No archived accounts' : 'No active accounts'"
          :description="archived ? undefined : 'Create an account to start tracking your balances.'" />
        <div v-else class="groups">
          <section v-for="group in groups" :key="group.label" :class="{ wide: group.items.length > 1 }">
            <h2 class="h6 mb-2">{{ group.label }}</h2>
            <div class="tiles">
              <RouterLink v-for="item in group.items" :key="item.id" :to="link(item.id)" class="card account"
                :aria-current="selected?.id === item.id ? 'true' : undefined">
                <span class="d-flex gap-2 align-items-center">
                  <span class="symbol" :style="{ borderColor: item.color ?? 'transparent' }">
                    <UiIcon :icon="icons[item.icon ?? defaultIcon[item.type]]" />
                  </span>
                  <span class="fw-semibold">{{ item.name }}</span>
                </span>
                <span class="text-end">
                  <small v-if="item.type === 'CREDIT_CARD'" class="d-block">{{ positionLabel(item) }}</small>
                  <UiCurrencyAmount class="h2 mb-0" :class="{ 'text-danger': item.balance.startsWith('-') }"
                    :amount="item.type === 'CREDIT_CARD' ? item.balance.replace(/^-/, '') : item.balance" :currency="item.currency" />
                  <small v-if="item.projectedBalance && item.projectedBalance !== item.balance" class="d-block text-body-secondary">
                    Projected position <UiCurrencyAmount :currency="item.currency" :amount="item.projectedBalance" signed />
                  </small>
                </span>
              </RouterLink>
            </div>
          </section>
        </div>
        <nav v-if="!loading && !failed && overview && overview.totalElements > overview.size" aria-label="Account pages" class="d-flex align-items-center justify-content-between">
          <RouterLink v-if="page" :to="link(undefined, archived, page - 1)" class="btn btn-outline-primary">Previous</RouterLink>
          <span>Page {{ page + 1 }}</span>
          <RouterLink v-if="(page + 1) * overview.size < overview.totalElements"
            :to="link(undefined, archived, page + 1)" class="btn btn-outline-primary">Next</RouterLink>
        </nav>
      </section>
      <AccountDetails v-if="selected && !loading && !failed" class="details" :key="selected.id" :account="selected"
        @action="dialog = $event" @back="router.push(link())" />
    </div>
    <AccountDialog v-if="dialog" :mode="dialog" :account="dialog === 'create' ? undefined : selected"
      @close="dialog = undefined" @saved="saved" @reload="refresh" />
  </div>
</template>

<style scoped lang="scss">
.workspace { display: grid; gap: var(--app-space-xl); align-items: start; }
.accounts-empty { width: 100%; }
.workspace > *, .groups > * { min-width: 0; }
.groups { display: grid; gap: 1rem; margin-bottom: 1rem; }
.account {
  display: flex; flex-flow: row wrap; align-items: center; justify-content: space-between;
  padding: .875rem; gap: .5rem; text-decoration: none; color: var(--bs-body-color);
  &:hover { background: var(--app-surface-container-low); }
  .h2 { font-size: 1.125rem; }
}
.symbol {
  display: grid; place-items: center; width: 36px; height: 36px; flex: none; border-bottom: 4px solid;
  border-radius: var(--app-radius-sm); color: var(--app-accent); background: var(--app-surface-container);
}
@media (max-width: 767px) {
  .account:not(:only-child) {
    &:not(:last-child) { border-bottom: 0; border-bottom-left-radius: 0; border-bottom-right-radius: 0; }
    &:not(:first-child) { border-top-left-radius: 0; border-top-right-radius: 0; }
  }
}
@media (min-width: 768px) {
  .groups, .wide .tiles { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .wide { grid-column: 1 / -1; }
  .tiles { height: calc(100% - 1.75rem); gap: .75rem; }
  .tiles > :only-child { height: 100%; }
  .account { align-items: flex-start; flex-direction: column; justify-content: space-between; padding: 1rem; }
  .account > span { max-width: 100%; }
  .account .text-end { text-align: start !important; }
}
@media (max-width: 1199px) {
  .detail .overview, .accounts:not(.detail) .details { display: none; }
}
@media (min-width: 1200px) {
  .workspace.has-selection { grid-template-columns: minmax(0, 1.4fr) minmax(23rem, 1fr); }
  .account[aria-current=true] { border-color: var(--app-accent); box-shadow: inset 0 0 0 1px var(--app-accent); }
}
</style>
