# SupperPOS Architecture Decisions

## ADR-001: Package Name & Namespace Migration
- **Decision:** Migrate the starter template package `raiyan.student.supperpos` to `com.supperpos.app` for `:app`, `com.supperpos.core.<name>` for `core/*` modules, and `com.supperpos.feature.<name>` for `feature/*` modules.
- **Reason:** Matches Section 1 of the SupperPOS specification (`com.supperpos.app`) and establishes consistent multi-module namespaces.

## ADR-002: Android SDK & Build Toolchain
- **Decision:** Use `minSdk = 26`, `compileSdk = 37`, `targetSdk = 37`, AGP `9.5.3` with built-in Kotlin support (`org.jetbrains.kotlin.android` omitted per AGP 9 requirement), Gradle `9.6.0`, and JVM target 17 for compiled bytecode.
- **Reason:** Matches Section 1 (`minSdk 26`, latest stable SDK installed locally is Android 37) and AGP 9's native Kotlin integration.

## ADR-003: Pure JVM Modules for Domain & Common Logic
- **Decision:** Configure `:core:core-common` and `:core:core-model` as pure Kotlin/JVM modules (`org.jetbrains.kotlin.jvm`).
- **Reason:** Keeps domain models, money arithmetic, and core business use cases completely decoupled from Android framework dependencies and allows fast JVM unit testing.

## ADR-004: Static Analysis with Detekt 2.x and Ktlint 15.x
- **Decision:** Use `dev.detekt` (`2.0.0-alpha.8`) and `org.jlleitschuh.gradle.ktlint` (`15.0.1`) rather than legacy Detekt 1.x.
- **Reason:** Detekt 1.x does not support Gradle 9 / JDK 25 / Kotlin 2.2+; Detekt 2.x and Ktlint Gradle 15.x natively support Gradle 9 and modern Kotlin toolchains.

## ADR-005: Money Representation
- **Decision:** Represent monetary values in `core-common` using `Long` minor units (paisa, 1 BDT = 100 paisa) wrapped in a value/data class `Money`, alongside `BigDecimal` helpers where fractional intermediate calculations are needed (e.g., tax rates, weighted average cost). Never use `Float` or `Double` for money.
- **Reason:** Avoids floating-point rounding drift across offline devices and guarantees deterministic totals.

## ADR-006: Adaptive Navigation Shell
- **Decision:** Use `WindowWidthSizeClass` in the root shell: bottom `NavigationBar` on compact screens (phones: Sell, Products, Reports, More) and left `NavigationRail` on medium/expanded screens (tablets: Sell, Products, Reports, Dashboard, Inventory, Customers, Settings, More).
- **Reason:** Supports both phones and tablets as first-class targets per Sections 1 and 9.

## ADR-007: SQLCipher Key Wrapping & Serialization Alignment
- **Decision:** Encrypt the Room database (`SupperPosDatabase`) using `net.zetetic:sqlcipher-android:4.21.0` with a 256-bit random passphrase wrapped by an Android Keystore AES/GCM key (`DatabasePassphraseProvider`). Use `kotlinx-serialization-json:1.9.0` so transitive `kotlin-stdlib` stays compatible with AGP 9.5.3's Kotlin 2.2.10 compiler.
- **Reason:** Avoids deprecated `security-crypto`, secures local business data at rest, and maintains binary metadata compatibility across all modules.

## ADR-008: Transactional Outbox via `TransactionRunner`
- **Decision:** Wrap `RoomDatabase.withTransaction` behind a `TransactionRunner` interface injected into offline-first repositories, writing entity rows, stock ledger movements, and `outbox` rows atomically.
- **Reason:** Guarantees crash-safe local writes + sync outbox consistency in production while keeping repository business-logic unit tests fast and framework-free on the JVM.

## ADR-009: `OfflineCapableAuthRemoteDataSource` & PBKDF2 PIN Hashing
- **Decision:** Keep business and device registration behind the `AuthRemoteDataSource` interface with `OfflineCapableAuthRemoteDataSource` returning deterministic local fallback IDs and device code `D01` when Firebase (`google-services.json`) is absent, and hash staff 4–6 digit PINs locally with `PBKDF2WithHmacSHA256` and a 16-byte random salt (`PinHasher`).
- **Reason:** Allows end-to-end onboarding, multi-role staff setup, offline PIN switching, and automated UI/unit tests to run without requiring external Firebase credentials in local dev/CI while keeping Firebase Auth/Firestore plug-in ready.

## ADR-010: Dependency-Free OpenXML XLSX/CSV Codec & Code 128 PDF Labels
- **Decision:** Implement `ProductSpreadsheetCodec` using standard `java.util.zip` + `javax.xml.parsers` instead of Apache POI, and implement `Code128Encoder` + Android `PdfDocument` in `:core:core-printing` for A4 and 58 mm barcode label sheets.
- **Reason:** Avoids heavyweight POI transitive dependencies, reflection issues, and R8/minSdk bloat while executing fast offline on Android devices and pure JVM unit tests.

## ADR-011: Room Schema v2 Purchase Unit Conversion & Hilt UI Test Host
- **Decision:** Bump `SupperPosDatabase` from v1 to v2 via `SupperPosDatabaseMigrations.MIGRATION_1_2` (`purchaseUnitId`, `purchaseUnitConversion`) with a MigrationTestHelper verification test, and configure `HiltTestRunner` + debug `HiltTestActivity` for `:app` shell navigation UI tests.
- **Reason:** Preserves existing v1 databases while enabling box-to-piece unit conversions, and allows Compose navigation tests to host Hilt-injected feature screens cleanly.

