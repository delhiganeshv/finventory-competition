<script setup lang="ts">
import { ref, useId, watch } from 'vue'

const open = defineModel<boolean>({ required: true })
defineProps<{ title: string }>()
const dialog = ref<HTMLDialogElement>()
const titleId = useId()

watch([open, dialog], ([visible, element]) => {
  if (!element) return
  if (visible && !element.open) element.showModal()
  if (!visible && element.open) element.close()
}, { flush: 'post', immediate: true })
</script>

<template>
  <dialog ref="dialog" class="ui-dialog modal-content p-0 shadow-sm" :aria-labelledby="titleId"
    @close="!dialog?.open && (open = false)" @cancel.prevent="open = false">
    <div class="modal-header">
      <h2 :id="titleId" class="modal-title h2">{{ title }}</h2>
      <button type="button" class="btn-close" aria-label="Close dialog" @click="open = false" />
    </div>
    <div class="modal-body"><slot /></div>
    <div v-if="$slots.footer" class="modal-footer"><slot name="footer" /></div>
  </dialog>
</template>

<style scoped>
.ui-dialog {
  --bs-modal-padding: var(--app-space-lg);
  --bs-modal-header-padding: var(--app-space-lg);
  --bs-modal-header-border-width: 1px;
  --bs-modal-header-border-color: var(--app-outline-variant);
  --bs-modal-footer-border-width: 1px;
  --bs-modal-footer-border-color: var(--app-outline-variant);
  --bs-modal-footer-gap: var(--app-space-sm);
  width: min(100% - 2rem, 32rem);
  max-height: calc(100% - 2rem);
  overflow: auto;
  color: var(--bs-body-color);
  border: 1px solid var(--app-outline-variant);
}
.modal-header .btn-close { margin: 0 0 0 auto; }
.ui-dialog:not([open]) { display: none; }
.ui-dialog::backdrop { background: rgb(0 0 0 / 48%); }
</style>
