# SupperPOS Progress Log

## Phase Status Overview

| Phase | Name | Status | Notes |
|---|---|---|---|
| 1 | Project foundation | Done | 25-module Gradle setup, convention plugins, Hilt, M3 theme, adaptive nav shell, ktlint, detekt, CI |
| 2 | Core data layer & Phase 2 Audit | Done | `MoneyFormatter`, `UuidV7`, domain models, 49-entity Room + SQLCipher + FTS4 DB, v1/v2 schema & migration tests, DataStore, offline-first repos + Outbox, sample seeder, Phase 2 `AUDIT.md`, `PricingEngine` refactor, Golden Tests T1–T16 |
| 3 | Auth, onboarding, staff & PIN | Done | Business registration (`AuthRemoteDataSource`), setup wizard, device registration, offline PBKDF2 PIN auth & auto-lock, `PermissionChecker`, manager PIN override, staff & role CRUD |
| 4 | Products & categories | Done | Room v2 (`MIGRATION_1_2` purchase unit conversion), variant/barcode/brand/category/unit CRUD, Coil product photos, CSV/XLSX bulk import/export + error report, Code 128 + `PdfDocument` barcode labels |
| 5 | Sales checkout (core POS) | Done | Pure domain sales/cart/shift/return/weighted-barcode use cases, `CustomerDao`/`ShiftDao`/`SalesDao`/`HeldCartDao`, atomic `CompleteSaleUseCase` + `ProcessReturnUseCase` + `VoidSaleUseCase`, tablet/phone checkout UI, CameraX + ML Kit & HID scanner, split/due payments, X/Z reports |
| 6 | Printing | Done | `ReceiptRenderer`, `EscPosEncoder` (init/bold/size/Code128/QR/raster/cut/drawer), `ReceiptBitmapRenderer` (Bangla raster), BT SPP/USB/LAN 9100 transports, `PrintQueueManager` retry, `ReceiptPdfGenerator` (58/80mm & A4 + system print/share), `:feature:feature-settings` printer UI & `:feature:feature-sales` integration |
| 7 | Inventory, purchases, suppliers, customers' due, expenses | Done | `StockCalculator`, `WeightedAverageCostUseCase`, `InventoryOpsDao`/`PurchaseAndSupplierDao`/`ExpenseDao`, offline-first inventory/purchase/expense repos + customer groups & loyalty, and full offline UIs for `:feature:feature-inventory`, `:feature:feature-purchases`, `:feature:feature-customers`, `:feature:feature-expenses` |
| 8 | Sync engine & cloud | Done | Transactional outbox push `SyncWorker`, pull cursors, conflict table & resolution UI, Firestore rules & Cloud Functions, first-sync progress, cloud backup/restore |
| 9 | Reports & dashboard | Done | 19 operational reports, live dashboard KPIs, Compose Canvas charts, PDF/CSV/XLSX export |
| 10 | Restaurant mode | Done | Table management, floor plan, order modifiers, Kitchen Order Tickets (KOT) |
| 11 | Gaps 4.1–4.5 & Polish | Done | Supabase RLS migrations, Bangladesh Mobile Money & Baki Khata, StockIntegrityChecker, GitHub Actions CI workflow for all branches, ViewModel unit tests (Turbine) |

---

## Phase 2 Gaps 4.1–4.5 Verification & Summary
- **4.1 Sync & Backend (Supabase)**:
  - Created `/supabase/migrations/20261214000000_schema_and_rls.sql` with PostgreSQL schema, Row Level Security (`auth.jwt() ->> 'business_id' = business_id::text`), and `server_updated_at` triggers.
  - Added 6 new `SyncEngineTest` unit tests covering: transient push retries, UUIDv7 idempotent re-pushing, chronological outbox ordering, network failure data preservation, pull cursor advancement, and tombstone deletion.
- **4.2 Bangladesh-Specific Features**:
  - Payment methods support **bKash**, **Nagad**, **Rocket**, **Upay**, Card, Bank, Cash, and Customer Due (Baki) with transaction ID & payer phone fields.
  - Customer Due Book (Baki Khata) statements and SMS/WhatsApp reminders in English and Bangla.
  - Bangla Unicode rasterized thermal printing (`ReceiptBitmapRenderer`).
- **4.3 Sales & Shifts**:
  - Mid-shift X-report and shift-close Z-report printing.
  - Cash in / cash out petty cash transactions.
- **4.4 Inventory & Purchases**:
  - FEFO batch expiry selection.
  - Added debug/audit `StockIntegrityChecker` comparing `stock_summaries` against `SUM(quantityDelta)` in `stock_movements`.
- **4.5 Security & CI Tooling**:
  - Configured `.github/workflows/ci.yml` running ktlint, detekt, unit tests, Kover coverage reports, Android Lint, and debug APK assembly on push to all branches (`'**'`).
  - Added `AuthViewModelTest` and `SalesViewModelTest` using `Turbine` and `MainDispatcherRule`.

---

## Test Verification Summary
- **Unit Tests (`./gradlew testDebugUnitTest`)**: **87 passed, 0 failed, 0 skipped**
- **Static Analysis (`./gradlew lintDebug detekt`)**: **0 errors, 0 warnings**
- **Connected Instrumented Tests (`./gradlew connectedDebugAndroidTest`)**: **28 passed, 0 failed** on `emulator-5554` (API 37).
