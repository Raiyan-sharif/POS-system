# SupperPOS Progress Log

## Phase Status Overview

| Phase | Name | Status | Notes |
|---|---|---|---|
| 1 | Project foundation | Done | 25-module Gradle setup, convention plugins, Hilt, M3 theme, adaptive nav shell, ktlint, detekt, CI |
| 2 | Core data layer | Done | `MoneyFormatter`, `UuidV7`, domain models, 49-entity Room + SQLCipher + FTS4 DB, v1 schema & migration test, DataStore, offline-first repos + Outbox, sample seeder |
| 3 | Auth, onboarding, staff & PIN | Done | Business registration (`AuthRemoteDataSource`), setup wizard, device registration, offline PBKDF2 PIN auth & auto-lock, `PermissionChecker`, manager PIN override, staff & role CRUD |
| 4 | Products & categories | Done | Room v2 (`MIGRATION_1_2` purchase unit conversion), variant/barcode/brand/category/unit CRUD, Coil product photos, CSV/XLSX bulk import/export + error report, Code 128 + `PdfDocument` barcode labels |
| 5 | Sales checkout (core POS) | Done | Pure domain sales/cart/shift/return/weighted-barcode use cases, `CustomerDao`/`ShiftDao`/`SalesDao`/`HeldCartDao`, atomic `CompleteSaleUseCase` + `ProcessReturnUseCase` + `VoidSaleUseCase`, tablet/phone checkout UI, CameraX + ML Kit & HID scanner, split/due payments, X/Z reports |
| 6 | Printing | Done | `ReceiptRenderer`, `EscPosEncoder` (init/bold/size/Code128/QR/raster/cut/drawer), `ReceiptBitmapRenderer` (Bangla raster), BT SPP/USB/LAN 9100 transports, `PrintQueueManager` retry, `ReceiptPdfGenerator` (58/80mm & A4 + system print/share), `:feature:feature-settings` printer UI & `:feature:feature-sales` integration |
| 7 | Inventory, purchases, suppliers, customers' due, expenses | Done | `StockCalculator`, `WeightedAverageCostUseCase`, `InventoryOpsDao`/`PurchaseAndSupplierDao`/`ExpenseDao`, offline-first inventory/purchase/expense repos + customer groups & loyalty, and full offline UIs for `:feature:feature-inventory`, `:feature:feature-purchases`, `:feature:feature-customers`, `:feature:feature-expenses` |
| 8 | Sync engine & cloud | Next | Transactional outbox push `SyncWorker`, pull cursors, conflict table & resolution UI, Firestore rules & Cloud Functions, first-sync progress, cloud backup/restore |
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
  - Begin **Phase 4 — Products & categories** (Phase 3 details below).

## Phase 3 — Auth, onboarding, staff & PIN (Completed 2026-12-13)
- **What was built:**
  - `:core:core-common`: `PinHasher` (PBKDF2WithHmacSHA256, 16-byte random salt, 4–6 digit validation, constant-time verify).
  - `:core:core-model`: `PermissionChecker` (fine-grained permission check, discount limit check, manager override detection).
  - `:core:core-network`: `AuthRemoteDataSource` interface + `OfflineCapableAuthRemoteDataSource` fallback (uses Firebase Auth when configured and generates local fallback IDs + `D01` device codes when `google-services.json` is not configured).
  - `:core:core-data`: `SessionManager` (onboarding provisioning with optional sample data seeding, offline PIN unlock, lock & configurable idle timeout auto-lock, session refresh) and `VerifyManagerOverrideUseCase` (verifies approver PIN + required permission and records an `AuditLog` entry).
  - `:core:core-ui`: `PinPad` and `ManagerOverrideDialog` composables, English + Bangla strings (`values/strings.xml`, `values-bn/strings.xml`).
  - `:feature:feature-onboarding`: multi-step setup wizard (`OnboardingViewModel`, `OnboardingScreen`) covering business registration, BD phone format, currency/language/tax settings, receipt header/footer, owner PIN, and sample product loading, with EN/BN localization.
  - `:feature:feature-auth`: offline PIN lock/unlock screen (`AuthViewModel`, `AuthScreen`) with staff switcher and EN/BN strings.
  - `:feature:feature-staff`: staff & role management (`StaffViewModel`, `StaffScreen`, `StaffDialogs`) with custom role creation, staff editor, lock action, manager PIN override flow, and EN/BN strings.
  - `:app`: root session gating in `MainViewModel`, `MainActivity`, and `SupperPosAppShell` (onboarding -> PIN lock -> main POS shell, staff route in More/Rail, idle interaction tracking).
