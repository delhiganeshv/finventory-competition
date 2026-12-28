<!-- SECTION: FEATURE.DATA_MANAGEMENT.IMPORT_EXPORT -->
# Import and export

Keywords: CSV, Google Sheets, import, export, column mapping, duplicates, preview, validation
Dependencies: CORE.VALIDATION, FEATURE.TRANSACTIONS.LOGIC

Status: implemented in M06-T02 (#55). The Data management destination offers the template, all transactions, file preview and confirmation. Open it from the sidebar or mobile More menu. Transactions exports all matching pages. Reports exports the selected dates and currency, monthly activity, net category expenses and overlapping full-month budgets. The APIs reuse TransactionService.history and ReportService.report. A CSV export is a report. Use JSON for full-fidelity recovery.

## CSV v1

Use comma-separated UTF-8 (optional BOM), double quotes for commas or line breaks and doubled quotes for literal quotes. Map columns by the eight unique header names in any order. Keep an empty final field for optional notes. Example for an existing USD account and expense category:

```csv
date,type,account,category,amount,currency,title,notes
2025-01-02,EXPENSE,Workshop,Groceries,4.75,USD,Fresh fruit,"Market, Saturday"
```

- Use YYYY-MM-DD from account opening through the owner's current date, INCOME or EXPENSE, positive plain decimal amounts in the account's precision and the exact ISO code. Use unique active names within the owner's workspace and category type. Enter a title of up to 120 characters and notes of up to 1,000. Avoid sensitive identifiers.
- Upload the raw file to POST `/api/v1/data/preview` as text/csv. Check errors by record number (header is record 1). Invalid values block the row. Invalid encoding, headers or unreadable quoting block the upload. No records are posted at preview.
- Review possible duplicates by account, date, type and exact amount against posted history and earlier file rows. They start unchecked. POST the identical bytes to `/api/v1/data/import` with the preview token, selected row numbers and explicit duplicates list. The server repeats validation and normal transaction posting in one transaction. An owner-specific V14 receipt prevents repeating a confirmed preview. Refresh history after an uncertain result.
- GET `/api/v1/data/template.csv`, `/api/v1/data/transactions.csv` and `/api/v1/data/reports.csv` require a session. Mutations also require CSRF. CSV uses RFC 4180 quoting, explicit currency, exact decimal text and an apostrophe prefix for potentially executable text. Existing filters, date boundaries, classifications and separate currencies apply.
- Defaults are 512 KiB and 500 records (DATA_CSV_BYTES, DATA_CSV_ROWS). Configure limits with the Render memory and database connection budget in mind. Google Sheets remains deferred.

<!-- END_SECTION: FEATURE.DATA_MANAGEMENT.IMPORT_EXPORT -->

<!-- SECTION: FEATURE.DATA_MANAGEMENT.BACKUP_SYNC -->
# Backup, restore and synchronization

Keywords: backup, restore, Google Drive, sync, devices, offline, privacy
Dependencies: CORE.VALIDATION

Status: M06-T02 (#55). D7 and M06-D04 allow full restore only into an empty financial workspace. Onboarding preferences and the exact untouched starter category set are eligible. Any custom or edited category or existing financial collection blocks restoration. Keep using the shared online backend. Google Drive, offline synchronization and merge remain deferred.

## Version 1 JSON

GET `/api/v1/data/backup.json` takes a repeatable-read snapshot. Store the plaintext download privately. It contains notes, names and financial history. The server processes uploads in memory. It stores import receipts and the financial records the owner confirms. Keep credentials, tokens, external identity, ownership, session material, idempotency keys, fingerprints and caches outside the document.

The root requires `format` = `finventory`, integer `version` = 1, `exportedAt` as an ISO instant, `data` as the object below, and `balances` mapping each account's document ID to its exact posted signed balance. Every collection is an array, including exactly one user preferences row. Each field below must be present. Starter or customized categories must be included, even for a workspace without postings. Use PostgreSQL textual scalars or JSON null, exact decimal strings, ISO dates, UTC timestamps and table-local positive ID strings. References point to earlier records, including parent categories and original expenses. Keep ordering intact for history replay. Related IDs resolve only through this document's mapping. Notification kind selects the target collection. Removed budget targets have no live reminder link.

| Collection | Fields |
| --- | --- |
| `user_preferences` | reporting_currency, timezone, appearance, accent, lead_days, budget_percent |
| `accounts` | id, name, type, currency, icon, color, credit_limit, archived, version, created_at, updated_at |
| `categories` | id, name, type, parent_id, icon, color, archived, version, created_at, updated_at |
| `tags` | id, name |
| `budgets` | id, month_start, category_id, currency, amount, version |
| `savings_goals` | id, name, description, currency, target, target_date, archived, version |
| `goal_entries` | id, goal_id, entry_date, kind, amount |
| `exchange_rates` | id, source, target, effective_date, rate |
| `investments` | id, version, name, symbol, asset_type, currency |
| `investment_prices` | id, investment_id, price_date, price |
| `debts` | id, borrowed, title, counterparty, currency, principal, start_date, due_date, version |
| `recurring_rules` | id, title, kind, account_id, currency, destination_id, destination_currency, category_id, amount, start_date, end_date, frequency, next_date, last_date, automatic, state, version, problem, retry_at |
| `transaction_events` | id, kind, status, amount, currency, transaction_date, title, category_id, notes, version, created_at, updated_at, expected_date, original_expense_id, destination_currency, destination_amount, applied_rate, reporting_currency, reporting_rate, investment_id, asset_currency, quantity, unit_price, fees, trade_amount, debt_id, principal, interest, cash_interest, rule_id, scheduled_date, posting_issue |
| `account_effects` | id, transaction_id, account_id, signed_amount, currency |
| `transaction_tags` | transaction_id, tag_id |
| `notifications` | id, kind, entity_id, due_date, title, message, seen, dismissed |

The checkout contains the matching projection in BackupService.SCHEMA and the defaults in V14. The current implementation imports in parent-first order and validates canonical scalar values against PostgreSQL. Preserve the exported scale, spelling, time zone and ordering when archiving a file. Detached reminders for removed budgets are omitted during insertion. Preview and commit reject unsupported fields or versions, owner IDs and foreign links that cannot be remapped. Confirmation also checks that the reviewed bytes match.

## Restore

1. Save a current backup first. Select a trusted v1 file in Data management. The default limits are 8 MiB and 30,000 total records (DATA_BACKUP_BYTES and DATA_BACKUP_ROWS). The download applies the same limits.
2. POST the original application/json bytes to `/api/v1/data/restore/preview`. The server validates the version, closed field lists, relationships and balances in a rollback-only trial. Inspect the collection counts. The preview consumes database sequence values. No preview records survive.
3. Confirm the target workspace. POST the exact same bytes to `/api/v1/data/restore` with `confirmed=true` and the returned owner/file token. Recheck eligibility under owner and preference locks. Replace untouched starter categories and apply saved financial, display and reminder settings. Preserve the current login and onboarding state. Assign fresh IDs and operation keys. Recreate dependent links in the same transaction.
4. Verify ledger effects, opening dates, signed posted balances, refund capacity, debt cash and principal, asset settlements and holdings, goal totals and recurring cursor/history. Restored rule dates, occurrence links and uniqueness retain the processing cursor. Reminder scanning recomputes its check time. Automatic rules can resume on the next scheduled run. Any validation, write or replay failure rolls back the transaction. Open the restored dashboard to refresh settings.

The format provides consistency checks. Its contents are editable by anyone with the file. Only restore a file you trust.

<!-- END_SECTION: FEATURE.DATA_MANAGEMENT.BACKUP_SYNC -->
