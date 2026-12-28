<!-- SECTION: DESIGN.THEME -->
# Design system and theme

Keywords: theme, accent, light, dark, typography, SCSS, Bootstrap, tokens, color, styling

Status: Stage 3 direction approved; M01-T04 reviewed Stitch foundation merged in PR #12. M01-T05 implements the application shell and sign-in screen; M01-T06 adds onboarding and initial settings. The design is Material You-inspired, mobile-first and adaptive.

| Element | Treatment |
| --- | --- |
| Typography | Red Hat Text for headings and KPIs, Instrument Sans for body, tables and forms. Both are locally bundled variable fonts via Fontsource (SIL OFL 1.1). Apply tabular numerals. Source Code Pro is reserved for a justified future use. |
| Brand and accent | Deep teal (#005151 light / #87D4D3 dark), coordinated tonal surfaces and custom hex accents with contrast-adjusted variants |
| Light surfaces | Canvas #F4FBFA, white cards, text #161D1D, outline variant #BEC9C8 |
| Dark surfaces | Canvas #0E1515, cards #090F10, text #DDE4E3, outline variant #3F4948 |
| Semantics | Income and positive returns in green, expenses and losses in red, upcoming/warning in amber. Include signs, labels and accessible chart patterns where needed. |
| Components | Bootstrap-based forms, buttons, cards, drawers, modals, dropdowns, nav, tables and toasts styled with shared SCSS variables |
| Spacing and shapes | 4/8 px spacing scale, 16–24 px card padding, 12–18 px card radii and consistent 44–48 px tap targets |
| Iconography | Lucide outline icons via @lucide/vue; account/category picker follows its module |
| Charts | ECharts with restrained colors, clear labels, interactive legends, tooltips and equivalent textual or tabular summaries |
| Motion | 100 ms interaction, 220 ms surface enter and 150 ms exit tokens; respect reduced-motion settings |
| Layout | Desktop left sidebar and top context actions. Mobile bottom navigation, scrollable content, contextual app bar and add-transaction floating action button. |

Approved styling conventions centralize typography, color, spacing, border radius and theme tokens in `frontend/src/styles/`:

```text
styles/
├── abstracts/
│   ├── _variables.scss
│   └── _mixins.scss
├── themes/
│   ├── _light.scss
│   └── _dark.scss
├── _bootstrap.scss
├── _global.scss
└── main.scss
```

Customize Bootstrap using supported SCSS variables and CSS custom properties. Use CSS variables for runtime accent changes, maintain light/dark/system theme support and keep feature-specific styles in their components where practical. Translate reviewed Stitch designs into reusable Vue components using Bootstrap and SCSS.

The foundation includes `main.scss`, variables, light/dark token files, Bootstrap integration and global styles. The 48 color roles in each theme are extracted from the reviewed Markdown. Bootstrap compile-time configuration lives in `_bootstrap.scss`; runtime CSS custom properties map to Bootstrap colors, surfaces, states and focus. Apply `data-bs-theme` to the document root through `useAppearance()`. The controller supports light, dark and system media changes, and persists only appearance mode and validated hex accent in `finventory.appearance` localStorage. Custom accents are adjusted towards black or white to target a 7:1 contrast ratio on representative tonal surfaces and retain readable interaction states. Resetting the accent restores the exact Stitch tokens. M01-T06 applies the authenticated preferences response on session restoration and each confirmed save. Deep teal (#005151) uses the original light/dark tokens. Sign-out and expiry reset the authenticated appearance.

Use standard Bootstrap primitives and shared components in `frontend/src/components/ui/` for icons, native modal dialogs, conditional empty/loading/error feedback, toast messages and currency presentation. `frontend/src/utils/formatters.ts` provides en-IN Intl presentation, INR defaults, foreign currency codes, timezone-independent business dates and timezone-aware timestamps (Asia/Kolkata default). Financial calculations remain authoritative on the backend. The test-only fixture `frontend/tests/visual.html` is available through Vite's development server for responsive verification. Add `_mixins.scss` when reusable mixins are needed.
<!-- END_SECTION: DESIGN.THEME -->

<!-- SECTION: DESIGN.NAVIGATION -->
# Responsive navigation and layout

Keywords: navigation, sidebar, mobile, bottom tabs, FAB, safe areas
Dependencies: DESIGN.THEME

M01-T05 implements an adaptive CSS Grid shell with a 240px sidebar and 64px contextual header at Bootstrap xl (1200px), a 76px icon rail from md (768px) through lg, and a brand app bar and five-item bottom navigation below md. Header and navigation remain in the viewport while the main region scrolls independently. Mobile uses dynamic viewport height and safe-area insets. Desktop destinations are Dashboard, Transactions, Accounts, Budgets, Goals, Investments, Debts, Reports, Categories, Data Management and Settings. Mobile primary tabs are Home, Activity, Accounts, Plan and More. Plan groups Budgets and Goals; More contains Investments, Debts, Reports, Categories, Data Management and Settings. The navigation registry establishes route paths and identifies available destinations. Data management has its own route and appears in the sidebar and mobile More menu. Plan and More expose their groups in accessible native dialogs. The login and shell reuse the appearance controller and Bootstrap-corrected reference shapes. M03-T08 replaces the initial authenticated welcome with FEATURE.DASHBOARD.OVERVIEW. M01-T06 presents regional and theme choices in AuthLayout before dashboard access. Settings follows the reviewed profile/regional and appearance cards, side by side on wide screens and stacked on phones. Financial widgets and the add-transaction FAB follow their modules; the future FAB remains clear of bottom navigation and safe areas.
<!-- END_SECTION: DESIGN.NAVIGATION -->

<!-- SECTION: DESIGN.SCREENS -->
# Application screen inventory

Keywords: screens, login, dashboard, transactions, accounts, categories, budgets, goals, investments, debts, reports, settings, import
Dependencies: DESIGN.NAVIGATION

| Area | Screens and supporting UI |
| --- | --- |
| Login and onboarding | Google Sign-In, authentication progress/error, welcome and currency/timezone preferences, first-account setup |
| Dashboard | Dashboard, account/currency/date range selector, dashboard widget customization, upcoming-items panel, notifications |
| Transactions | Activity list, transaction details, add/edit/duplicate form, transfer/refund/repayment form states, upcoming list and mark-paid confirmation, calendar or ranged view, advanced filters, suggestions, bulk actions, recurring schedule and subscription detail/editor |
| Accounts | Account overview, account detail/history, add/edit account, archive confirmation, transfer sheet |
| Categories | Income/expense category management, add/edit category and subcategory, icon/color picker, reorder and archive actions |
| Budgets | Budget overview, budget detail with spending, add/edit budget, category-limit editor, period history and warnings |
| Financial goals | Goal overview, goal detail and contribution history, add/edit goal, add contribution/withdrawal/adjustment, completion confirmation |
| Investments | Portfolio overview, asset detail, create asset, buy/sell editor, current-price update, dividend/interest entry, allocation, SIP editor/schedule, investment history |
| Debts | Borrowed/lent overview, debt detail, add/edit debt, repayment/collection form, outstanding balance and history |
| Reports | Analytics overview, report detail, date/account/currency filter sheet, income/expense, category, trends, budget, net worth, goals, investment, subscription and debt reports |
| Settings | Profile, preferences, appearance, currency/rates, categories shortcut, security/biometric lock, notifications, synchronization and connected integrations |
| Data management | CSV and Sheets import source, mapping, preview and duplicate review, import result, export, backup and restore confirmation/results |
| Navigation and system states | Mobile plan/more navigation, install prompt where applicable, external-link transaction preview/confirmation, app lock, loading, empty, error, retry, offline and stale-price/rate indicators |

The screen inventory includes P0, P1 and deferred requirements (CORE.RELEASE_SCOPE). The first design review focuses on the ten screens in the initial requirements. Supporting screens and responsive variants follow using the reviewed design system.
<!-- END_SECTION: DESIGN.SCREENS -->

<!-- SECTION: DESIGN.STITCH -->
# Google Stitch master prompt

Keywords: Google Stitch, master prompt, reference, design, mockup

Status: pending generation and review.

Copy the following prompt into Google Stitch as the initial project brief. Request individual screen variants using the approved tokens, navigation and component patterns after reviewing the first generation.

```text
Design an original, premium, practical personal finance application called Finventory. It is a real working product for individuals who track bank accounts, cash, digital wallets, credit cards, investments, debts, budgets and savings goals. Produce a cohesive responsive UI system across mobile, tablet and desktop. The primary audience is Indian users, with INR (₹) as the initial currency and support for multiple currencies. Show realistic values with Indian number grouping where appropriate. The product should feel calm, trustworthy, clear and contemporary.

Use Material You-inspired tonal surfaces, gentle rounding, purposeful elevation and accessible contrasting colors. Begin with a deep teal primary accent, an off-white light background, white cards, charcoal text and a coordinated dark theme. Use a readable modern sans-serif with tabular figures. Positive and negative amounts need distinct colors, symbols and labels. Use Lucide-style outline icons, restrained chart colors and spacious layouts. Avoid gradients, decorative illustrations, filler cards, excessive animations and unnecessary headings. Keep density practical for repeated financial tasks.

Build a shared design system with typography, spacing, color roles, light/dark variants, buttons, form controls, segmented controls, filter chips, transaction rows, account cards, progress indicators, status pills, dialogs, mobile bottom sheets, navigation and chart styling. All touch targets should be comfortable and all text and actions accessible. Use labeled fields, clear validation and descriptive empty states.

Desktop layout at approximately 1440px uses a compact persistent left sidebar with the Finventory wordmark and navigation to Dashboard, Transactions, Accounts, Budgets, Goals, Investments, Debts, Reports and Settings. Place context filters, notifications and profile actions in the top bar. Use an adaptive grid, compact tables, restrained card elevation and generous reading space.

Mobile layout at approximately 390px uses an app bar, safe-area-aware bottom navigation with Home, Activity, Accounts, Plan and More, and an add-transaction floating action button on overview screens. Plan groups Budgets and Goals, while More opens additional destinations. Use one-column scrollable content, bottom sheets for focused filters and actions, and adaptive table-to-list layouts. Tablet adjusts the grid and navigation naturally. Keep the same design language, content and actions across platforms.

Generate these ten key screens as a consistent initial design set. Supply distinct desktop and mobile variants for each where appropriate. Show a representative populated state and define the most relevant loading, empty and error states.

1. Login. Center a simple Finventory identity and Google sign-in button, short purpose statement and unobtrusive privacy information. Include a sign-in progress and retry/error state. New users can set currency/timezone and create their first account after authentication.

2. Dashboard. Show total account balance and net worth as distinct headline figures, reporting currency, account filter and time range. Present income and expenses, a cash-flow chart, category spending breakdown, recent transactions with dates and account labels, budget progress, goals, investment summary and upcoming payments/subscriptions. Include a dashboard customization affordance. Establish a clear reading hierarchy with the most important numbers visible near the top. Use compact expandable summaries on mobile.

3. Transactions. Include total income and spending for the date filter, search, date/account/category/type/tag/amount filters, a compact date-grouped feed on mobile and an accessible table on desktop. Show transaction title, icon, account/category, amount, status and tags. Transfers, refunds and upcoming payments should be visibly distinguishable. Include contextual row actions, multi-select, and reachable edit, duplicate, delete, mark-paid and collection actions. Design discoverable mobile swipe/long-press alternatives with ordinary visible actions.

4. Add/Edit Transaction. Design a focused mobile full-screen form and desktop dialog or detail panel. Include transaction kind (expense, income, transfer, upcoming, refund, debt-related), amount and currency, accounts, date, title with suggestions, category/subcategory, notes, tags and optional budget/goal association. For a transfer, expose source and destination amounts and FX when necessary. Include recurrence, pending/posting status, mandatory-field validation, save/cancel and a clear confirmation for transactions prefilled by external links.

5. Accounts. Show overall balance, grouped accounts (bank, cash, wallet, credit card, investment), individual balances and currencies, icons and colors. Expose account creation, transfer, account history and edit/archive actions. Account detail includes date-filtered transactions, balance, opening information and a credit card's signed liability where applicable. Give clear empty state and form examples.

6. Budgets. Present current period, spending and remaining amounts, utilization bars, overall/category limits, approach-to-limit warnings and exceeded states. Include period selector/history, create/edit budget, recurrence and detailed associated transactions. Use absolute values as well as percentages so users can understand overspend.

7. Financial Goals. Show savings and spending goals with progress, target dates, current and target amounts, and completion state. Provide goal creation/edit, contribution and withdrawal actions, contribution history and explicit linked-transaction information. Use a consistent progress visual system.

8. Investments. Design portfolio current value, invested amount, realized/unrealized gain and percentage, asset allocation, holdings list with quantity, acquisition cost, latest price, current value and price update age. Include asset detail, buy/sell, manual price updates, dividend/interest, SIP and transaction history entry points. Show clear unavailable-return and stale-price states. Use reasonable representative equity, mutual fund, gold and fixed-income holdings.

9. Reports. Create a filterable analytics overview with income vs expenses, category spending, monthly/yearly trends, budget utilization, net worth, goals, investment performance/allocation, subscription costs and debts. Use interactive chart affordances, legends, labeled axes, selection and drill-down, with textual totals and data availability states. Show how an account and time-range filter apply consistently across the reports.

10. Settings. Group profile, reporting currency and timezone, theme (light/dark/system), accent color, categories, notifications, security and app lock, sync, Google integrations, import/export, manual and Drive backup/restore, and about. Show clear connection and last-sync states, actionable error messages, and confirmation for sensitive operations.

Use one internally consistent sample user and realistic financial data throughout. Keep posted and pending amounts separate. Show debt liabilities, account transfers, savings progress and investment purchases with their own semantics. Provide clear currency labels when currencies differ. Do not imply live prices or rates for manually entered values.

The designs will be implemented with Vue 3, TypeScript, Bootstrap 5, SCSS, Vue Router, Lucide Icons and Apache ECharts. Provide inspectable layouts with reusable component patterns, consistent design tokens and responsive behavior. Any generated code is only a visual reference. Make the design original and achievable within the shared frontend for web, Android and Electron.
```
<!-- END_SECTION: DESIGN.STITCH -->

<!-- SECTION: DESIGN.REVIEW -->
# Design workflow and references

Keywords: Stitch, review, design reference, responsive, accessibility
Dependencies: DESIGN.THEME

- Review the ten initial screens at mobile and desktop sizes. Confirm visual hierarchy, navigation, currency formatting, transaction form completeness, the distinction between posted and upcoming data, contrast and component reuse.
- Generate focused prompts for each subsequent module using the approved reference system. Capture screenshots or exported views in the design reference set, naming their screen and viewport.
- Map reference components to Bootstrap and SCSS, Vue form controls and ECharts options. Derive a shared token set from the accepted designs before building screens.
- Verify real populated, loading, empty, error, invalid form and long-data states, mobile safe areas, keyboard access and contrast as each screen is implemented.

The owner supplied the reviewed Stitch export in M01-T04. Its unchanged Markdown, 20 screenshots (ten desktop/mobile pairs) and 20 generated HTML files live under `design-references/stitch/stitch_finventory_personal_finance_system/`, outside the frontend build. The source Markdown is `finventory_design_system.md`; use approved project requirements/decisions first, then reviewed Markdown, screenshots, and generated HTML for supplementary reference. The generated HTML has inconsistent rounding corrected in actual Bootstrap styles. The reference Markdown mentions component HTML sticker sheets absent from this export; use the available references.

The master prompt remains unchanged. Apply approved P0/P1 priorities, web-first scope, voiding semantics, localization, privacy and backup policies. Sensitive account/card/folio identifiers and deferred Google Drive/biometric locking are excluded from implementation. Reference values are synthetic; implement real conditional states and feature rules in the corresponding modules.

M02-T02 adapts the reviewed Accounts list, signed positions and history to the protected Vue shell, using the shared dialog for supporting actions. The desktop panel becomes a dedicated detail view below 1200px. Captures use synthetic data in TASK-016 of the external evidence pack.

M02-T03 derives Categories from the reviewed Accounts cards, Add/Edit Transaction selectors and Settings forms. The protected view groups subcategories, uses labelled Lucide actions and the shared dialog, and loads all pages for each selected type. Synthetic phone, tablet and desktop captures are in TASK-017.

M02-T04 adapts the reviewed Transactions and Add/Edit Transaction references into history rows, a keyboard-accessible details dialog and a responsive add form. The protected Activity destination uses the existing shell, amount formatter and theme tokens. See TASK-019 for synthetic browser captures.

M03-T01 uses the reviewed mobile and desktop transaction type controls and history rows. Pair labels and directional amounts distinguish transfers and card repayments across themes. See TASK-021.

M02-D06 (remaining screens): reuse the reviewed desktop and mobile Accounts, Transactions and Add/Edit Transaction references. Derive supporting screens from these patterns. Use the responsive shell, shared components and Bootstrap radii. Enable navigation and actions only as their workflows ship, including editing in M03.

Verify accessible loading, empty, validation, error and retry states at 390, 768 and 1440 CSS pixels in light, dark and system modes. Check currency grouping per CORE.FINANCE. Apply DECISION.PRIVACY to forms, captures and evidence. Use synthetic data for demos and verification.

M03-T05 and M03-T06 reuse the reviewed Transactions search and filters and Add/Edit Transaction tags in the existing responsive view and dialog. Duplicate opens the creation form with editable fields. Inline tag management uses a separate delete confirmation. See TASK-025 for synthetic viewport checks. M03-D11 supersedes suggestions in the original design prompt.

M03-T08 implements the reviewed dashboard desktop and mobile hierarchy in the protected shell. Summary cards stack on narrow screens. Paired income/expense bars and category bars use a signed zero axis with accessible exact amounts. Recent and outstanding activity open transaction details. Account rows show actual and projected balances. See TASK-026 for synthetic captures.

M04-T01 adapts the reviewed account cards and activity history under Plan. Monthly limits and savings targets share currency formatting, labelled progress, responsive cards and modal forms. Archived savings history stays accessible. Synthetic mobile, tablet and desktop captures are in TASK-027.
M04-T02 adapts the reviewed Reports mobile and desktop controls, summary cards and chart grid to the approved cash flow and budget scope. Shared signed bars, the expandable amounts table and budget cards expose exact amounts. See TASK-028 for responsive checks.

M05-T01 adapts the reviewed Investments desktop and mobile examples to the protected application shell, manual KPI cards, accessible allocation, holding details and history. Reuse the shared dialog, posting picker and amount formatters. See TASK-029 for synthetic viewport evidence.

M05-T02 adapts the reviewed account cards, transaction history, selectors and shared planning dialog to debt balances. On mobile use More to reach Debts. History shows original units and signed settlement cash. See TASK-030 for synthetic responsive evidence.

M06-T01 extends the reviewed Transactions and Add/Edit Transaction layouts with Upcoming & recurring, a shared rule editor and schedule history. The header bell opens reminder settings, unread actions and links to existing details. TASK-031 records synthetic owner evidence at 320, 390, 768 and 1440 CSS pixels.
<!-- END_SECTION: DESIGN.REVIEW -->
