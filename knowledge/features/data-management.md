<!-- SECTION: FEATURE.DATA_MANAGEMENT.IMPORT_EXPORT -->
# Import and export

Keywords: CSV, Google Sheets, import, export, column mapping, duplicates, preview, validation
Dependencies: CORE.VALIDATION, FEATURE.TRANSACTIONS.LOGIC

Status: planned. Import CSV and Google Sheets transactions with column mapping, preview, validation and duplicate detection. Export transactions to CSV. CSV mapping, preview, validation, duplicate review and export are proposed core. Google Sheets import is requested follow-on work.

Proposed workflow: choose source, map ambiguous columns, preview row-level validation failures and duplicate candidates, allow users to select disposition, then write confirmed records using a unique import operation identifier. Enforce ownership and preserve original amounts/currencies and historical context. Report results and protect import/export against duplicate financial effects. No implementation exists yet.
<!-- END_SECTION: FEATURE.DATA_MANAGEMENT.IMPORT_EXPORT -->

<!-- SECTION: FEATURE.DATA_MANAGEMENT.BACKUP_SYNC -->
# Backup, restore and synchronization

Keywords: backup, restore, Google Drive, sync, devices, offline, privacy
Dependencies: CORE.VALIDATION

Status: planned. Synchronize devices through a common backend and display sync status where necessary. Support Google Drive backup/restore and manual data backup/export. Proposed core is online-first synchronization and manual backup/restore. Drive is requested follow-on. Full offline synchronization is optional.

Proposed approach uses server-authoritative data and minimal local cache. Define backup retention, account deletion and restore conflict behavior before releasing backup integration. Confirm whether Drive/Sheets or offline entry is mandatory for the competition under DECISION.BACKUP_SYNC. No implementation exists yet.
<!-- END_SECTION: FEATURE.DATA_MANAGEMENT.BACKUP_SYNC -->