- **Tests covering Phase 3:**
  - Unit tests (`./gradlew testDebugUnitTest`): **29 passed, 0 failed, 0 skipped**:
    - `MoneyTest`: 4 passed (`core-common`)
    - `MoneyFormatterTest`: 4 passed (`core-common`)
    - `PinHasherTest`: 3 passed (`core-common`)
    - `UuidV7Test`: 1 passed (`core-common`)
    - `PermissionCheckerTest`: 3 passed (`core-model`)
    - `RolePresetsTest`: 3 passed (`core-model`)
    - `AppPreferencesDataSourceTest`: 1 passed (`core-datastore`)
    - `OfflineFirstCatalogRepositoryTest`: 4 passed (`core-data`)
    - `SampleDataSeederTest`: 1 passed (`core-data`)
    - `SessionManagerAndOverrideTest`: 3 passed (`core-data`)
    - `SupperPosNavigationTest`: 2 passed (`app`)
  - Connected instrumented tests (`emulator-5554`, `Medium_Phone_API_37.0(AVD)`, API 37): **11 passed, 0 failed, 0 skipped**:
    - `:core:core-database:connectedDebugAndroidTest`: 5 passed (`SupperPosDaoTest`: 4; `SupperPosDatabaseMigrationTest`: 1)
    - `:app:connectedDebugAndroidTest`: 6 passed (`Phase3AuthUiTest`: 3 covering PIN pad entry, onboarding wizard steps, and staff + manager override dialog; `SupperPosAppInstrumentedTest`: 1; `SupperPosShellUiTest`: 2)
  - Verification commands: `assembleDebug`, `testDebugUnitTest`, `lintDebug`, `detekt`, `ktlintCheck`, `:core:core-database:connectedDebugAndroidTest`, `:app:connectedDebugAndroidTest` all passed.
- **Known issues / notes:**
  - Firebase `google-services.json` is not bundled in the repository; `OfflineCapableAuthRemoteDataSource` provides deterministic local registration & device code fallback behind `AuthRemoteDataSource` until Firebase project credentials are supplied.
- **Next step:**
  - Begin **Phase 5 — Sales checkout (core POS)** (Phase 4 details below).

## Phase 4 — Products & categories (Completed 2026-12-13)
- **What was built:**
  - `:core:core-common`: `Money.parseMajorOrNull` for safe decimal string-to-paisa parsing in forms and CSV/XLSX imports.
  - `:core:core-model`: extended `Product` (`purchaseUnitId`, `purchaseUnitConversion`), `ProductVariant` (`currentStock`), and `Brand` (`branchId`).
  - `:core:core-database`: bumped `SupperPosDatabase` to v2 (`schemas/.../2.json`), added `SupperPosDatabaseMigrations.MIGRATION_1_2`, added `VariantWithStockRow`, variant stock queries, and barcode/brand/unit DAO methods.
  - `:core:core-data`: extended `CatalogRepository` & `OfflineFirstCatalogRepository` with brand/variant/barcode CRUD and transactional barcode replacement (`CatalogTransactionHelpers`); implemented `ProductSpreadsheetCodec` (RFC 4180 CSV & OpenXML XLSX reader/writer) and `ProductBulkImportExportUseCase` (templates, export, bulk import, row-level validation & CSV error report).
  - `:core:core-printing`: `Code128Encoder` (pure Kotlin Code 128 Set B encoder) and `BarcodeLabelPdfGenerator` (A4 24-up sheet & 58 mm thermal roll PDF rendering via `PdfDocument` + `PrintManager` print adapter).
  - `:feature:feature-products`: `ProductsUiState`, `ProductsUiEvent`, `ProductCatalogHelper`, `CatalogCrudActions`, `ProductFileActions`, `ProductsViewModel`, `ProductsScreen`, `ProductEditorDialog` (Coil photo picker + unit conversion + variants + multiple barcodes), `CatalogManagementDialogs` (Category/Unit/Brand CRUD, Import/Export + Error Report, Barcode Label Print/Share PDF), and EN/BN translations (`values/strings.xml`, `values-bn/strings.xml`).
  - `:app`: added `FileProvider` (`file_paths.xml`) and Hilt Android UI test harness (`HiltTestRunner`, debug `HiltTestActivity`) so shell navigation tests exercise real Hilt feature screens.
