# 🛒 SupperPOS — Offline-First Android Point-of-Sale System

[![Android 37](https://img.shields.io/badge/Android-SDK%2037-brightgreen.svg)](https://developer.android.com)
[![Kotlin 2.2.10](https://img.shields.io/badge/Kotlin-2.2.10-blue.svg)](https://kotlinlang.org)
[![Gradle 9.6](https://img.shields.io/badge/Gradle-9.6-blueviolet.svg)](https://gradle.org)
[![CI Status](https://img.shields.io/badge/CI-GitHub%20Actions-blue.svg)](#ci--testing)
[![Architecture](https://img.shields.io/badge/Architecture-Clean%20%2F%20Multi--Module-orange.svg)](#architecture--modular-structure)

**SupperPOS** is a multi-module, offline-first Android Point-of-Sale (POS) and inventory management application built for retail and restaurant businesses in Bangladesh and worldwide. Designed with modern Android architecture (**Jetpack Compose**, **Kotlin Coroutines/Flow**, **Room + SQLCipher**, **Hilt**, **Proto DataStore**), it guarantees exact monetary precision, local hardware integration (thermal printing & barcode scanning), and local data isolation.

---

## 🌟 Key Features

### 🛒 Sales & Checkout Register
* **Deterministic PricingEngine**: Pure Kotlin cart calculation engine using integer minor units (`Money` in paisa, 1 BDT = 100 paisa) and `BigDecimal` quantity arithmetic.
* **Promotions Engine**: Flexible promotion rules (Category % off, BOGO, volume tiers, happy hour time rules, customer group pricing, min-cart discounts, coupon codes).
* **Largest-Remainder Cart Discount Distribution**: Cart-level discounts are prorated across lines using the largest-remainder method with early-line tie breaking.
* **Flexible Payments & Change Control**: Supports Cash, Card, Mobile Money (**bKash**, **Nagad**, **Rocket**, **Upay**), and Customer Due (Baki). Change is strictly validated to originate only from cash tenders.
* **Returns & Voids**: Item-level returns with prorated refunds using stored line values, leftover remainder protection on final unit returns, and audit-logged voids.
* **Weighted Barcode Parsing**: EAN-13 weight-embedded (`20`-`24`, grams) and price-embedded (`25`-`29`, paisa) scale barcode parsing.
* **Held Carts**: Park and resume multiple active checkout sessions with process-death survival.

### 📦 Products & Catalog
* **Multi-Variant Catalog**: Product CRUD with variants, categories, brands, units of measure, and multiple barcodes per item.
* **Bulk Spreadsheet Import/Export**: OpenXML Excel (`.xlsx`) and CSV catalog import/export parser with row-level validation and CSV error reporting.
* **Barcode Label Generator**: Code 128 barcode label sheets (A4 grid & 58 mm roll PDF output via `PdfDocument`).

### 📊 Stock, Inventory & Purchases
* **Weighted Average Cost (COGS)**: Automatic unit cost recalculation on Purchase Order / Goods Received Notes (GRN) using exact `BigDecimal` weighted-average arithmetic.
* **FEFO Stock & Batch Expiry**: First-Expired-First-Out batch selection for grocery and pharmacy modes with low-stock alerts and reorder suggestions.
* **Physical Stock Counts & Branch Transfers**: Stock count sessions with auto-posting adjustments and inter-branch `IN_TRANSIT` stock movements.
* **StockIntegrityChecker**: Debug/audit utility comparing cached `stock_summaries` against exact sum of `stock_movements`.

### 👥 Customer CRM & Baki Due Book
* **Customer Due Ledger (Baki Khata)**: Derived customer due balances with credit limit checks, manager override authorization, due collection, A4 PDF due statements, and SMS/WhatsApp share reminders (in English and Bangla).
* **Loyalty Points**: Net sales loyalty point earning and redemption system.

### 🖨️ Thermal Printing & PDF Invoices
* **Dual-Mode ESC/POS Printing**: Supports Bluetooth SPP, USB Host OTG, and TCP/IP LAN (Port 9100) thermal printers.
* **Bangla Unicode Rasterization**: Per-printer `printAsImage` toggle rendering Bangla text (`StaticLayout`) to monochrome ESC/POS `GS v 0` bitmaps for thermal printers lacking Bengali Unicode fonts.
* **Print Queue Manager**: Asynchronous print queue with retry backoff, multi-copy printing, and manual retry dialog.

### 🔐 Security & Reliability
* **SQLCipher Database Encryption**: SQLite database encrypted at rest via 256-bit passphrase wrapped in Android Keystore AES-256-GCM with synchronous atomic `.commit()` persistence.
* **Escalating PIN Lockouts**: 5 failed PIN attempts trigger a 30-second lockout; 8 failed attempts trigger a 5-minute lockout, recorded to the `AuditLog` table.
* **Encrypted Backups**: Automatic daily local JSON database snapshots encrypted via Keystore AES-256-GCM with auto-pruning (keeps last 7 backups).
* **Supabase Security Migration & RLS**: PostgreSQL SQL migration in `supabase/migrations/` featuring Row Level Security restrictive policies, `custom_access_token_hook`, and pgTAP policy tests.

---

## 🏛️ Architecture & Modular Structure

SupperPOS follows a clean multi-module architecture:

```
SupperPOS/
├── app/                              # Navigation host, main Activity & shell UI
├── core/
│   ├── core-common/                  # Money, MoneyFormatter, UuidV7, PinHasher, TimeProvider
│   ├── core-model/                   # Pure Kotlin domain models, PricingEngine & PromotionsEngine
│   ├── core-database/                # Room + SQLCipher DB, DAOs, Entities & Migrations (v1->v4)
│   ├── core-datastore/               # Proto DataStore for prefs, sessions & sync cursors
│   ├── core-data/                    # Repositories, CompleteSaleUseCase, ReportsRepository, StockIntegrityChecker
│   ├── core-network/                 # Remote data source interfaces & offline-capable data sources
│   ├── core-sync/                    # SyncEngine, WorkManager schedulers, AES Backup Manager
│   ├── core-printing/                # ESC/POS encoders, ReceiptBitmapRenderer, ReportPdfWriter
│   ├── core-designsystem/            # Material 3 Theme, colors, typography, tokens
│   ├── core-ui/                      # Shared Compose components (PinPad, ManagerOverrideDialog)
│   └── core-testing/                 # Test dispatchers, rules & GoldenDataset
└── feature/
    ├── feature-auth/                 # Staff PIN login & authentication
    ├── feature-onboarding/           # Setup wizard & business profile setup
    ├── feature-sales/                # Checkout register, cart & payment dialogs
    ├── feature-products/             # Product catalog, spreadsheet import/export, labels
    ├── feature-inventory/            # Stock adjustments, count sessions & transfers
    ├── feature-purchases/            # Purchase orders, GRN receiving & supplier ledger
    ├── feature-customers/            # Customer CRM & Baki due book
    ├── feature-expenses/             # Expense tracking & categories
    ├── feature-reports/              # Operational reports & PDF/CSV/XLSX export
    ├── feature-staff/                # Staff CRUD & Role-Based Access Control (RBAC)
    ├── feature-settings/             # Hardware printer setup, sync conflicts & store settings
    ├── feature-restaurant/           # Table management & Kitchen Order Tickets (KOT)
    └── feature-dashboard/            # Live KPI grid & Compose Canvas bar charts
```

---

## 🧪 CI & Testing

The GitHub Actions workflow at repository root `/.github/workflows/ci.yml` runs a 6-job CI suite:

1. `unit-tests`: Runs 100+ JVM unit tests and uploads JUnit XML and HTML test reports.
2. `coverage`: Verifies line coverage (≥ 85% rule) across core modules using Kover.
3. `lint-detekt`: Runs Android Lint and Detekt static code analysis.
4. `instrumented`: Runs Android instrumented tests on emulators (API 26 & API 34).
5. `supabase`: Bootstraps local Supabase CLI and executes pgTAP RLS security tests.
6. `release`: Assembles the release APK.

### Local Verification Commands

```bash
# Navigate to project directory
cd Android/SupperPOS

# 1. Compile debug APK
./gradlew assembleDebug

# 2. Run all JVM unit tests
./gradlew testDebugUnitTest --continue

# 3. Verify Kover line coverage (≥ 85%)
./gradlew koverVerify

# 4. Run static code analysis (Lint & Detekt)
./gradlew lintDebug detekt

# 5. Run instrumented UI & migration tests (requires connected emulator)
./gradlew connectedDebugAndroidTest
```

---

## 📄 License

Copyright © 2026 SupperPOS. All rights reserved.
