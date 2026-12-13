# SupperPOS Progress Log

## Phase Status Overview

| Phase | Name | Status | Notes |
|---|---|---|---|
| 1 | Project foundation | Done | 25-module Gradle setup, convention plugins, Hilt, M3 theme, adaptive nav shell, ktlint, detekt, CI |
| 2 | Core data layer | Done | `MoneyFormatter`, `UuidV7`, domain models, 49-entity Room + SQLCipher + FTS4 DB, v1 schema & migration test, DataStore, offline-first repos + Outbox, sample seeder |
| 3 | Auth, onboarding, staff & PIN | Next | Firebase Auth business registration, setup wizard, device registration, PIN hashing & offline lock, PermissionChecker & manager override |
| 4 | Products & categories | Pending | |
| 5 | Sales checkout (core POS) | Pending | |
| 6 | Printing | Pending | |
| 7 | Inventory, purchases, suppliers, customers' due, expenses | Pending | |
| 8 | Sync engine & cloud | Pending | |
| 9 | Reports & dashboard | Pending | |
| 10 | Restaurant mode (optional) | Pending | |
| 11 | Polish & release | Pending | |

---

## Phase 1 — Project foundation (Completed 2026-12-13)
- **What was built:**
  - 25-module Gradle architecture, convention plugins, Material 3 design system (`#0F766E` / `#F59E0B`), adaptive phone/tablet shell, Timber + StrictMode, detekt, ktlint, GitHub Actions CI.
- **Tests covering Phase 1:**
  - Unit tests: 6 passed, 0 failed (`MoneyTest`: 4; `SupperPosNavigationTest`: 2).
  - Connected instrumented tests: 3 passed, 0 failed (`SupperPosAppInstrumentedTest`: 1; `SupperPosShellUiTest`: 2).

## Phase 2 — Core data layer (Completed 2026-12-13)
- **What was built:**
  - `:core:core-common`: `UuidV7` (RFC 9562 time-ordered UUID v7), `TimeProvider`, `MoneyFormatter` (BDT Lakh/Crore `SOUTH_ASIAN` + `INTERNATIONAL` grouping + Bangla digits `০–৯`).
  - `:core:core-model`: `Permission`, `RolePresets`, `SyncMetadata`, `OutboxItem`, `SyncConflictRecord`, `AuditLog`, `Business`, `Branch`, `Device`, `Role`, `StaffUser`, `Category`, `Brand`, `UnitOfMeasure`, `TaxRate`, `Product`, `ProductVariant`, `ProductBarcode`, `StoreSetting`.
  - `:core:core-database`: 49-entity Room schema (`SupperPosDatabase` v1, exported schema `1.json`) with foreign keys & indexes, `ProductFtsEntity` (`@Fts4`), `SupperPosConverters` & `SupperPosCatalogConverters`, `DatabasePassphraseProvider` (Android Keystore AES-GCM wrapping a 256-bit SQLCipher passphrase), `OrganizationDao`, `CatalogMetadataDao`, `ProductDao`, `StockLedgerDao`, `OutboxDao`, `AuditLogDao`, `SyncConflictDao`, and Hilt `DatabaseModule`.
  - `:core:core-datastore`: `AppPreferencesDataSource` (session context, localization, security, sync cursors) + `DatastoreModule`.
  - `:core:core-data`: `TransactionRunner` (`RoomTransactionRunner`), repository interfaces, offline-first Room + transactional Outbox implementations (`OfflineFirstBusinessRepository`, `OfflineFirstStaffRepository`, `OfflineFirstCatalogRepository`, `OfflineFirstSettingRepository`, `OfflineFirstOutboxRepository`, `OfflineFirstAuditLogRepository`), `SampleDataSeederImpl` (all 6 `BusinessType`s with Bangla + English items and opening stock), and Hilt `DataModule`.
- **Tests covering Phase 2:**
  - Unit tests (`./gradlew testDebugUnitTest`): **20 passed, 0 failed, 0 skipped**:
    - `MoneyTest`: 4 passed (`core-common`)
    - `MoneyFormatterTest`: 4 passed (`core-common`)
    - `UuidV7Test`: 1 passed (`core-common`)
    - `RolePresetsTest`: 3 passed (`core-model`)
    - `AppPreferencesDataSourceTest`: 1 passed (`core-datastore`)
    - `OfflineFirstCatalogRepositoryTest`: 4 passed (`core-data`)
    - `SampleDataSeederTest`: 1 passed (`core-data`)
    - `SupperPosNavigationTest`: 2 passed (`app`)
  - Connected instrumented tests (`emulator-5554`, API 37): **8 passed, 0 failed, 0 skipped**:
    - `:core:core-database:connectedDebugAndroidTest`: 5 passed (`SupperPosDatabaseMigrationTest`: 1; `SupperPosDaoTest`: 4 covering FTS4 EN/BN/SKU/barcode search, transactional Outbox rollback, stock ledger sum, and SQLCipher + Keystore reopen)
    - `:app:connectedDebugAndroidTest`: 3 passed (`SupperPosAppInstrumentedTest`: 1; `SupperPosShellUiTest`: 2)
  - Verification commands: `assembleDebug`, `testDebugUnitTest`, `lintDebug`, `detekt`, `ktlintCheck`, `:core:core-database:connectedDebugAndroidTest`, `:app:connectedDebugAndroidTest` all passed.
- **Known issues / notes:**
  - Gradle workers capped at `org.gradle.workers.max=2` and `-Xmx2048m -XX:MaxMetaspaceSize=512m` in `gradle.properties` for stable memory usage alongside the Android emulator on Windows.
- **Next step:**
  - Begin **Phase 3 — Auth, onboarding, staff & PIN**: PBKDF2/Salted PIN hashing, `PermissionChecker`, manager PIN override dialog, business registration (Firebase Auth behind `AuthRemoteDataSource`), onboarding setup wizard, device registration, offline PIN lock & auto-lock, and staff/role management UI.
