<script setup lang="ts">
import { computed, ref } from 'vue'
import { apiRequest, ApiError } from '../../api/client'
import DataDownload from '../settings/DataDownload.vue'

interface Row {
  number: number
  fields: string[]
  duplicate: boolean
  error?: string
}
interface Batch { token: string; rows: Row[] }
interface Snapshot { token: string; counts: Record<string, number> }

const file = ref<File>()
const batch = ref<Batch>()
const snapshot = ref<Snapshot>()
const selected = ref<number[]>([])
const confirmed = ref(false)
const inspectingBackup = ref(false)
const busy = ref(false)
const restored = ref(false)
const message = ref('')
const error = ref('')
const reset = ref(0)
const duplicates = computed(() => batch.value?.rows.filter(row => row.duplicate && selected.value.includes(row.number))
  .map(row => row.number) ?? [])

async function perform(action: () => Promise<void>) {
  busy.value = true
  message.value = ''
  error.value = ''
  try {
    await action()
  } catch (failure) {
    if (failure instanceof ApiError && failure.problem.status === 409) {
      error.value = inspectingBackup.value
        ? 'Restore requires an empty workspace with untouched starter categories.'
        : 'This preview changed or was already imported. Check your history and preview again.'
    } else {
      error.value = failure instanceof ApiError && failure.problem.status === 400
        ? 'Check the file format, size and version. Use the CSV template or a version 1 backup.'
        : 'Could not complete the request. Check your connection and refresh before retrying.'
    }
  } finally {
    busy.value = false
  }
}

function preview(event: Event, restore: boolean) {
  inspectingBackup.value = restore
  file.value = (event.target as HTMLInputElement).files?.[0]
  batch.value = undefined
  snapshot.value = undefined
  selected.value = []
  confirmed.value = false
  error.value = ''
  message.value = ''
  reset.value++
  const upload = file.value
  if (!upload) return
  perform(async () => {
    if (restore) {
      snapshot.value = await apiRequest<Snapshot>('/data/restore/preview', {
        method: 'POST', body: upload.slice(0, upload.size, 'application/json'),
      })
    } else {
      batch.value = await apiRequest<Batch>('/data/preview', {
        method: 'POST', body: upload.slice(0, upload.size, 'text/csv'),
      })
      selected.value = batch.value.rows.filter(row => !row.error && !row.duplicate).map(row => row.number)
    }
  })
}

function submit() {
  const upload = file.value
  if (!upload || busy.value) return
  perform(async () => {
    if (batch.value && selected.value.length) {
      const params = new URLSearchParams({ token: batch.value.token, selected: selected.value.join(','),
        duplicates: duplicates.value.join(',') })
      const count = await apiRequest<number>(`/data/import?${params}`, {
        method: 'POST', body: upload.slice(0, upload.size, 'text/csv'),
      })
      message.value = `Imported ${count} of ${batch.value.rows.length} transactions.`
      batch.value = undefined
    } else if (snapshot.value && confirmed.value) {
      const result = await apiRequest<Snapshot>(`/data/restore?confirmed=true&token=${snapshot.value.token}`, {
        method: 'POST', body: upload.slice(0, upload.size, 'application/json'),
      })
      message.value = `Restored ${result.counts.accounts} accounts and ${result.counts.transaction_events} transactions.`
      snapshot.value = undefined
      restored.value = true
    }
    file.value = undefined
  })
}
</script>