- **Tests covering Phase 4:**
  - Unit tests (`./gradlew testDebugUnitTest`): **35 passed, 0 failed, 0 skipped**:
    - `MoneyTest`: 4, `MoneyFormatterTest`: 4, `PinHasherTest`: 3, `UuidV7Test`: 1 (`core-common`)
    - `PermissionCheckerTest`: 3, `RolePresetsTest`: 3 (`core-model`)
    - `AppPreferencesDataSourceTest`: 1 (`core-datastore`)
    - `OfflineFirstCatalogRepositoryTest`: 4, `ProductBulkImportExportTest`: 2 (1,005-row CSV import with 1,000 valid + 5 error rows + CSV error report, and XLSX export/re-import round trip), `SampleDataSeederTest`: 1, `SessionManagerAndOverrideTest`: 3 (`core-data`)
    - `Code128EncoderTest`: 2 (`core-printing`)
    - `ProductCatalogHelperTest`: 2 (`feature-products`)
    - `SupperPosNavigationTest`: 2 (`app`)
  - Connected instrumented tests (`emulator-5554`, `Medium_Phone_API_37.0(AVD)`, API 37): **14 passed, 0 failed, 0 skipped**:
    - `:core:core-database:connectedDebugAndroidTest`: **6 passed** (`SupperPosDaoTest`: 4; `SupperPosDatabaseMigrationTest`: 2 covering v1 baseline + v1→v2 migration)
    - `:app:connectedDebugAndroidTest`: **8 passed** (`Phase4ProductsUiTest`: 2 covering create/search/edit product flow + A4 & thermal PDF barcode generation; `Phase3AuthUiTest`: 3; `SupperPosAppInstrumentedTest`: 1; `SupperPosShellUiTest`: 2 via Hilt test host)
  - Verification commands: `assembleDebug`, `testDebugUnitTest`, `lintDebug`, `detekt`, `ktlintCheck`, `:core:core-database:connectedDebugAndroidTest`, `:app:connectedDebugAndroidTest` all passed.
- **Next step:**
  - Begin **Phase 6 — Printing** (Phase 5 details below).

## Phase 5 — Sales checkout (core POS) (Completed 2026-12-13)
- **What was built:**
  - `:core:core-model`: added `SalesModels.kt` and pure Kotlin use cases `CalculateCartTotalsUseCase`, `WeightedBarcodeParser`, `SplitPaymentValidator`, `ShiftCloseCalculator`, and `ReturnEligibilityCalculator`.
  - `:core:core-database`: added `CustomerDao` (ledger-derived `currentDueMinor` + coupons), `ShiftDao`, `SalesDao` (invoice sequences, sales, returns), `HeldCartDao` (parked carts + persisted active cart snapshot), and FEFO batch queries in `StockLedgerDao`.
  - `:core:core-data`: added `SalesMappers`, `OfflineFirstCustomerRepository`, `OfflineFirstShiftRepository`, `OfflineFirstSalesRepository`, transactional `GenerateInvoiceNumberUseCase` (`{BRANCHCODE}-{DEVICECODE}-{YYMMDD}-{SEQ}`), `CompleteSaleUseCase` (sale + items + payments + ledger stock movements + FEFO batch deduction + customer due ledger + outbox), `ProcessReturnUseCase`, and `VoidSaleUseCase`.
  - `:core:core-datastore`: updated `DatastoreModule` to `Context.preferencesDataStore` delegate for strict singleton DataStore access across Hilt test components.
  - `:feature:feature-sales`: added `SalesUiState`, `SalesUiEvent`, `SalesCartLogic`, `SalesActionCoordinator`, `SalesViewModel`, `SalesScreen`, `SalesDialogs`, `SalesSecondaryPanes`, `BarcodeScannerSheet` (CameraX + ML Kit + runtime permission + manual fallback), HID keyboard-wedge capture (`F2`, `F3`, `Enter`), split/Baki checkout, held carts, X/Z shift reports, petty cash in/out, sales history, returns, voids, and EN/BN strings.
