import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { contrastRatio, createAppearanceController } from '../src/composables/useAppearance'

let matches = false
let change: () => void
let controller: ReturnType<typeof createAppearanceController>

beforeEach(() => {
  localStorage.clear()
  document.documentElement.removeAttribute('style')
  matches = false
  vi.stubGlobal('matchMedia', () => ({
    get matches() { return matches },
    addEventListener: (_: string, listener: () => void) => { change = listener },
    removeEventListener: vi.fn(),
  }))
})
afterEach(() => {
  controller?.dispose()
  vi.unstubAllGlobals()
})

describe('appearance', () => {
  it('follows system changes and preserves explicit choices on reload', () => {
    controller = createAppearanceController(window)
    expect(document.documentElement.dataset.bsTheme).toBe('light')
    matches = true
    change()
    expect(controller.resolvedTheme.value).toBe('dark')
    controller.setAppearance('light')
    change()
    expect(controller.resolvedTheme.value).toBe('light')
    controller.dispose()
    controller = createAppearanceController(window)
    expect(controller.appearance.value).toBe('light')
    controller.setAppearance('system')
    expect(controller.resolvedTheme.value).toBe('dark')
  })

  it('validates and persists the accent, resolves contrast and resets to defaults', () => {
    controller = createAppearanceController(window)
    for (const selected of ['#ffffff', '#000000', '#ffff00', '#cc00ff']) {
      controller.setAccent(selected)
      for (const theme of ['light', 'dark'] as const) {
        controller.setAppearance(theme)
        const tone = document.documentElement.style.getPropertyValue('--app-accent-rgb')
          .split(', ').map(Number) as [number, number, number]
        expect(contrastRatio(tone, theme === 'dark' ? [47, 54, 54] : [221, 228, 227])).toBeGreaterThanOrEqual(7)
        expect(contrastRatio(tone, theme === 'dark' ? [0, 0, 0] : [255, 255, 255])).toBeGreaterThanOrEqual(7)
      }
    }
    controller.setAccent('invalid')
    expect(controller.accent.value).toBe('#cc00ff')
    controller.dispose()
    controller = createAppearanceController(window)
    expect(controller.accent.value).toBe('#cc00ff')
    controller.setAccent(null)
    expect(document.documentElement.style.getPropertyValue('--app-accent')).toBe('')
  })

  it('handles corrupt and blocked storage', () => {
    localStorage.setItem('finventory.appearance', 'malformed')
    controller = createAppearanceController(window)
    expect(controller.appearance.value).toBe('system')
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => { throw new Error('blocked') })
    controller.setAppearance('dark')
    expect(controller.resolvedTheme.value).toBe('dark')
    vi.restoreAllMocks()
  })
})
