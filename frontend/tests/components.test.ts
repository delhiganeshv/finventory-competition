import { createApp, h, nextTick, ref, type App, type Component } from 'vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { Inbox } from '@lucide/vue'
import UiIcon from '../src/components/ui/UiIcon.vue'
import UiLoadingState from '../src/components/ui/UiLoadingState.vue'
import UiEmptyState from '../src/components/ui/UiEmptyState.vue'
import UiErrorState from '../src/components/ui/UiErrorState.vue'
import UiToast from '../src/components/ui/UiToast.vue'
import UiCurrencyAmount from '../src/components/ui/UiCurrencyAmount.vue'
import UiDialog from '../src/components/ui/UiDialog.vue'

const mounted: { app: App; root: HTMLElement }[] = []

function mount(component: Component, props = {}, slots = {}) {
  const root = document.createElement('div')
  document.body.append(root)
  const app = createApp({ render: () => h(component, props, slots) })
  app.mount(root)
  mounted.push({ app, root })
  return root
}

afterEach(() => {
  for (const { app, root } of mounted.splice(0)) {
    app.unmount()
    root.remove()
  }
})

describe('shared UI', () => {
  it('renders accessible icons and status text', () => {
    expect(mount(UiIcon, { icon: Inbox }).querySelector('svg')?.getAttribute('aria-hidden')).toBe('true')
    expect(mount(UiLoadingState).querySelector('[role=status]')?.textContent).toContain('Loading')
    const empty = mount(UiEmptyState, { title: 'No items' }, { default: () => h('button', 'Add item') })
    expect(empty.querySelector('button')?.textContent).toBe('Add item')
    expect(mount(UiIcon, { icon: Inbox, label: 'Inbox' }).querySelector('svg')?.getAttribute('aria-label')).toBe('Inbox')
  })

  it('provides actions and feedback', async () => {
    const retry = vi.fn()
    const error = mount(UiErrorState, { title: 'Unable to load', retryable: true, onRetry: retry })
    error.querySelector('button')?.click()
    expect(retry).toHaveBeenCalledOnce()
    const dismiss = vi.fn()
    const toast = mount(UiToast, { message: 'Saved', onDismiss: dismiss })
    expect(toast.querySelector('[role=status]')?.textContent).toContain('Saved')
    toast.querySelector('button')?.click()
    expect(dismiss).toHaveBeenCalledOnce()
  })

  it('presents a signed amount and a named dialog with a close action', async () => {
    expect(mount(UiCurrencyAmount, { amount: '1000.25', signed: true }).textContent).toBe('+₹1,000.25')
    const open = ref(false)
    const root = mount({ render: () => h(UiDialog, {
      modelValue: open.value,
      title: 'Confirm',
      'onUpdate:modelValue': (value: boolean) => { open.value = value },
    }) })
    const element = root.querySelector('dialog')!
    expect(element.getAttribute('aria-labelledby')).toBe(root.querySelector('h2')?.id)
    // Real native dialog behavior is exercised in the browser fixture.
    element.showModal = () => { element.open = true }
    element.close = () => { element.open = false }
    await nextTick()
    open.value = true
    await nextTick()
    expect(element.open).toBe(true)
    root.querySelector('button')?.click()
    await nextTick()
    expect(open.value).toBe(false)
    expect(element.open).toBe(false)
  })
})