- **Tests covering Phase 5:**
  - Unit tests (`./gradlew testDebugUnitTest`): **49 passed, 0 failed, 0 skipped**:
    - `core-common`: `MoneyTest` (4), `MoneyFormatterTest` (4), `PinHasherTest` (3), `UuidV7Test` (1)
    - `core-model`: `PermissionCheckerTest` (3), `RolePresetsTest` (3), `CalculateCartTotalsUseCaseTest` (3), `WeightedBarcodeParserTest` (2), `SplitPaymentValidatorTest` (2), `ShiftCloseCalculatorTest` (1), `ReturnEligibilityCalculatorTest` (2)
    - `core-datastore`: `AppPreferencesDataSourceTest` (1)
    - `core-data`: `OfflineFirstCatalogRepositoryTest` (4), `ProductBulkImportExportTest` (2), `SalesUseCasesTest` (4), `SampleDataSeederTest` (1), `SessionManagerAndOverrideTest` (3)
    - `core-printing`: `Code128EncoderTest` (2)
    - `feature-products`: `ProductCatalogHelperTest` (2)
    - `app`: `SupperPosNavigationTest` (2)
  - Connected instrumented tests (`emulator-5554`, `Medium_Phone_API_37.0(AVD)`, API 37): **15 passed, 0 failed, 0 skipped**:
    - `:core:core-database:connectedDebugAndroidTest`: **6 passed** (`SupperPosDaoTest`: 4; `SupperPosDatabaseMigrationTest`: 2)
    - `:app:connectedDebugAndroidTest`: **9 passed** (`Phase5SalesUiTest`: 1 completing an offline multi-item split Cash + bKash checkout with generated invoice receipt; `Phase4ProductsUiTest`: 2; `Phase3AuthUiTest`: 3; `SupperPosAppInstrumentedTest`: 1; `SupperPosShellUiTest`: 2)
  - Verification commands: `assembleDebug`, `testDebugUnitTest`, `lintDebug`, `detekt`, `ktlintCheck`, `:core:core-database:connectedDebugAndroidTest`, `:app:connectedDebugAndroidTest` all passed.
- **Next step:**
  - Begin **Phase 7 — Inventory, purchases, suppliers, customers' due, expenses** (Phase 6 details below).

## Phase 6 — Printing (Completed 2026-12-14)
- **What was built:**
  - `:core:core-model`: added `PrinterTransportType` (`BLUETOOTH`, `USB`, `LAN`) and `PrinterConfig`.
  - `:core:core-database` & `:core:core-data`: added `PrinterDao`, `PrinterRepository`, and `OfflineFirstPrinterRepository` over existing v2 `PrinterEntity`.
  - `:core:core-printing`: added `ReceiptDocument`, `ReceiptRenderer` (sale receipts, X/Z shift reports, Bangla test print), `EscPosEncoder` (`ESC @`, `ESC a`, `ESC E`, `GS !`, `GS k` Code 128, `GS ( k` QR, `GS v 0` monochrome raster packing, `ESC p` cash drawer kick, `GS V` cut), `ReceiptBitmapRenderer` (`StaticLayout` + Android `Bitmap` rendering at 384/576 px for Bangla Unicode), `PrinterTransportRouter` (Bluetooth SPP with Android 12+ permission guards, USB Host bulk endpoint discovery/permission, TCP/IP port 9100), `PrintQueueManager` (queued jobs with configurable exponential retry backoff, multi-copy payload assembly, manual retry), and `ReceiptPdfGenerator` (`THERMAL_58MM`, `THERMAL_80MM`, `A4_INVOICE` PDF files + `PrintManager` + Android Share Sheet).
  - `:feature:feature-settings`: implemented `SettingsUiState`, `SettingsViewModel`, `PrinterEditorDialog`, `SettingsScreen` (receipt header/footer, auto-print, receipt copies, BT/USB discovery & permissions, LAN/BT/USB printer CRUD, Bangla print-as-image toggle, test print, cash drawer pulse, live print queue with Retry / Clear Done, EN + BN strings).
  - `:feature:feature-sales`: added `SalesPrintingCoordinator` and wired auto-print on sale completion, Thermal/PDF/A4 share actions in `CompletedSaleReceiptDialog` and `SaleDetailsDialog`, and `Print X-Report` + permission-gated `Open Drawer` (`Permission.DRAWER_OPEN`) in `ShiftRegisterPane`.
