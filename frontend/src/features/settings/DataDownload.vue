<script setup lang="ts">
import { ref } from 'vue'
import { Download } from '@lucide/vue'
import { apiRequest } from '../../api/client'

const props = defineProps<{ path: `/${string}`; label: string }>()
const busy = ref(false)
const failed = ref(false)

async function save() {
  busy.value = true
  failed.value = false
  try {
    const file = await apiRequest<Blob>(props.path, { download: true, cache: 'no-store' })
    const link = document.createElement('a')
    link.href = URL.createObjectURL(file)
    link.download = props.path.split('?')[0]!.split('/').pop()!
    link.click()
    setTimeout(() => URL.revokeObjectURL(link.href), 30000)
  } catch {
    failed.value = true
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <div class="my-2">
    <button type="button" class="btn btn-outline-primary" :disabled="busy" @click="save">
      <Download :size="16" aria-hidden="true" /> {{ busy ? 'Preparing file…' : label }}
    </button>
    <p v-if="failed" class="text-danger small my-2" role="alert">Download failed. Check your session and try again.</p>
  </div>
</template>
