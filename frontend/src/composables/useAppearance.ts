import { readonly, ref } from 'vue'

export type Appearance = 'light' | 'dark' | 'system'
type Theme = Exclude<Appearance, 'system'>
type Rgb = [number, number, number]

const storageKey = 'finventory.appearance'
const hexColor = /^#[0-9a-f]{6}$/i

function rgb(hex: string): Rgb {
  return [1, 3, 5].map(index => parseInt(hex.slice(index, index + 2), 16)) as Rgb
}

function luminance(color: Rgb): number {
  const channels = color.map(value => {
    const channel = value / 255
    return channel <= 0.04045 ? channel / 12.92 : ((channel + 0.055) / 1.055) ** 2.4
  })
  return channels[0] * 0.2126 + channels[1] * 0.7152 + channels[2] * 0.0722
}

export function contrastRatio(first: Rgb, second: Rgb): number {
  const values = [luminance(first), luminance(second)].sort((a, b) => b - a)
  return (values[0] + 0.05) / (values[1] + 0.05)
}

function accessibleTone(color: Rgb, background: Rgb, target: Rgb): Rgb {
  // Leave contrast headroom for hover and active states.
  for (let step = 0; step <= 20; step++) {
    const tone = color.map((value, index) =>
      Math.round(value + (target[index] - value) * step / 20),
    ) as Rgb
    if (contrastRatio(tone, background) >= 7) return tone
  }
  return target
}

function cssRgb(color: Rgb): string {
  return 'rgb(' + color.join(', ') + ')'
}

function isAppearance(value: unknown): value is Appearance {
  return value === 'light' || value === 'dark' || value === 'system'
}

export function createAppearanceController(browser: Window) {
  const root = browser.document.documentElement
  const media = browser.matchMedia('(prefers-color-scheme: dark)')
  const appearance = ref<Appearance>('system')
  const accent = ref<string | null>(null)
  const resolvedTheme = ref<Theme>('light')

  try {
    const saved = JSON.parse(browser.localStorage.getItem(storageKey) ?? '{}')
    if (isAppearance(saved?.appearance)) appearance.value = saved.appearance
    if (typeof saved?.accent === 'string' && hexColor.test(saved.accent)) accent.value = saved.accent
  } catch {
    // Local storage can be blocked or malformed. System defaults still work.
  }

  function apply(): void {
    resolvedTheme.value = appearance.value === 'system'
      ? (media.matches ? 'dark' : 'light')
      : appearance.value
    root.dataset.bsTheme = resolvedTheme.value

    const properties = ['--app-accent', '--app-on-accent', '--app-accent-rgb', '--app-control-accent']
    if (!accent.value) {
      properties.forEach(property => root.style.removeProperty(property))
      return
    }

    const selected = rgb(accent.value)
    const dark = resolvedTheme.value === 'dark'
    const black: Rgb = [0, 0, 0]
    const white: Rgb = [255, 255, 255]
    // Account for elevated surfaces as well as the page background.
    const tone = accessibleTone(selected, rgb(dark ? '#2F3636' : '#DDE4E3'), dark ? white : black)
    const onAccent = dark ? black : white
    root.style.setProperty('--app-accent', cssRgb(tone))
    root.style.setProperty('--app-on-accent', cssRgb(onAccent))
    root.style.setProperty('--app-accent-rgb', tone.join(', '))
    root.style.setProperty('--app-control-accent', cssRgb(accessibleTone(selected, white, black)))
  }

  function persist(): void {
    try {
      browser.localStorage.setItem(storageKey, JSON.stringify({ appearance: appearance.value, accent: accent.value }))
    } catch {
      // Apply appearance in memory even when persistence is unavailable.
    }
  }

  function setAppearance(value: Appearance): void {
    if (!isAppearance(value)) return
    appearance.value = value
    apply()
    persist()
  }

  function setAccent(value: string | null): void {
    if (value !== null && !hexColor.test(value)) return
    accent.value = value
    apply()
    persist()
  }

  media.addEventListener('change', apply)
  apply()

  return {
    appearance: readonly(appearance),
    accent: readonly(accent),
    resolvedTheme: readonly(resolvedTheme),
    setAppearance,
    setAccent,
    dispose: () => media.removeEventListener('change', apply),
  }
}

let controller: ReturnType<typeof createAppearanceController> | undefined

export function useAppearance() {
  controller ??= createAppearanceController(window)
  return controller
}
