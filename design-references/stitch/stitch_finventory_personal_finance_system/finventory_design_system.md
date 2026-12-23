---
name: "Finventory"
description: "Calm, Material You-inspired personal finance design system for Indian users with deep teal accents, tabular INR figures, and coordinated light/dark tonal surfaces."
---

## Overview

Finventory is a practical, trustworthy personal finance workspace for individuals managing bank accounts, cash, digital wallets, credit cards, investments, debts, budgets, and savings goals. Designed primarily for Indian users with INR (`₹`) as the default currency and multi-currency support, the interface prioritizes scannable hierarchy, Indian number grouping (`₹12,45,680.50`), and calm clarity over visual noise.

The aesthetic draws from **Material You** tonal surface layering and contemporary utility software: an off-white light canvas, crisp white cards, charcoal typography, and a deep teal primary accent, paired with a coordinated dark theme. Every screen is built for repeated daily financial tasks—logging expenses, reconciling transfers, tracking budgets, and reviewing net worth—without gradients, decorative illustrations, or filler cards.

## Colors

The color system pairs a deep teal **Primary** (`#005151` light / `#87D4D3` dark) with cool slate **Secondary** and muted plum **Tertiary** accents for restrained chart differentiation. Semantic status roles (**Success**, **Error**, **Warning**, **Info**) carry strict financial meaning: positive inflows/gains, negative outflows/liabilities, budget warnings, and pending/transfer states. Never rely on color alone—always pair semantic hues with `+`/`-` symbols, icons, or explicit labels.

```yaml
colors:
  light:
    primary: "#005151"
    on-primary: "#FFFFFF"
    primary-container: "#0F6B6B"
    on-primary-container: "#9BE9E8"
    secondary: "#47626F"
    on-secondary: "#FFFFFF"
    secondary-container: "#C7E4F3"
    on-secondary-container: "#4B6673"
    tertiary: "#4F3F77"
    on-tertiary: "#FFFFFF"
    tertiary-container: "#675791"
    on-tertiary-container: "#E2D5FF"
    error: "#B4271F"
    on-error: "#FFFFFF"
    error-container: "#FFDAD5"
    on-error-container: "#910809"
    background: "#F4FBFA"
    on-background: "#161D1D"
    surface: "#F4FBFA"
    surface-dim: "#D5DBDB"
    surface-bright: "#F4FBFA"
    surface-container-lowest: "#FFFFFF"
    surface-container-low: "#EEF5F5"
    surface-container: "#E8EFEF"
    surface-container-high: "#E3E9E9"
    surface-container-highest: "#DDE4E3"
    on-surface: "#161D1D"
    surface-variant: "#DAE5E4"
    on-surface-variant: "#3F4948"
    outline: "#6F7979"
    outline-variant: "#BEC9C8"
    inverse-surface: "#2B3232"
    inverse-on-surface: "#EBF2F2"
    inverse-primary: "#87D4D3"
    shadow: "#000000"
    scrim: "#000000"
    success: "#006D41"
    on-success: "#FFFFFF"
    success-container: "#93F7BB"
    on-success-container: "#002110"
    warning: "#9B4500"
    on-warning: "#FFFFFF"
    warning-container: "#FFDBCA"
    on-warning-container: "#331200"
    info: "#006781"
    on-info: "#FFFFFF"
    info-container: "#B9EAFF"
    on-info-container: "#001F29"
  dark:
    primary: "#87D4D3"
    on-primary: "#003737"
    primary-container: "#0F6B6B"
    on-primary-container: "#9BE9E8"
    secondary: "#AECBDA"
    on-secondary: "#18343F"
    secondary-container: "#2F4A57"
    on-secondary-container: "#9DB9C8"
    tertiary: "#CFBDFE"
    on-tertiary: "#36275D"
    tertiary-container: "#675791"
    on-tertiary-container: "#E2D5FF"
    error: "#FFB4AA"
    on-error: "#690003"
    error-container: "#910809"
    on-error-container: "#FFDAD5"
    background: "#0E1515"
    on-background: "#DDE4E3"
    surface: "#0E1515"
    surface-dim: "#0E1515"
    surface-bright: "#343A3B"
    surface-container-lowest: "#090F10"
    surface-container-low: "#161D1D"
    surface-container: "#1A2121"
    surface-container-high: "#242B2B"
    surface-container-highest: "#2F3636"
    on-surface: "#DDE4E3"
    surface-variant: "#3F4948"
    on-surface-variant: "#BEC9C8"
    outline: "#889392"
    outline-variant: "#3F4948"
    inverse-surface: "#DDE4E3"
    inverse-on-surface: "#2B3232"
    inverse-primary: "#0B6969"
    shadow: "#000000"
    scrim: "#000000"
    success: "#77DAA0"
    on-success: "#00391F"
    success-container: "#005230"
    on-success-container: "#93F7BB"
    warning: "#FFB68E"
    on-warning: "#532200"
    warning-container: "#763300"
    on-warning-container: "#FFDBCA"
    info: "#5FD4FD"
    on-info: "#003544"
    info-container: "#004D62"
    on-info-container: "#B9EAFF"
```