- **Tests covering Phase 6:**
  - Unit tests (`./gradlew testDebugUnitTest`): **55 passed, 0 failed, 0 skipped** across modules:
    - `core-common`: `MoneyTest` (4), `MoneyFormatterTest` (4), `PinHasherTest` (3), `UuidV7Test` (1)
    - `core-model`: `PermissionCheckerTest` (3), `RolePresetsTest` (3), `CalculateCartTotalsUseCaseTest` (3), `WeightedBarcodeParserTest` (2), `SplitPaymentValidatorTest` (2), `ShiftCloseCalculatorTest` (1), `ReturnEligibilityCalculatorTest` (2)
    - `core-datastore`: `AppPreferencesDataSourceTest` (1)
    - `core-data`: `OfflineFirstCatalogRepositoryTest` (4), `ProductBulkImportExportTest` (2), `SalesUseCasesTest` (4), `SampleDataSeederTest` (1), `SessionManagerAndOverrideTest` (3)
    - `core-printing`: `Code128EncoderTest` (2), `EscPosEncoderAndReceiptRendererTest` (4), `PrintQueueManagerTest` (2)
    - `feature-products`: `ProductCatalogHelperTest` (2)
    - `app`: `SupperPosNavigationTest` (2)
  - Connected instrumented tests (`emulator-5554`, `Medium_Phone_API_37.0(AVD)`, API 37): **18 passed, 0 failed, 0 skipped**:
    - `:core:core-database:connectedDebugAndroidTest`: **6 passed** (`SupperPosDaoTest`: 4; `SupperPosDatabaseMigrationTest`: 2)
    - `:app:connectedDebugAndroidTest`: **12 passed** (`Phase6PrintingUiTest`: 3 covering Bangla + English `ReceiptBitmapRenderer`, `ReceiptPdfGenerator` 80 mm + A4 PDF output, and `SettingsScreenContent` LAN printer creation + test print queue; `Phase5SalesUiTest`: 1; `Phase4ProductsUiTest`: 2; `Phase3AuthUiTest`: 3; `SupperPosAppInstrumentedTest`: 1; `SupperPosShellUiTest`: 2)
  - Verification commands: `ktlintFormat`, `assembleDebug`, `testDebugUnitTest`, `lintDebug`, `detekt`, `ktlintCheck`, `:core:core-database:connectedDebugAndroidTest`, `:app:connectedDebugAndroidTest` all passed.
- **Manual Hardware Test Checklist (physical printers — emulator lacks BT/USB/LAN hardware):**
  - [ ] Pair 58 mm / 80 mm Bluetooth SPP thermal printer, grant `BLUETOOTH_CONNECT`/`BLUETOOTH_SCAN`, add in Settings, run Test Print & verify cut.
  - [ ] Toggle `Print as image (Bangla Unicode)` on an 80 mm printer, print a sale containing Bangla product names (`মিনিকেট চাল`), verify crisp raster glyphs without garbled codepages.
  - [ ] Connect USB OTG thermal printer, grant USB host permission dialog in Settings, run Test Print.
  - [ ] Connect LAN/Wi-Fi printer at `<IP>:9100`, run Test Print and verify auto-print on completed cash sale + cash drawer RJ11 pulse (`Open Drawer`).
  - [ ] Complete sale while printer is powered off, verify sale completes normally, job moves to `FAILED` after 3 attempts, power printer on, tap `Retry` in Print Queue and verify print succeeds.
- **Next step:**
  - Begin **Phase 8 — Sync engine & cloud** (Phase 7 details below).

