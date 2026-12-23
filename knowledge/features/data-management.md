<!-- SECTION: FEATURE.DATA_MANAGEMENT.IMPORT_EXPORT -->
# Import and export

Keywords: CSV, Google Sheets, import, export, column mapping, duplicates, preview, validation
Dependencies: CORE.VALIDATION, FEATURE.TRANSACTIONS.LOGIC

Status: planned. Import CSV and Google Sheets transactions with column mapping, preview, validation and duplicate detection. Export transactions to CSV. CSV mapping, preview, validation, duplicate review, confirmation and export are P1. Google Sheets import is deferred.

Proposed workflow: choose source, map ambiguous columns, preview row-level validation failures and duplicate candidates, allow users to select disposition, then write confirmed records using a unique import operation identifier. Enforce ownership and preserve original amounts/currencies and historical context. Report results and protect import/export against duplicate financial effects. Exclude unsupported sensitive fields, warn users about sensitive identifiers in free text, protect exports and do not retain uploaded files. No implementation exists yet.
<!-- END_SECTION: FEATURE.DATA_MANAGEMENT.IMPORT_EXPORT -->

<!-- SECTION: FEATURE.DATA_MANAGEMENT.BACKUP_SYNC -->
# Backup, restore and synchronization

Keywords: backup, restore, Google Drive, sync, devices, offline, privacy
Dependencies: CORE.VALIDATION

Status: planned. Synchronize devices through a common backend and display sync status where necessary. Support Google Drive backup/restore and manual data backup/export. Online-first synchronization through the shared backend is approved. P1 provides versioned JSON financial backup and atomic restore into accounts without existing financial records. Assign ownership from the authenticated session. Exclude credentials, tokens and application secrets; protect exports and do not retain uploaded files. Google Drive, Sheets and offline synchronization are deferred. Define backup version/schema, retention, account deletion and conflict handling within the approved restore constraint during module design. No implementation exists yet.
<!-- END_SECTION: FEATURE.DATA_MANAGEMENT.BACKUP_SYNC -->
