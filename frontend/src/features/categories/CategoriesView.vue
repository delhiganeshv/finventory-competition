<script setup lang="ts">
import { computed, onUnmounted, ref, watch } from 'vue'
import { Archive, ArchiveRestore, Pencil, Plus, Tag } from '@lucide/vue'
import UiIcon from '../../components/ui/UiIcon.vue'
import UiToast from '../../components/ui/UiToast.vue'
import UiEmptyState from '../../components/ui/UiEmptyState.vue'
import UiLoadingState from '../../components/ui/UiLoadingState.vue'
import UiErrorState from '../../components/ui/UiErrorState.vue'
import CategoryDialog from './CategoryDialog.vue'
import { categories, icons, types, type Category, type CategoryType, type Mode } from './categories'

const type = ref<CategoryType>('EXPENSE')
const archived = ref(false)
const active = ref<Category[]>([])
const items = ref<Category[]>([])
const loading = ref(false)
const failed = ref(false)
const message = ref('')
const dialog = ref<{ mode: Mode; current?: Category; parent?: Category }>()
const roots = computed(() => active.value.filter(c => c.parentId === null))
const groups = computed(() => {
  const children = new Map<number, Category[]>()
  for (const item of items.value) {
    if (item.parentId === null) continue
    const siblings = children.get(item.parentId) ?? []
    siblings.push(item)
    children.set(item.parentId, siblings)
  }
  // Archived children may have active parents. Retain their context without showing active rows.
  const groups = items.value.filter(c => c.parentId === null).map(root => {
    const rows = [root, ...(children.get(root.id) ?? [])]
    children.delete(root.id)
    return { id: root.id, label: '', rows }
  })
  for (const [id, rows] of children) groups.push({ id, label: rows[0]!.parentName ?? '', rows })
  return groups
})

let request: AbortController | undefined
async function refresh() {
  request?.abort()
  request = new AbortController()
  const { signal } = request
  loading.value = true
  failed.value = false
  dialog.value = undefined
  try {
    const [available, history] = await Promise.all([
      categories.list(type.value, false, signal),
      archived.value ? categories.list(type.value, true, signal) : [],
    ])
    if (signal.aborted) return
    active.value = available
    items.value = archived.value ? history : available
  } catch {
    if (!signal.aborted) failed.value = true
  } finally {
    if (!signal.aborted) loading.value = false
  }
}
watch([type, archived], () => { message.value = ''; refresh() }, { immediate: true })
onUnmounted(() => request?.abort())

function saved() {
  message.value = 'Category ' + ({ create: 'added', edit: 'updated', archive: 'archived', restore: 'restored' }[dialog.value!.mode]) + '.'
  refresh()
}
</script>

<template>
  <div>
    <div class="d-flex gap-2 flex-wrap align-items-center justify-content-between mb-3">
      <h1 class="mb-0">Categories</h1>
      <button v-if="!archived" class="btn btn-primary d-flex align-items-center gap-1" :disabled="loading || failed"
        @click="dialog = { mode: 'create' }"><UiIcon :icon="Plus" /> Add category</button>
    </div>
    <div class="d-flex gap-2 flex-wrap justify-content-between mb-3">
      <div class="btn-group" role="group" aria-label="Category type">
        <button v-for="(label, key) in types" :key="key" class="btn" :aria-pressed="type === key"
          :class="type === key ? 'btn-primary' : 'btn-outline-primary'" @click="type = key">{{ label }}</button>
      </div>
      <button class="btn btn-outline-primary d-flex gap-2 align-items-center" :aria-pressed="archived"
        @click="archived = !archived"><UiIcon :icon="Archive" /> Archived</button>
    </div>
    <UiToast v-if="message" class="mb-3 mw-100" :message="message" @dismiss="message = ''" />
    <UiLoadingState v-if="loading" message="Loading categories…" />
    <UiErrorState v-else-if="failed" title="Could not load categories" retryable @retry="refresh" />
    <UiEmptyState v-else-if="!items.length" :title="'No ' + (archived ? 'archived ' : '') + types[type].toLowerCase() + ' categories'"
      :description="archived ? undefined : 'Add a category or restore an archived one.'" />
    <div v-else class="groups">
      <section v-for="group in groups" :key="group.id" class="card" :aria-label="group.label || group.rows[0]!.name">
        <h2 v-if="group.label" class="h6 px-3 pt-3 text-body-secondary">{{ group.label }}</h2>
        <div v-for="item in group.rows" :key="item.id" class="entry" :class="{ child: item.parentId !== null }">
          <span class="symbol" :style="{ borderColor: item.color ?? 'transparent' }">
            <UiIcon :icon="icons[item.icon ?? 'tag'] ?? Tag" />
          </span>
          <span class="flex-grow-1 text-break" :class="{ 'fw-semibold': !item.parentId }">{{ item.name }}</span>
          <div class="d-flex">
            <button v-if="!archived && !item.parentId" class="btn" :aria-label="'Add subcategory to ' + item.name"
              title="Add subcategory" @click="dialog = { mode: 'create', parent: item }"><UiIcon :icon="Plus" /></button>
            <button class="btn" :aria-label="'Edit ' + item.name" title="Edit"
              @click="dialog = { mode: 'edit', current: item }"><UiIcon :icon="Pencil" /></button>
            <button class="btn" :aria-label="(archived ? 'Restore ' : 'Archive ') + item.name"
              :title="archived ? 'Restore' : 'Archive'"
              @click="dialog = { mode: archived ? 'restore' : 'archive', current: item }">
              <UiIcon :icon="archived ? ArchiveRestore : Archive" />
            </button>
          </div>
        </div>
      </section>
    </div>
    <CategoryDialog v-if="dialog" v-bind="dialog" :type="type" :roots="roots"
      @close="dialog = undefined" @saved="saved" @reload="refresh" />
  </div>
</template>

<style scoped>
.groups { display: grid; gap: 1rem; align-items: start; }
.entry { display: flex; align-items: center; gap: .5rem; padding: .75rem .5rem .75rem 1rem; }
.child { padding-inline-start: 2rem; border-top: 1px solid var(--app-outline-variant); }
.symbol {
  display: grid; place-items: center; width: 36px; height: 36px; flex: none; border-bottom: 4px solid;
  border-radius: var(--bs-border-radius-sm); color: var(--app-accent); background: var(--app-surface-container);
}
.entry .btn { width: 44px; height: 44px; padding: 0; color: var(--app-accent); }
.entry .btn:hover, [aria-pressed=true] { background: var(--app-accent); color: var(--app-on-accent); }
@media (min-width: 768px) {
  .groups { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
</style>