## Phase 7 — Inventory, purchases, suppliers, customers' due, expenses (Completed 2026-12-14)
- **What was built:**
  - `:core:core-model`: added `InventoryFinanceModels.kt` (`ProductBatch`, `StockMovement`, `StockCount`, `StockTransfer`, `Supplier`, `SupplierLedgerEntry`, `Purchase`, `SupplierPayment`, `CustomerGroup`, `LoyaltyTransaction`, `ExpenseCategory`, `Expense`) and pure Kotlin use cases `StockCalculator` (ledger stock sum, FEFO batch selection, low/out-of-stock filters, reorder suggestions) and `WeightedAverageCostUseCase` (`BigDecimal` exact `WEIGHTED_AVERAGE` / `LAST_COST` costing).
  - `:core:core-database`: extended `StockLedgerDao` & `CustomerDao`, added `InventoryOpsDao`, `PurchaseAndSupplierDao` (`SupplierWithBalanceRow` derived from ledger + opening balance), and `ExpenseDao` without requiring a schema bump over `SupperPosDatabase` v2.
  - `:core:core-data`: added `InventoryAndFinanceMappers`, `OfflineFirstInventoryRepository` (ledger adjustments + audit log, physical stock count posting differences, inter-branch `IN_TRANSIT` / `RECEIVED` transfers), `OfflineFirstPurchaseRepository` (suppliers CRUD & ledger, PO & GRN receiving with stock movements, weighted average cost update, FEFO batches, initial payment & supplier payment/return), `OfflineFirstExpenseRepository` (default categories, expense CRUD, soft delete + audit log), and extended `OfflineFirstCustomerRepository` with customer groups and loyalty point adjustments.
  - `:feature:feature-inventory`: stock & low/out-of-stock filters with reorder hints, adjustments dialog, physical stock count session, branch transfers, movements ledger, and FEFO batch expiry list (`InventoryScreen`, EN + BN strings).
  - `:feature:feature-purchases`: PO/GRN receiving with batch & expiry, supplier CRUD & derived payable balances, supplier payment recording, purchase returns, and supplier ledger (`PurchasesScreen`, EN + BN strings).
  - `:feature:feature-customers`: customer & group CRUD, Baki due filter, due collection across payment methods, SMS/WhatsApp due reminder share template (EN + BN), A4 PDF customer due statement export via `ReceiptPdfGenerator`, and loyalty earn/redeem points (`CustomersScreen`, EN + BN strings).
  - `:feature:feature-expenses`: category management, filtered expense list & live totals, add/edit/soft-delete expense with payment method & receipt photo picker (`ExpensesScreen`, EN + BN strings).
- **Tests covering Phase 7:**
  - Unit tests (`./gradlew testDebugUnitTest`): **62 passed, 0 failed, 0 skipped** across modules:
    - `core-common`: `MoneyTest` (4), `MoneyFormatterTest` (4), `PinHasherTest` (3), `UuidV7Test` (1)
    - `core-model`: `PermissionCheckerTest` (3), `RolePresetsTest` (3), `CalculateCartTotalsUseCaseTest` (3), `WeightedBarcodeParserTest` (2), `SplitPaymentValidatorTest` (2), `ShiftCloseCalculatorTest` (1), `ReturnEligibilityCalculatorTest` (2), `StockAndCostUseCaseTest` (4)
    - `core-datastore`: `AppPreferencesDataSourceTest` (1)
    - `core-data`: `OfflineFirstCatalogRepositoryTest` (4), `Phase7RepositoriesTest` (3 covering inventory movement sums/counts/transfers, GRN weighted average cost + supplier balance/payment/return, and customer Baki/loyalty + expense soft-delete outbox), `ProductBulkImportExportTest` (2), `SalesUseCasesTest` (4), `SampleDataSeederTest` (1), `SessionManagerAndOverrideTest` (3)
    - `core-printing`: `Code128EncoderTest` (2), `EscPosEncoderAndReceiptRendererTest` (4), `PrintQueueManagerTest` (2)
    - `feature-products`: `ProductCatalogHelperTest` (2)
    - `app`: `SupperPosNavigationTest` (2)
  - Connected instrumented tests (`emulator-5554`, `Medium_Phone_API_37.0(AVD)`, API 37): **22 passed, 0 failed, 0 skipped**:
    - `:core:core-database:connectedDebugAndroidTest`: **6 passed** (`SupperPosDaoTest`: 4; `SupperPosDatabaseMigrationTest`: 2)
    - `:app:connectedDebugAndroidTest`: **16 passed** (`Phase7OperationsUiTest`: 4 covering Inventory adjustment UI, Purchases supplier + GRN UI, Customers Baki due collection UI, and Expenses add + total UI; `Phase6PrintingUiTest`: 3; `Phase5SalesUiTest`: 1; `Phase4ProductsUiTest`: 2; `Phase3AuthUiTest`: 3; `SupperPosAppInstrumentedTest`: 1; `SupperPosShellUiTest`: 2)
  - Verification commands: `ktlintFormat`, `assembleDebug`, `testDebugUnitTest`, `lintDebug`, `detekt`, `ktlintCheck`, `:core:core-database:connectedDebugAndroidTest`, `:app:connectedDebugAndroidTest` all passed.
- **Next step:**
  - Phase 7 completed (see Phase 8 below).