## Typography

Finventory pairs **Red Hat Text** for headlines and KPI figures with **Instrument Sans** for body copy, tables, and form controls, and **Source Code Pro** for account numbers, ISIN/folio codes, and FX rates. All numeric displays, currency amounts, percentages, and table columns must apply `tabular-nums` so columns of figures align cleanly.

```yaml
typography:
  display-lg:
    fontFamily: "Red Hat Text"
    fontSize: 36px
    fontWeight: 700
    lineHeight: 44px
    letterSpacing: -0.5px
    fontFeature: "tnum"
  display-lg-mobile:
    fontFamily: "Red Hat Text"
    fontSize: 28px
    fontWeight: 700
    lineHeight: 34px
    letterSpacing: -0.25px
    fontFeature: "tnum"
  headline-lg:
    fontFamily: "Red Hat Text"
    fontSize: 24px
    fontWeight: 600
    lineHeight: 32px
    letterSpacing: -0.25px
  headline-md:
    fontFamily: "Red Hat Text"
    fontSize: 20px
    fontWeight: 600
    lineHeight: 28px
    letterSpacing: 0px
  title-lg:
    fontFamily: "Instrument Sans"
    fontSize: 18px
    fontWeight: 600
    lineHeight: 24px
    letterSpacing: 0px
  title-md:
    fontFamily: "Instrument Sans"
    fontSize: 16px
    fontWeight: 600
    lineHeight: 22px
    letterSpacing: 0px
  body-lg:
    fontFamily: "Instrument Sans"
    fontSize: 15px
    fontWeight: 400
    lineHeight: 22px
    letterSpacing: 0px
  body-md:
    fontFamily: "Instrument Sans"
    fontSize: 14px
    fontWeight: 400
    lineHeight: 20px
    letterSpacing: 0px
  body-sm:
    fontFamily: "Instrument Sans"
    fontSize: 13px
    fontWeight: 400
    lineHeight: 18px
    letterSpacing: 0px
  label-lg:
    fontFamily: "Instrument Sans"
    fontSize: 14px
    fontWeight: 500
    lineHeight: 20px
    letterSpacing: 0.1px
  label-md:
    fontFamily: "Instrument Sans"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 16px
    letterSpacing: 0.2px
  label-sm:
    fontFamily: "Instrument Sans"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 14px
    letterSpacing: 0.3px
  mono-md:
    fontFamily: "Source Code Pro"
    fontSize: 13px
    fontWeight: 500
    lineHeight: 18px
    letterSpacing: 0px
```

## Layout & Spacing

Desktop (`~1440px`) uses a persistent 240px left sidebar with the Finventory wordmark and primary destinations (Dashboard, Transactions, Accounts, Budgets, Goals, Investments, Debts, Reports, Settings), paired with a 64px top context bar holding account/time filters, notifications, and profile actions. Main content sits inside a 12-column adaptive grid with generous 24px gutters.

Mobile (`~390px`) uses a compact top app bar, a single-column scrollable layout with 16px page margins, a safe-area-aware bottom navigation bar (Home, Activity, Accounts, Plan, More), and a floating action button (`+`) for quick transaction entry on overview screens. Tablet (`~768px`) adapts smoothly to a 2-column grid with a collapsible navigation rail. All interactive touch targets maintain a minimum 44px height/hit area.

```yaml
spacing:
  gutter-xs: 4px
  gutter-sm: 8px
  gutter-md: 12px
  gutter-lg: 16px
  gutter-xl: 24px
  section: 32px
  page-margin: 24px
  page-margin-mobile: 16px
```

