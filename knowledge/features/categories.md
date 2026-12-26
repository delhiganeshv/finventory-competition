<!-- SECTION: FEATURE.CATEGORIES.OVERVIEW -->
# Income and expense categories

Keywords: categories, subcategories, income, expense, icons, colors, ordering, archive

M02-T03 implements M02-D03 in CategoryService and frontend/src/features/categories/. Flyway V5 backfills existing preferences. UserIdentityService.provision seeds new users within the sign-in transaction. Each owner can change or archive any default. The private initialization marker survives later sign-ins, even with zero active categories (ARCH.DATABASE).

- **Income** — Salary, Business, Freelance, Interest, Gifts, Other income.
- **Expenses** — Food & Dining, Groceries, Transport, Housing & Utilities, Shopping, Health, Education, Entertainment, Travel, Other expenses.

Create income or expense roots and direct subcategories. Names are stripped, limited to 80 characters and unique ignoring case within owner, type and parent, including archived siblings and roots. Type is fixed. Edit name, Lucide icon, colour and parent. Move a leaf to the top level or to an active root of the same owner and type. Any child, even archived, keeps its parent at the top level. Reject self-parenting, cycles and deeper nesting.

Archive children before their parent. Restore the parent first or move an archived child to an eligible location before restoration. Archival preserves metadata, identifiers and existing transaction links. The protected Categories destination in the desktop sidebar and mobile More group provides expense and income lists, grouped children, forms, archive confirmation and an archived view with restore. The client reads all pages before grouping and presenting parent choices.

M02-T04 will allow direct classification by an active root or child. Reassignment changes the current classification of historical records. Future budgets and reports must use current names and hierarchy, counting direct parent transactions and each child's transactions exactly once. Reordering, historical versions, bulk actions and merging remain outside M02-T03.
<!-- END_SECTION: FEATURE.CATEGORIES.OVERVIEW -->