## Phase 8 — Sync engine & cloud (Completed 2026-12-14)
- **What was built:**
  - `:core:core-network`: added `SyncRemoteDataSource` contract (`pushBatch`, `pullCollection`, `fetchServerTimeMillis`, cloud backup upload/list/download), DTOs (`SyncMutationDto`, `RemoteSyncDocument`, `PushResultItem`, `PullPageResult`, `CloudBackupMeta`), and `OfflineCapableSyncRemoteDataSource` bound in `NetworkModule` with `kotlin-serialization` enabled.
  - `:core:core-database`: extended `SyncConflictDao` with `getConflict`, `getCursor`, and `upsertCursor`.
  - `:core:core-sync`: implemented `SyncEngine` (`Mutex`-serialized, batched outbox push with retries & idempotency, master-first paged pull with per-collection cursors and clock-skew adjustment, `SyncStatusSnapshot` state stream, `FirstSyncProgress`, and conflict resolution), `SyncPullApplier` (rebuilds `StockSummaryEntity` from synced ledger movements & records LWW conflicts in `sync_conflicts`), `NetworkMonitor` (`ConnectivityManager.NetworkCallback` + regain listeners), `SyncWorker` & `DailyBackupWorker` (`WorkManager` via `SyncWorkerEntryPoint` + `SyncScheduler` supporting app start, network regain, 10s debounced post-sale sync, 15m periodic sync with Wi-Fi-only unmetered option, and 24h encrypted backup), and `LocalAndCloudBackupManager` + `AndroidKeystoreBackupCipher` (AES-256-GCM encrypted daily local backups pruning to last 7 + cloud snapshot upload/restore).
  - `:feature:feature-sales`: wired `SalesPrintingCoordinator.schedulePostSaleSync()` on completed offline/online sales via `SalesActionCoordinator`.
  - `:feature:feature-settings`: added `SettingsSyncCoordinator` and `SyncAndConflictsCard` / `BackupAndRestoreCard` (live sync status, Wi-Fi-only toggle, `Sync Now`, conflict `Keep Server` / `Keep Local` resolution, local & cloud backup/restore actions, EN + BN strings).
  - `:app`: updated `MainViewModel`, `MainActivity`, and `SupperPosAppShell` to start automatic sync triggers on launch, stream live `SyncConnectionState` + pending count to the top-bar `SyncStatusBadge`, and show `FirstSyncProgressOverlay` until initial master data completes.
  - `firebase/`: added `firebase.json`, `firestore.rules` (business tenant isolation, role enforcement for `OWNER`/`MANAGER`, append-only immutability on `sales`/`returns`/`stockMovements`/`customerLedger`/`supplierPayments`/`auditLogs`), and `functions/src/index.ts` (`stampSyncedDocument`, `aggregateDailyBranchSale`, and `assignDeviceCode` callable).
- **Tests covering Phase 8:**
  - Unit tests (`./gradlew testDebugUnitTest`): **67 passed, 0 failed, 0 skipped** across modules (new in `core-sync`: `SyncEngineTest` (4 covering transient failure retries & push idempotency, clock-skew conflict detection & Keep Local resolution, two-device offline sale ledger convergence with zero duplicates, and Wi-Fi-only gating) and `LocalAndCloudBackupManagerTest` (1 covering AES encryption verification, local restore, auto-prune keeping last 7, and cloud backup upload/restore)).
  - Connected instrumented tests (`emulator-5554`, `Medium_Phone_API_37.0(AVD)`, API 37): **23 passed, 0 failed, 0 skipped**:
    - `:core:core-database:connectedDebugAndroidTest`: **6 passed** (`SupperPosDaoTest`: 4; `SupperPosDatabaseMigrationTest`: 2)
    - `:app:connectedDebugAndroidTest`: **17 passed** (including `Phase8SyncAndBackupUiTest`: 1 verifying `SettingsScreenContent` sync status, `Sync Now`, Wi-Fi-only switch, conflict `Keep Local`, and `Create Local Backup`, plus all Phase 3–7 UI suites and shell navigation tests).
  - Verification commands: `ktlintFormat`, `assembleDebug`, `testDebugUnitTest`, `lintDebug`, `detekt`, `ktlintCheck`, `:core:core-database:connectedDebugAndroidTest`, `:app:connectedDebugAndroidTest` all passed.