<template>
  <section class="management mt-4" aria-labelledby="manage-title">
    <h1 class="h4" id="manage-title">Data management</h1>
    <a v-if="restored" class="btn btn-primary my-2" href="/">Open restored dashboard</a>
    <p v-if="!restored" class="small text-body-secondary">
      Use synthetic data on the shared judge account. Keep sensitive identifiers out of titles and notes.
    </p>
    <div v-if="!restored" class="tools">
      <section class="card p-3">
        <h3 class="h5">Transactions</h3>
        <p>Use UTF-8, YYYY-MM-DD and positive amounts. Enter INCOME or EXPENSE, the exact account and
          category names, and the account currency. Notes are optional. Up to 500 rows and 512 KiB.</p>
        <div class="d-flex gap-2 flex-wrap">
          <DataDownload path="/data/template.csv" label="CSV template" />
          <DataDownload path="/data/transactions.csv" label="All transactions" />
        </div>
        <RouterLink to="/reports" class="mb-3">Choose a period and export reports</RouterLink>
        <label class="form-label mt-auto" for="csv-file">Preview transactions</label>
        <input :key="reset" class="form-control" type="file" id="csv-file" accept=".csv,text/csv"
          :disabled="busy" @change="preview($event, false)" />
      </section>
      <section class="card p-3">
        <h3 class="h5">Financial backup</h3>
        <p>Store this file privately. It includes balances, history and notes. Restore a version 1 backup
          into an empty workspace with its original starter categories. The default limit is 8 MiB.</p>
        <DataDownload path="/data/backup.json" label="Download JSON backup" />
        <label class="form-label mt-auto" for="backup-file">Preview a backup</label>
        <input :key="reset" class="form-control" type="file" id="backup-file" accept=".json,application/json"
          :disabled="busy" @change="preview($event, true)" />
      </section>
    </div>
    <p v-if="busy || message" class="mt-3" role="status">{{ busy ? 'Processing file…' : message }}</p>
    <p v-if="error" class="mt-3 text-danger" role="alert">{{ error }}</p>
    <section v-if="batch" class="card p-3 mt-3">
      <h3 class="h5">Review {{ batch.rows.length }} records</h3>
      <p>Matching date, account, type and amount indicate a possible duplicate. Leave it unchecked to skip.</p>
      <div class="review" tabindex="0" role="region" aria-label="Transaction preview">
        <label v-for="row in batch.rows" :key="row.number" class="d-flex gap-3 border-bottom py-3">
          <input class="form-check-input flex-shrink-0" type="checkbox" v-model="selected" :value="row.number"
            :disabled="!!row.error || busy" />
          <span>
            <strong>Row {{ row.number }} · {{ row.fields[6] }}</strong>
            <span v-if="row.fields.length" class="d-block small">{{ row.fields.slice(0, 6).join(' · ') }}</span>
            <span class="d-block small">{{ row.fields[7] }}</span>
            <span v-if="row.error" class="text-danger">{{ row.error }}</span>
            <strong v-else-if="row.duplicate" class="text-body-emphasis">Include possible duplicate</strong>
          </span>
        </label>
      </div>
      <button type="button" class="btn btn-primary align-self-start mt-3" :disabled="busy || !selected.length"
        @click="submit">Import {{ selected.length }} selected</button>
    </section>
    <section v-if="snapshot" class="card p-3 mt-3">
      <h3 class="h5">Review backup</h3>
      <p v-if="snapshot.counts.recurring_rules">Review the source carefully. Automatic rules will resume with the saved schedule.</p>
      <ul class="counts">
        <li v-for="(count, key) in snapshot.counts" :key="key">{{ key.replaceAll('_', ' ') }} · {{ count }}</li>
      </ul>
      <p>Restore applies the saved preferences and replaces the starter categories. Existing financial records block restoration.</p>
      <label><input class="form-check-input me-2" type="checkbox" v-model="confirmed" :disabled="busy" />
        I confirm this backup belongs in my workspace.</label>
      <button type="button" class="btn btn-primary mt-3 align-self-start" :disabled="busy || !confirmed"
        @click="submit">Restore backup</button>
    </section>
  </section>
</template>

<style scoped>
.management { max-width: 68.75rem; overflow-wrap: anywhere; }
.tools, .counts { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 19rem), 1fr)); gap: 1rem; }
.counts { gap: .25rem; }
.review { max-height: 24rem; overflow: auto; }
</style>
