<!-- SECTION: DESIGN.THEME -->
# Design system and theme

Keywords: theme, accent, light, dark, typography, SCSS, Bootstrap, tokens, color, styling

Status: design direction approved in Stage 3. Google Stitch generation/review and final design tokens remain pending. Requested design is original, Material You-inspired, mobile-first and adaptive, with light, dark and system themes, custom accent colors, reusable components, accessible navigation and forms, interactive charts, meaningful states, lightweight animation and consistent spacing.

| Element | Proposed treatment |
| --- | --- |
| Typography | Inter or a comparable legible sans-serif, with tabular numerals for balances, prices and reports |
| Brand and accent | Deep teal as the initial accent, coordinated tonal surfaces and selectable accessible alternatives |
| Light surfaces | Warm off-white background, white cards, dark charcoal text, subtle dividers |
| Dark surfaces | Deep slate background, gently elevated charcoal surfaces, high-contrast text and softer accent tone |
| Semantics | Income and positive returns in green, expenses and losses in red, upcoming/warning in amber. Include signs, labels and accessible chart patterns where needed. |
| Components | Bootstrap-based forms, buttons, cards, drawers, modals, dropdowns, nav, tables and toasts styled with shared SCSS variables |
| Spacing and shapes | 4/8 px spacing scale, 16–24 px card padding, 12–18 px card radii and consistent 44–48 px tap targets |
| Iconography | Lucide outline icons and an account/category icon picker |
| Charts | ECharts with restrained colors, clear labels, interactive legends, tooltips and equivalent textual or tabular summaries |
| Motion | Brief purposeful transitions for navigation, filtering, sheets and feedback, respecting reduced-motion settings |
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

The foundation includes `main.scss`, variables, light/dark token files, Bootstrap integration and global styles. The initial shell follows the system color scheme. User theme preferences and runtime accent controls will be integrated with settings. Exact colors and token values remain provisional until Stitch design review. Add `_mixins.scss` only when reusable mixins are needed.
<!-- END_SECTION: DESIGN.THEME -->

<!-- SECTION: DESIGN.NAVIGATION -->
# Responsive navigation and layout

Keywords: navigation, sidebar, mobile, bottom tabs, FAB, safe areas
Dependencies: DESIGN.THEME

Approved navigation uses a desktop sidebar and mobile bottom navigation. Proposed desktop navigation groups are Dashboard, Transactions, Accounts, Budgets, Goals, Investments, Debts, Reports and Settings. Mobile primary tabs are Home, Activity, Accounts, Plan and More. Plan groups Budgets and Goals. More contains Investments, Debts, Reports, Categories, Data Management and Settings. A global add-transaction FAB is present on appropriate overview screens and remains clear of bottom navigation and safe areas.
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

Approved Stitch reference links and screenshots are pending generation. The master prompt remains unchanged; apply the approved P0/P1 priorities, web-first platform scope, voiding semantics and privacy rules when reviewing or refining generated references. Use only synthetic data in design references.
<!-- END_SECTION: DESIGN.REVIEW -->