## Elevation & Depth

Hierarchy is established primarily through **Material You tonal surface layering** rather than heavy drop shadows:
- Base canvas uses `surface` (`#F4FBFA` light / `#0E1515` dark).
- Navigation rails, grouped summaries, and secondary containers use `surface-container-low` (`#EEF5F5` light / `#161D1D` dark) or `surface-container` (`#E8EFEF` light / `#1A2121` dark).
- Primary content cards and data tables sit on `surface-container-lowest` (`#FFFFFF` light / `#090F10` dark) with crisp `1px` `outline-variant` borders and minimal, purposeful elevation (`shadow-sm` only on floating action buttons, dropdown menus, and modal dialogs).

## Shapes

Gentle, approachable rounding balances consumer warmth with financial precision. Buttons, sidebar navigation and segmented links, and form fields use `DEFAULT` (`8px`), cards use `lg` (`16px`), and the Finventory logo mark and filter chips use `full` (`9999px`).

```yaml
rounded:
  sm: 6px
  DEFAULT: 8px
  md: 12px
  lg: 16px
  xl: 24px
  full: 9999px
```

## Motion & Micro-interaction

Motion is restrained, purposeful, and never decorative. Interactive state transitions resolve in `100ms`, while drawers, bottom sheets, and modal dialogs enter in `220ms` with a smooth deceleration curve and exit in `150ms`. All motion honors `prefers-reduced-motion`, and no continuous or looping animations are used except explicit loading spinners.

```yaml
motion:
  state-change:
    duration: 100ms
    delay: 0ms
    timingFunction: ease-out
  surface-enter:
    duration: 220ms
    delay: 0ms
    timingFunction: cubic-bezier(0.2, 0, 0, 1)
  surface-exit:
    duration: 150ms
    delay: 0ms
    timingFunction: cubic-bezier(0.3, 0, 1, 1)
```

## Voice & Content Strategy

- **Tone**: Calm, direct, and factual. Avoid celebratory hype, exclamation marks, or marketing fluff.
- **Capitalisation**: Sentence case for all headings, navigation items, button labels, and form labels.
- **Numbers & Currency**: Format INR with Indian grouping (`₹12,45,680.50` or `₹1.25L` in compact chart axis labels). Always prefix inflows/gains with `+` and outflows/liabilities with `-`. Keep posted and pending amounts visually separated. Clearly label foreign currencies (e.g., `USD 120.00`) and manual vs. synced valuations.
- **Actions**: Use specific verb-object labels (`Add transaction`, `Record payment`, `Update price`, `Export CSV`).
- **States**: Provide descriptive empty states with a single clear next step, and actionable error messages with retry controls.

## Components

Component implementations live as individual HTML sticker sheet files in
`components/`. Each file contains the canonical, styled HTML components with
`<!-- COMPONENT: name -->` comment markers. Read each file before use.

- **Button** → `@components/button.html` — `button-primary`, `button-icon`, `button-with-icon` (uses Bootstrap 5 button properties: `1px` border, `1.5` line-height, `0.15s ease-in-out` transitions on color/background/border/shadow, `0.25rem` focus ring, inset active shadow, and `0.38` disabled opacity, paired with Finventory colors and `8px` radius)
- **Card** → `@components/card.html` — `card-elevated`, `card-action`, `card-interactive`, `card-interactive-2`
- **Chip** → `@components/chip.html` — `chip-action`, `chip-input`, `chip-with-icon`
- **Input Field** → `@components/input-field.html` — `input-field-text`, `input-field-icon`
- **Table** → `@components/table.html` — `table-standard`, `table-interactive`, `table-selectable`

## Do's and Don'ts

- **Do** use `tabular-nums` on every currency amount, percentage, quantity, and date column.
- **Do** pair semantic colors with explicit `+`/`-` signs, status pills, or icons.
- **Do** keep desktop tables compact and scannable, and convert them to date-grouped cards/lists on mobile.
- **Don't** use background gradients, gradient text, decorative illustrations, or filler KPI cards.
- **Don't** imply live market prices for manually updated holdings—always show price update age.
- **Don't** use `backdrop-blur` glassmorphism or heavy drop shadows on standard cards.
