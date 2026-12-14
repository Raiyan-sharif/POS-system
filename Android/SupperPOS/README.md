# 🛒 SupperPOS — Offline-First Android Point-of-Sale System

[![Android 37](https://img.shields.io/badge/Android-SDK%2037-brightgreen.svg)](https://developer.android.com)
[![Kotlin 2.2.10](https://img.shields.io/badge/Kotlin-2.2.10-blue.svg)](https://kotlinlang.org)
[![Gradle 9.6](https://img.shields.io/badge/Gradle-9.6-blueviolet.svg)](https://gradle.org)
[![Build Status](https://img.shields.io/badge/Build-Passing-success.svg)](#building--testing)
[![Architecture](https://img.shields.io/badge/Architecture-Clean%20%2F%20Multi--Module-orange.svg)](#architecture--modular-structure)

**SupperPOS** is an enterprise-grade, offline-first Android Point-of-Sale (POS) and inventory management solution built for retail and restaurant businesses in Bangladesh and worldwide. Designed with modern Android practices (**Now-in-Android architecture**, **Jetpack Compose**, **Kotlin Coroutines/Flow**, **Room + SQLCipher**, **Hilt**, **Ktor / Supabase**), it guarantees exact monetary precision, robust hardware integration (thermal printing & barcode scanning), and seamless offline synchronization.

---

## 🌟 Key Features

### 🛒 Sales & Checkout Register
* **Deterministic PricingEngine**: Pure Kotlin cart calculation engine using integer minor units (`Money` in paisa, 1 BDT = 100 paisa) and `BigDecimal` quantity arithmetic (scale 3).
* **Largest-Remainder Cart Discount Distribution**: Cart-level discounts are prorated across lines in proportion to net amounts using the largest-remainder method with early-line tie breaking.
* **Flexible Payments & Change Control**: Supports Cash, Card, Mobile Money (**bKash**, **Nagad**, **Rocket**, **Upay**), and Customer Due (Baki). Change is strictly validated to originate only from cash tenders.
* **Returns & Voids**: Item-level returns with prorated refunds using stored line values, leftover remainder protection on final unit returns, and audit-logged voids.
* **Weighted Barcode Parsing**: EAN-13 weight-embedded (`20`-`24`, grams) and price-embedded (`25`-`29`, paisa) scale barcode parsing with check digit validation.
* **Held Carts**: Park and resume multiple active checkout sessions with process-death survival.

### 📦 Products & Catalog
* **Multi-Variant Catalog**: Product CRUD with variants, categories, brands, units of measure, and multiple barcodes per item.
* **Bulk Spreadsheet Import/Export**: OpenXML Excel (`.xlsx`) and CSV catalog import/export parser with row-level validation and CSV error reporting.
* **Barcode PDF Generator**: Code 128 barcode label sheets (A4 24-up grid & 58 mm roll PDF output via `PdfDocument`).

### 📊 Stock, Inventory & Purchases
* **Weighted Average Cost (COGS)**: Automatic unit cost recalculation on Purchase Order / Goods Received Notes (GRN) using exact `BigDecimal` weighted-average arithmetic.
* **FEFO Stock & Batch Expiry**: First-Expired-First-Out batch selection for grocery and pharmacy modes with low-stock alerts and reorder suggestions.
* **Physical Stock Counts & Branch Transfers**: Stock count sessions with auto-posting adjustments and inter-branch `IN_TRANSIT` stock movements.

### 👥 Customer CRM & Baki Due Book
* **Customer Due Ledger (Baki Khata)**: Derived customer due balances with credit limit checks, manager override authorization, due collection, A4 PDF due statements, and SMS/WhatsApp share reminders (in English and Bangla).
* **Loyalty Points**: Net sales loyalty point earning and redemption system.

### 🖨️ Thermal Printing & PDF Invoices
* **Dual-Mode ESC/POS Printing**: Supports Bluetooth SPP, USB Host OTG, and TCP/IP LAN (Port 9100) thermal printers.
* **Bangla Unicode Rasterization**: Per-printer `printAsImage` toggle rendering Bangla text (`StaticLayout`) to monochrome ESC/POS `GS v 0` bitmaps for low-cost thermal printers lacking Bengali Unicode fonts.
* **Print Queue Manager**: Asynchronous print queue with retry backoff, multi-copy printing, and manual retry dialog.

### 🔄 Offline-First Outbox Sync & Security
* **Transactional Outbox Sync**: Mutations saved to an append-only `Outbox` table and synced to Supabase / Ktor backend using client UUIDv7 idempotency and clock-skew conflict resolution.
* **SQLCipher Database Encryption**: SQLite database encrypted at rest via 256-bit passphrase wrapped in Android Keystore AES-256-GCM.
* **Encrypted Backups**: Automatic daily local JSON database snapshots encrypted via Keystore AES-256-GCM with auto-pruning (keeps last 7 backups).

---

## 🏛️ Architecture & Modular Structure

SupperPOS follows a strict multi-module architecture:

```
SupperPOS/
├── app/                              # Navigation host, main Activity & shell UI
├── core/
│   ├── core-common/                  # Money, MoneyFormatter, UuidV7, PinHasher, TimeProvider
│   ├── core-model/                   # Pure Kotlin domain models & PricingEngine use-cases
│   ├── core-database/                # SQLCipher Room DB, DAOs, Entities & v1->v2 Migrations
│   ├── core-datastore/               # Proto DataStore for prefs, sessions & sync cursors
│   ├── core-data/                    # Repositories, CompleteSaleUseCase, ReportsRepository
│   ├── core-network/                 # Ktor & Supabase remote data sources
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
    ├── feature-reports/              # 19 operational reports & PDF/CSV/XLSX export
    ├── feature-staff/                # Staff CRUD & Role-Based Access Control (RBAC)
    ├── feature-settings/             # Hardware printer setup, sync conflicts & store settings
    ├── feature-restaurant/           # Table management & Kitchen Order Tickets (KOT)
    └── feature-dashboard/            # Live KPI grid & Compose Canvas bar charts
```

---

## 🧪 Testing & Validation

SupperPOS contains a comprehensive automated test suite covering unit tests, domain calculation property tests, database migration tests, and instrumented UI tests.

### Golden Test Suite (T1–T16)
Located in `GoldenCalculationTest.kt` and `GoldenReportDatabaseTest.kt`:
* **T1**: Exclusive VAT 15% + 10% cart discount + ৳1 cash rounding.
* **T2**: Inclusive VAT 15%.
* **T3**: Inclusive VAT 15% + line discount.
* **T4**: Fixed cart discount allocated via Largest-Remainder Method.
* **T5**: Weighted Average Cost (COGS) calculation on GRN.
* **T6**: EAN-13 weight-embedded & price-embedded barcode parsing.
* **T7**: Split payment with cash change validation.
* **T8**: Partial unit returns with stored line value prorating.
* **T9**: Remainder handling on final returned item unit.
* **T10**: Shift close reconciliation (X/Z reports expected cash formula).
* **T11**: Profit & Loss calculation (Net sales excl VAT - COGS - Expenses - Damage write-offs).
* **T12**: Customer due & credit limit enforcement.
* **T13**: Loyalty point earning calculations.
* **T14**: Money formatting (BDT South Asian lakh/crore & Bangla numerals `০–৯`).
* **T15**: Property-based test over 1,000 random cart configurations.
* **T16**: Database report verification against hand-calculated golden dataset expectations.

---

## 🚀 Building & Running

### Prerequisites
* **Android Studio**: Jellyfish (2023.3.1) / Ladybug / Meerkat or newer
* **JDK**: Java 17+
* **Android SDK**: `compileSdk = 37`, `minSdk = 26`, `targetSdk = 37`
* **Gradle**: 9.6.0 (AGP 9.5.3)

### Verification Commands
Run the mandatory quality verification loop:

```bash
# 1. Compile debug APK
./gradlew assembleDebug

# 2. Run all JVM unit tests (80+ tests)
./gradlew testDebugUnitTest

# 3. Run Android Lint and Detekt static analysis
./gradlew lintDebug detekt

# 4. Run connected instrumented UI tests (requires emulator or device)
./gradlew connectedDebugAndroidTest
```

---

## 📄 License

Copyright © 2026 SupperPOS. All rights reserved.
