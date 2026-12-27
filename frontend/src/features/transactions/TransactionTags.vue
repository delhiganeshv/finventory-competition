<script setup lang="ts">
import { onUnmounted, ref } from 'vue'
import { ApiError } from '../../api/client'
import { tags, type Tag } from './transactions'

const ids = defineModel<number[]>({ required: true })
const { selected } = defineProps<{ selected: Tag[] }>()
const emit = defineEmits<{ busy: [value: boolean]; changed: [] }>()
const options = ref(selected)
const loading = ref(false)
const name = ref('')
const editing = ref<Tag>()
const removing = ref<Tag>()
const busy = ref(false)
const error = ref('')
const lifetime = new AbortController()
const { signal } = lifetime
onUnmounted(() => lifetime.abort())

async function load() {
  loading.value = true
  try {
    const list = await tags.list(signal)
    if (!signal.aborted) {
      const missing = ids.value.filter(id => !list.some(tag => tag.id === id))
      if (missing.length) {
        ids.value = ids.value.filter(id => !missing.includes(id))
        emit('changed')
      }
      options.value = list
      error.value = missing.length ? 'A previously selected tag was deleted. Review your selection.' : ''
    }
  } catch {
    if (!signal.aborted) error.value = 'Could not load tags.'
  } finally {
    loading.value = false
  }
}
load()

function reset() {
  name.value = ''
  editing.value = undefined
  removing.value = undefined
}

async function save() {
  if (loading.value || busy.value || (!removing.value && !name.value.trim())) return
  busy.value = true
  emit('busy', true)
  try {
    if (removing.value) {
      const id = removing.value.id
      await tags.remove(id, signal)
      options.value = options.value.filter(tag => tag.id !== id)
      ids.value = ids.value.filter(value => value !== id)
    } else if (editing.value) {
      const updated = await tags.rename(editing.value.id, name.value.trim(), signal)
      options.value = options.value.map(tag => tag.id === updated.id ? updated : tag)
    } else {
      const created = await tags.create(name.value.trim(), signal)
      options.value = [...options.value, created]
      ids.value = [...ids.value, created.id]
    }
    error.value = ''
    reset()
    emit('changed')
  } catch (failure) {
    if (!signal.aborted) error.value = failure instanceof ApiError && failure.problem.status === 409
      ? 'You already have a tag with this name.' : 'Could not update tags. Reload to check your tags.'
  } finally {
    busy.value = false
    emit('busy', false)
  }
}
</script>

<template>
  <div>
    <div class="fw-semibold mb-2">Tags</div>
    <div class="d-flex flex-wrap gap-2" role="group" aria-label="Tags">
      <label v-for="tag in options" :key="tag.id" class="btn btn-sm rounded-pill text-break"
        :class="ids.includes(tag.id) ? 'btn-primary' : 'btn-outline-primary'">
        <input v-model="ids" class="visually-hidden" type="checkbox" :value="tag.id" :disabled="busy" />
        {{ ids.includes(tag.id) ? '✓ ' : '' }}{{ tag.name }}
      </label>
    </div>
    <small v-if="loading" role="status">Loading tags…</small>
    <details class="mt-2" @toggle="reset">
      <summary class="text-primary">Add or manage tags</summary>
      <fieldset class="d-grid gap-2 mt-2" :disabled="loading || busy">
        <small>Changes here apply immediately across your transactions.</small>
        <div v-if="removing" class="text-break">
          Delete “{{ removing.name }}” from all transactions?
          <button type="button" class="btn btn-sm btn-danger" @click="save">Delete tag</button>
        </div>
        <div v-else class="input-group">
          <input v-model="name" class="form-control" maxlength="60" aria-label="Tag name" placeholder="Tag name"
            autocomplete="off" @keydown.enter.prevent="save" />
          <button type="button" class="btn btn-outline-primary" :disabled="!name.trim()" @click="save">
            {{ editing ? 'Save name' : 'Create tag' }}
          </button>
        </div>
        <button v-if="editing || removing" type="button" class="btn btn-link" @click="reset">Back</button>
        <div v-for="tag in options" v-else :key="tag.id" class="d-flex align-items-center flex-wrap gap-2">
          <span class="text-break me-auto">{{ tag.name }}</span>
          <button type="button" class="btn btn-sm btn-outline-primary" @click="editing = tag; name = tag.name">Rename</button>
          <button type="button" class="btn btn-sm btn-outline-danger" @click="removing = tag">Delete</button>
        </div>
      </fieldset>
    </details>
    <div v-if="error" role="alert" class="text-danger">
      {{ error }} <button type="button" class="btn btn-link" @click="load">Reload</button>
    </div>
  </div>
</template>

<style scoped>
label:focus-within { outline: 2px solid var(--app-primary); outline-offset: 2px; }
</style>
