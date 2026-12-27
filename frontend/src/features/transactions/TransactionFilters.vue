<script setup lang="ts">
import { computed, onUnmounted, ref, watch } from 'vue'
import { Search, SlidersHorizontal } from '@lucide/vue'
import UiIcon from '../../components/ui/UiIcon.vue'
import { accounts, type Account } from '../accounts/accounts'
import { categories, type Category } from '../categories/categories'
import { labels, statuses, tags, type Tag } from './transactions'

const { revision } = defineProps<{ revision: number }>()
const emit = defineEmits<{ change: [query: string] }>()
const search = ref('')
const term = ref('')
const sort = ref('date')
const direction = ref('desc')
const from = ref('')
const to = ref('')
const accountId = ref<number[]>([])
const categoryId = ref<number[]>([])
const tagId = ref<number[]>([])
const type = ref<string[]>([])
const status = ref<string[]>([])
const accountOptions = ref<Account[]>([])
const categoryOptions = ref<Category[]>([])
const tagOptions = ref<Tag[]>([])
const expanded = ref(false)
const choices = (names: Record<string, string>) => Object.entries(names).map(([id, name]) => ({ id, name }))
const groups = computed(() => [
  { title: 'Accounts', values: accountId, items: accountOptions.value.map(a => ({
    id: a.id, name: a.name + ' · ' + a.currency + (a.archived ? ' (archived)' : ''),
  })) },
  { title: 'Categories', values: categoryId, items: categoryOptions.value.map(c => ({
    id: c.id, name: (c.parentName ? c.parentName + ' / ' : '') + c.name + ' · ' + labels[c.type] + (c.archived ? ' (archived)' : ''),
  })) },
  { title: 'Types', values: type, items: choices(labels) },
  { title: 'Statuses', values: status, items: choices(statuses) },
  { title: 'Tags', values: tagId, items: tagOptions.value },
])
const loaded = ref(false)
const loading = ref(false)
const failed = ref(false)
const lifetime = new AbortController()
const { signal } = lifetime

async function allAccounts(archived: boolean) {
  const result: Account[] = []
  for (let page = 0; ; page++) {
    const list = await accounts.list(archived, page, signal)
    result.push(...list.items)
    if (!list.items.length || result.length >= list.totalElements) return result
  }
}

async function load() {
  if (loaded.value || loading.value) return
  failed.value = false
  loading.value = true
  try {
    const [active, archived, costs, income, oldCosts, oldIncome, list] = await Promise.all([
      allAccounts(false), allAccounts(true), categories.list('EXPENSE', false, signal), categories.list('INCOME', false, signal),
      categories.list('EXPENSE', true, signal), categories.list('INCOME', true, signal), tags.list(signal),
    ])
    if (signal.aborted) return
    accountOptions.value = [...active, ...archived]
    categoryOptions.value = [...costs, ...income, ...oldCosts, ...oldIncome]
    tagOptions.value = list
    tagId.value = tagId.value.filter(id => list.some(tag => tag.id === id))
    loaded.value = true
  } catch {
    if (!signal.aborted) failed.value = true
  } finally {
    loading.value = false
  }
}
watch(() => revision, () => {
  if (loaded.value) {
    loaded.value = false
    load()
  }
})

function toggle() {
  expanded.value = !expanded.value
  if (expanded.value) load()
}

let timer: ReturnType<typeof setTimeout>
watch(search, value => {
  clearTimeout(timer)
  timer = setTimeout(() => { term.value = value.trim() }, 300)
})
onUnmounted(() => {
  clearTimeout(timer)
  lifetime.abort()
})
const invalid = computed(() => !!from.value && !!to.value && from.value > to.value)
const query = computed(() => {
  const params = new URLSearchParams()
  if (term.value) params.set('search', term.value)
  if (from.value) params.set('from', from.value)
  if (to.value) params.set('to', to.value)
  if (sort.value !== 'date') params.set('sort', sort.value)
  if (direction.value !== 'desc') params.set('direction', direction.value)
  for (const [key, values] of Object.entries({ accountId: accountId.value, categoryId: categoryId.value,
    tagId: tagId.value, type: type.value, status: status.value })) {
    for (const value of values) params.append(key, String(value))
  }
  return params.toString()
})
watch(query, value => { if (!invalid.value) emit('change', value) })

function clear() {
  search.value = term.value = from.value = to.value = ''
  sort.value = 'date'
  direction.value = 'desc'
  accountId.value = []
  categoryId.value = []
  tagId.value = []
  type.value = []
  status.value = []
}
</script>

<template>
  <div class="mb-3">
    <div class="d-flex gap-2 flex-wrap align-items-center">
      <label class="position-relative flex-grow-1 search">
        <UiIcon :icon="Search" class="position-absolute top-50 translate-middle-y ms-2 text-body-secondary" :size="18" />
        <input v-model="search" class="form-control ps-5" type="search" spellcheck="false" autocomplete="off" maxlength="1000"
          aria-label="Search transactions" placeholder="Search title or notes" />
      </label>
      <button class="btn rounded-pill d-flex gap-1 align-items-center" :class="expanded ? 'btn-primary' : 'btn-outline-primary'"
        :aria-expanded="expanded" aria-controls="history-options" @click="toggle">
        <UiIcon :icon="SlidersHorizontal" :size="16" /> Filters &amp; sort
      </button>
      <button v-if="query || search" class="btn btn-link" @click="clear">Clear filters</button>
    </div>
    <p v-if="!expanded && invalid" class="text-danger mt-2 mb-0" role="alert">
      Correct the date range in filters or clear filters to update results.
    </p>
    <div v-if="expanded" id="history-options" class="card p-3 mt-2">
      <div class="options">
        <label>From<input v-model="from" type="date" class="form-control" :max="to || undefined" /></label>
        <label>Through<input v-model="to" type="date" class="form-control" :min="from || undefined" /></label>
        <label>Sort by
          <select v-model="sort" class="form-select">
            <option value="date">Transaction date</option>
            <option value="amount">Amount</option>
            <option value="createdAt">Creation date</option>
          </select>
        </label>
        <label>Direction
          <select v-model="direction" class="form-select">
            <option value="desc">Descending</option><option value="asc">Ascending</option>
          </select>
        </label>
      </div>
      <p v-if="invalid" class="text-danger mt-2 mb-0" role="alert">Choose an end date on or after the start date.</p>
      <div v-if="loading" class="mt-2" role="status">Loading choices…</div>
      <div v-else-if="failed" role="alert">Could not load choices. <button class="btn btn-link" @click="load">Retry</button></div>
      <div v-else-if="loaded" class="options mt-3">
        <fieldset v-for="group in groups" :key="group.title">
          <legend class="fs-6 fw-semibold">{{ group.title }}</legend>
          <div class="choices">
            <label v-for="item in group.items" :key="item.id" class="d-flex align-items-start gap-2 py-1 text-break">
              <input v-model="group.values.value" class="form-check-input flex-shrink-0" type="checkbox" :value="item.id" />
              {{ item.name }}
            </label>
            <small v-if="!group.items.length">No {{ group.title.toLowerCase() }} yet</small>
          </div>
        </fieldset>
      </div>
    </div>
  </div>
</template>

<style scoped>
.search { flex-basis: 15rem; }
.options { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 11rem), 1fr)); gap: 1rem; }
label, fieldset, input { min-width: 0; }
input[type=date] { appearance: none; }
.choices { max-height: 11rem; overflow-y: auto; }
</style>
