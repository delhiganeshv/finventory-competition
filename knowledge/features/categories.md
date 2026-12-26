<!-- SECTION: FEATURE.CATEGORIES.OVERVIEW -->
# Income and expense categories

Keywords: categories, subcategories, income, expense, icons, colors, ordering, archive

M02-T01 implements category persistence, parent ownership and type checks, and name uniqueness (ARCH.DATABASE). M02-D03 management workflows are planned for P0. Initialize defaults once per owner, including existing M01 users. Defaults are ordinary owner-scoped categories. Renaming or archiving them must never trigger reseeding.

- **Income** — Salary, Business, Freelance, Interest, Gifts, Other income.
- **Expenses** — Food & Dining, Groceries, Transport, Housing & Utilities, Shopping, Health, Education, Entertainment, Travel, Other expenses.

Allow custom categories, renaming, icon/color changes and parent reassignment. Type is immutable. Enforce case-insensitive name uniqueness within each owner, type and parent, including at the root. Allow one level of subcategories. Parent and child must share owner and type. Reject cycles and deeper trees, including moves that would place existing children too deep.

Block archival of a parent with active children. Restore a subcategory only under an active parent. Preserve transaction references on archive. Transactions can select a parent or child. For each parent, count direct transactions and those of its children once each. Use the current hierarchy and names for historical classification without versioning. Budget matching and reporting use these classifications. Reordering and management refinements remain follow-on work.
<!-- END_SECTION: FEATURE.CATEGORIES.OVERVIEW -->