- **Known Environment Notes:**
  - Node.js / TypeScript (`tsc`) and `firebase` CLI were not installed in this Windows environment, so `firebase/functions` compilation and local Firebase Emulator rule tests have not yet been executed locally and should be run in CI / workstation with Firebase CLI.
- **Next step:**
  - Phase 8 completed (see Phase 9 below).

## Phase 9 — Reports & dashboard (Completed 2026-12-14)
- **What was built:**
  - `:core:core-model`: added reporting domain models (`ReportType` covering all 19 operational/financial/audit reports, `ReportFilter`, `TimeBucketGranularity`, `ReportExportFormat`, `DashboardKpiSnapshot`, `DashboardAlertsSnapshot`, `BranchDailyAggregate`, `ChartPoint`, `ReportTableData`) and pure-Kotlin calculators (`ProfitAndLossCalculator`, `ReportCalculators` for sales summary, grouping by product/category/staff/payment/hour-day-month, gross margin, and Tax/VAT) using `BigDecimal` + integer minor units (`Money`).
  - `:core:core-database`: added `ReportsSalesDao` (range queries for sales, items, payments, returns, return items, and 30-day live observable stream) plus date-range ledger queries on `CustomerDao`, `PurchaseAndSupplierDao`, `StockLedgerDao`, and `ShiftDao` with zero Room schema changes.
  - `:core:core-network`: added `RemoteBranchSummaryDto` and `SyncRemoteDataSource.fetchBranchDailySummaries(...)` for multi-branch owner dashboard aggregation.
  - `:core:core-data`: implemented `ReportsRepository`, `OfflineFirstReportsRepository`, and `ReportTableBuilders` (offline generation of all 19 reports, live dashboard KPIs, 7/30-day trend, top-5 products, payment/hourly breakdowns, operational alerts, and local + cloud branch daily aggregates).
  - `:core:core-printing`: implemented paginated A4 `ReportPdfWriter` with Android `FileProvider` share dispatch alongside `ProductSpreadsheetCodec` CSV/OpenXML XLSX exports.
  - `:feature:feature-dashboard`: built `DashboardViewModel` and `DashboardScreen` with KPI grid (today's sales, bills, avg bill, gross profit, cash in drawer, due given/collected), native Compose `Canvas` 7D/30D bar chart, breakdown bars, store alerts card (low stock, expiry, pending sync, unpaid suppliers, high Baki due), multi-branch owner summary, and EN + BN strings.
  - `:feature:feature-reports`: built `ReportsViewModel` and `ReportsScreen` with all 19 report chips, date presets (`Today`, `7 Days`, `This Month`, `All`), time bucket granularity (`HOUR`/`DAY`/`MONTH`), branch/staff/category filters, tabular preview, PDF/CSV/XLSX export buttons, and EN + BN strings.
- **Tests covering Phase 9:**
  - Unit tests (`./gradlew testDebugUnitTest`): **70 passed, 0 failed, 0 skipped** across modules (new: `ProfitAndLossAndReportCalculatorsTest` (2 verifying exact P&L, margin %, sales summary, voided-sale exclusion, product/category/staff/payment/hourly groupings, and VAT totals on a fixed sample dataset) and `ReportsRepositoryTest` (1 verifying all 19 `ReportType` table builders, stock valuation totals, expiry alerts, CSV content, and OpenXML XLSX ZIP signature)).
  - Connected instrumented tests (`emulator-5554`, `Medium_Phone_API_37.0(AVD)`, API 37): **25 passed, 0 failed, 0 skipped**:
    - `:core:core-database:connectedDebugAndroidTest`: **6 passed** (`SupperPosDaoTest`: 4; `SupperPosDatabaseMigrationTest`: 2)
    - `:app:connectedDebugAndroidTest`: **19 passed** (including `Phase9ReportsAndDashboardUiTest`: 2 covering Dashboard KPIs/alerts/multi-branch/7D-to-30D chart toggle and Reports PDF/CSV/XLSX export + `ReportPdfWriter` `%PDF` verification, plus all Phase 3–8 UI & shell navigation tests).
  - Verification commands: `ktlintFormat`, `assembleDebug`, `testDebugUnitTest`, `lintDebug`, `detekt`, `ktlintCheck`, `:core:core-database:connectedDebugAndroidTest`, `:app:connectedDebugAndroidTest` all passed.
- **Next step:**
  - Begin **Phase 10 — Restaurant mode (optional module)**.