## ADR-012: Proportional Tax Adjustment on Cart Discounts & Active Cart Persistence
- **Decision:** Adjust `CalculateCartTotalsUseCase` exclusive VAT proportionally when a cart-level discount or coupon reduces the net taxable base (so a 100% cart discount produces zero tax and zero total), and persist the live checkout cart to `held_carts` using a sentinel label `__ACTIVE_CART__` rather than adding a separate table.
- **Reason:** Avoids requiring a Room schema bump during Phase 5 while guaranteeing process-death survival for active carts alongside multi-cart hold/resume.

## ADR-013: Process-Wide `preferencesDataStore` Property Delegate
- **Decision:** Expose `supperpos_prefs` via `private val Context.supperPosDataStore by preferencesDataStore(name = "supperpos_prefs")` in `DatastoreModule`.
- **Reason:** Prevents `IllegalStateException: There are multiple DataStores active for the same file` when Hilt spins up fresh `SingletonComponent` graphs across multiple `@HiltAndroidTest` methods in the same instrumentation process.

## ADR-014: Bangla Rasterized Thermal Printing & Non-Blocking `PrintQueueManager`
- **Decision:** Support a per-printer `printAsImage` option (`ReceiptBitmapRenderer`) that renders `ReceiptDocument` (including Bangla `StaticLayout` text and Code 128 barcodes) to a 384 px (58 mm) or 576 px (80 mm) monochrome bitmap wrapped in ESC/POS `GS v 0` raster commands, alongside standard UTF-8 ESC/POS commands (`EscPosEncoder`). Queue all print and cash drawer jobs through an in-memory asynchronous `PrintQueueManager` with exponential retry backoff and manual retry.
- **Reason:** Most low-cost POS thermal printers sold in Bangladesh lack resident Bengali Unicode codepages, so rasterization guarantees accurate Bangla receipts. Decoupling transport I/O from checkout completion ensures a slow, powered-off, or disconnected printer never blocks or rolls back an offline POS sale.

## ADR-015: Derived Financial Balances & Weighted-Average Cost on GRN
- **Decision:** Compute supplier payable balances (`openingBalanceMinor + SUM(supplier_ledger_entries.amountMinor)`) via Room SQL join (`SupplierWithBalanceRow`) symmetrically with `CustomerWithDueRow`, split `InventoryOpsDao` (stock counts and branch transfers) from `StockLedgerDao` to keep DAO interfaces concise, and recalculate `Product.costPriceMinor` atomically inside `OfflineFirstPurchaseRepository` during GRN receiving using `BigDecimal` weighted-average (or last-cost) arithmetic.
- **Reason:** Deriving customer/supplier balances from append-only ledger rows avoids overwrite conflicts during multi-device offline sync, while updating weighted-average product cost atomically on GRN guarantees subsequent sales and Phase 9 P&L reports use accurate COGS.

## ADR-016: Idempotent Outbox Sync, Keystore AES-GCM Backups & Worker EntryPoints
- **Decision:** Keep `SyncWorker` and `DailyBackupWorker` injected via a Hilt `@EntryPoint` (`SyncWorkerEntryPoint`) rather than adding `androidx.hilt:hilt-work` and disabling `WorkManagerInitializer`; serialize `SyncEngine.syncNow()` with a `Mutex` using client outbox UUID idempotency + clock-skew-adjusted master-data conflict logging (`sync_conflicts`); encrypt daily local JSON snapshots using Android Keystore AES-256-GCM (`AndroidKeystoreBackupCipher`) and prune old local backups beyond 7 files; and store multi-branch daily sales aggregates (`dailyBranchSummaries`) via Firebase Cloud Functions (`functions/src/index.ts`) isolated behind `firebase/firestore.rules`.
- **Reason:** Avoids custom `Configuration.Provider` manifest conflicts across instrumented tests, guarantees crash-safe idempotent retries and conflict-free stock ledger merging across offline devices, protects offline local backups without deprecated libraries, and isolates multi-tenant cloud writes cleanly behind `SyncRemoteDataSource`.

## ADR-017: Native Compose Canvas Charts & Dedicated `ReportsSalesDao`
- **Decision:** Split offline date-range reporting SQL queries into a dedicated `ReportsSalesDao` (keeping `SalesDao` concise for transactional checkout), reuse `ProductSpreadsheetCodec` (`writeCsv`/`writeXlsx`) + paginated `ReportPdfWriter` (`PdfDocument` + `FileProvider`) for report exports, and render Dashboard 7/30-day bar charts and breakdown bars directly using Jetpack Compose `Canvas` and Material 3 indicators rather than adding external charting dependencies.
- **Reason:** Avoids Room schema changes and Detekt interface bloat while guaranteeing 100% deterministic offline chart/export rendering and zero external charting API churn or R8 overhead.

## ADR-018: Canonical Pricing Engine & Largest-Remainder Cart Discount Distribution
- **Decision:** Refactor `CalculateCartTotalsUseCase` into the canonical `PricingEngine` in `:core:core-model` enforcing 10-step calculation order: integer minor units (`Money`), fractional quantity `BigDecimal` (scale 3), line-level cart discount allocation via largest-remainder method (ties to earlier lines), line-level tax calculation, service charge, and cash rounding adjustment stored as signed integer minor units. Validate using Golden Tests T1–T15 (`GoldenCalculationTest.kt`).
- **Reason:** Guarantees exact, deterministic monetary totals across cart, receipts, saved sales, returns, shift reports, and P&L analytics without floating-point rounding drift.
