<script setup lang="ts">
import { computed, nextTick, ref } from 'vue'
import UiDialog from '../../components/ui/UiDialog.vue'
import UiIcon from '../../components/ui/UiIcon.vue'
import { ApiError } from '../../api/client'
import { categories, icons, types, type Category, type CategoryType, type Mode } from './categories'

const props = defineProps<{ mode: Mode; type: CategoryType; current?: Category; roots: Category[]; parent?: Category }>()
const emit = defineEmits<(event: 'close' | 'saved' | 'reload') => void>()
const { current, mode, type } = props
const title = { create: props.parent ? 'Add subcategory' : 'Add category', edit: 'Edit category',
  archive: 'Archive category', restore: 'Restore category' }[mode]
const name = ref(current?.name ?? '')
const parentId = ref(props.parent?.id ?? current?.parentId ?? null)
const icon = ref<Category['icon']>(current?.icon ?? null)
const color = ref(current?.color ?? null)
const saving = ref(false)
const error = ref('')
const visible = ref(true)
const open = computed({ get: () => visible.value, set: show => { if (!show) close() } })
const parents = props.roots.filter(root => root.id !== current?.id)
const missingParent = current?.parentId && !parents.some(root => root.id === current.parentId)

async function close(result: 'close' | 'saved' | 'reload' = 'close') {
  if (saving.value || !visible.value) return
  visible.value = false
  await nextTick()
  emit(result)
}

async function submit() {
  if (saving.value) return
  error.value = ''
  const fields = { name: name.value.trim(), parentId: parentId.value, icon: icon.value, color: color.value }
  if ((mode === 'create' || mode === 'edit') && !fields.name) {
    error.value = 'Enter a category name.'
    return
  }
  saving.value = true
  try {
    if (!current) await categories.create({ ...fields, type })
    else if (mode === 'edit') await categories.edit(current.id, { ...fields, version: current.version })
    else await categories.archive(current)
    saving.value = false
    await close('saved')
  } catch (failure) {
    saving.value = false
    const status = failure instanceof ApiError && failure.problem.status
    if (status === 400) error.value = 'Check the name, icon, colour and parent.'
    else if (status === 409 && mode === 'archive') error.value = 'Archive active subcategories first, or refresh to check for changes.'
    else if (status === 409 && mode === 'restore') error.value = 'Restore the parent first, or refresh to check for changes.'
    else if (status === 409) error.value = 'Check for a matching active or archived name under this parent, or refresh for recent changes.'
    else if (status === 404) error.value = 'This category or parent is unavailable. Refresh the list.'
    else error.value = 'Could not confirm this change. Refresh to check the list before trying again.'
  }
}
</script>

<template>
  <UiDialog v-model="open" :title="title">
    <form class="d-grid gap-3" @submit.prevent="submit">
      <fieldset class="d-grid gap-3" :disabled="saving">
        <template v-if="mode === 'create' || mode === 'edit'">
          <label>{{ types[type] }} category name
            <input v-model="name" class="form-control" maxlength="80" required autocomplete="off" />
          </label>
          <label v-if="!current?.hasChildren">Parent category
            <select v-model="parentId" class="form-select">
              <option :value="null">None (top level)</option>
              <option v-if="missingParent" :value="current?.parentId" disabled>{{ current?.parentName }} (archived)</option>
              <option v-for="root in parents" :key="root.id" :value="root.id">{{ root.name }}</option>
            </select>
          </label>
          <small v-else>Categories with subcategories stay at the top level.</small>
          <small v-if="current && parentId !== current.parentId">Moving this category also reclassifies past transactions.</small>
          <div class="d-flex gap-1 flex-wrap" role="group" aria-label="Category icon">
            <button type="button" class="btn" :aria-pressed="!icon" @click="icon = null">Default</button>
            <button v-for="(symbol, key) in icons" :key="key" type="button" class="btn" :aria-label="key + ' icon'"
              :aria-pressed="icon === key" @click="icon = key"><UiIcon :icon="symbol" /></button>
          </div>
          <div class="d-flex gap-2 align-items-center">
            <label class="d-flex gap-2 align-items-center">Colour
              <input v-model="color" type="color" class="form-control form-control-color" />
            </label>
            <button type="button" class="btn btn-link" :disabled="!color" @click="color = null">Reset</button>
          </div>
        </template>
        <p v-else-if="mode === 'archive'" class="mb-0">Archive <strong>{{ current?.name }}</strong>?
          Existing transactions keep their category. Archive active subcategories first.</p>
        <p v-else class="mb-0">Restore <strong>{{ current?.name }}</strong> to active categories?</p>
      </fieldset>
      <div v-if="error" role="alert" class="alert alert-danger mb-0">{{ error }}</div>
      <div class="d-flex gap-2 justify-content-end flex-wrap">
        <button class="btn btn-outline-primary" type="button" :disabled="saving" @click="close()">Cancel</button>
        <button v-if="error" class="btn btn-outline-primary" type="button" :disabled="saving" @click="close('reload')">Refresh</button>
        <button class="btn btn-primary" type="submit" :disabled="saving">{{ saving ? 'Saving…' : mode === 'edit' ? 'Save changes' : title }}</button>
      </div>
    </form>
  </UiDialog>
</template>

<style scoped>
fieldset, label { min-width: 0; }
[aria-pressed=true] { background: var(--app-accent); color: var(--app-on-accent); }
</style>
