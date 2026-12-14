# SupperPOS — Phase 2 Audit Report (`AUDIT.md`)

This audit documents every location in the SupperPOS codebase where numbers, money, tax, stock, and financial reports are calculated, formatted, or serialized. It identifies gaps against the Canonical Calculation Rules (Section 2) and defines the exact remediation steps.

---

## 1. Audit Matrix — All Calculation Locations

| # | Calculation | File / class / function | Type Used (Long / BigDecimal / Double) | Rounding Used | Matches Sec 2 Rule? | Problem Found & Action Required |
|---|---|---|---|---|---|---|
| 1 | Money representation | `core-common/Money.kt` | `Long` (minor units) | `RoundingMode.HALF_UP` | Yes | Store as integer minor units (paisa). No `Double`/`Float` used for money. |
| 2 | Money formatting | `core-common/MoneyFormatter.kt` | `Long` / `String` | N/A (Display only) | Yes | Supports BDT Lakh/Crore (`SOUTH_ASIAN`) and Bangla numerals. Never parsed back. |
| 3 | Cart totals & discount allocation | `core-model/.../CalculateCartTotalsUseCase.kt` | `Money` (`Long`), `BigDecimal` | `HALF_UP` on percentages | **No** | Currently uses global tax adjustment ratio instead of spreading cart discount via largest-remainder method across lines and calculating per-line taxable & tax. Needs refactor to `PricingEngine`. |
| 4 | Split payments & change | `core-model/.../SplitPaymentValidator.kt` | `Money` (`Long`) | Exact integer comparison | **No** | Must enforce that change can **only** come from cash tenders. Non-cash payments exceeding grand total must be rejected. |
| 5 | Return & refund eligibility | `core-model/.../ReturnEligibilityCalculator.kt` | `Money` (`Long`), `Double` (qty) | `HALF_UP` | **No** | Currently calculates refund via global ratio instead of refunding per unit using stored line values and refunding remaining line amount on the last returned unit. |
| 6 | Weighted barcode parsing | `core-model/.../WeightedBarcodeParser.kt` | `BigDecimal` (kg), `Money` (paisa) | `HALF_UP` | **No** | Prefix `20` was hardcoded to weight in grams; needs full support for weight-embedded (`20`-`24`, grams) and price-embedded (`25`-`29`, paisa) with EAN-13 check digit validation. |
| 7 | Inventory COGS (Weighted Avg) | `core-model/.../WeightedAverageCostUseCase.kt` | `Double` (qty), `Money` (`Long`) | `HALF_UP` | Yes | Uses exact `BigDecimal` weighted average calculation when on-hand stock > 0, fallback to incoming cost when stock <= 0. |
| 8 | Shift close (X/Z reports) | `core-model/.../ShiftCloseCalculator.kt` | `Money` (`Long`) | Exact sum | **No** | Missing cash expenses (`expensesPaidInCash`) and supplier cash payments (`supplierPaymentsInCash`) in expected cash formula: `expected = opening + cashSales + dueCollectedInCash - cashRefunds + cashIn - cashOut - supplierCashPayments - cashExpenses`. |
| 9 | Profit & Loss (P&L) | `core-model/.../ProfitAndLossCalculator.kt` | `Long` (minor units), `Double` (margin %) | `HALF_UP` | **No** | Does not account for damage write-offs at average cost, and includes VAT in gross sales instead of separating liability. |
| 10 | Stock calculation | `core-model/.../StockCalculator.kt` | `Double` (qty) | Sum of deltas | Partial | Uses `Double` for stock quantities instead of milli-units (`Long`) or `BigDecimal` scale 3. |
| 11 | Restaurant order calculation | `core-model/.../RestaurantCalculators.kt` | `Money`, `Double` (qty) | `roundToLong` | **No** | Uses `Double.roundToLong()` intermediate floating-point arithmetic instead of `BigDecimal`/`Money`. |
| 12 | Report table building | `core-data/.../ReportTableBuilders.kt` | `Money`, `Double` (qty) | `kotlin.math.round` | **No** | Uses `kotlin.math.round` with floating-point multiplication `stock * price` instead of stored line values and `BigDecimal` milli-units. |
| 13 | Receipt printing totals | `core-printing/.../ReceiptRenderer.kt` | `Money`, `Double` (qty) | Display string format | Partial | Reads stored `Money` values for totals. Quantity formatting uses `String.format(Locale.US, "%.2f", qty)`. |
| 14 | PDF report writer | `core-printing/.../ReportPdfWriter.kt` | `Money`, `String` | N/A (Display renderer) | Yes | Formats stored `Money` minor units using `MoneyFormatter`. |
| 15 | Product CSV/XLSX import | `core-data/.../ProductSpreadsheetCodec.kt` | `String` -> `Money` | `HALF_UP` | Yes | Strict parsing using `Money.parseMajorOrNull`. |
| 16 | Outbox sync payload serialization | `core-sync/.../SyncPullApplier.kt` | `Long` (minor units), `Double` (stock) | Direct JSON primitive | Partial | Money serialized as integer `Long` minor units. Stock quantities serialized as `Double`. |

---

## 2. Automated Search Results & Findings

### Search 1: `Double | Float | toDouble | toFloat` in `core` and `feature`
- **Result**: 185 occurrences found.
- **Analysis**:
  - **Money values**: Zero occurrences of `Double`/`Float` for money in entities or Room DAOs. Money is stored as `Long` paisa (`INTEGER` in SQLite).
  - **Quantities**: Quantities in `SaleItem`, `StockMovement`, `Product`, `ProductVariant`, `CartLineInput`, `ReturnLineRequest` currently use `Double`. Per Section 2.1 rule, quantity arithmetic must use `BigDecimal` (scale 3) or `Long` milli-units (`1.250 kg` = `1250`) to avoid floating-point representation drift.
  - **Intermediate math**: Conversions like `minorUnits.toDouble() * quantity` in `RestaurantModels.kt`, `ReportingModels.kt`, and `ReportTableBuilders.kt` must be replaced with `BigDecimal` arithmetic.

### Search 2: `roundToInt | roundToLong | Math.round | kotlin.math.round` in `core` and `feature`
- **Occurrences**:
  - `ProductBulkImportExportUseCase.kt`: `(it * BASIS_POINTS_PER_PERCENT).roundToInt()`
  - `OfflineFirstReportsRepository.kt`: `kotlin.math.round(cost * ri.quantityReturned).toLong()`
  - `ReportTableBuilders.kt`: `kotlin.math.round(stock * row.product.costPriceMinor).toLong()`
  - `RestaurantModels.kt` / `RestaurantCalculators.kt`: `(unitPrice.minorUnits.toDouble() * quantity).roundToLong()`
  - `ReportingModels.kt`: `kotlin.math.round(costPriceMinor.toDouble() * quantity).toLong()`
- **Action**: Replace all floating-point `kotlin.math.round` calls with `BigDecimal` integer rounding (`setScale(0, RoundingMode.HALF_UP).longValueExact()`).

### Search 3: `REAL` columns in `core/core-database`
- **Result**: **0 occurrences**.
- **Analysis**: All monetary and quantity columns in Room entities use `INTEGER` or integer-backed primitives. SQLCipher database schema matches Section 2.1!

### Search 4: `SUM( | AVG( | TOTAL(` in `core/core-database`
- **Result**: **0 occurrences** of raw floating point SQL `SUM`/`AVG` in DAOs. Sums are computed over integer `minorUnits` (`Long`) or calculated cleanly in Kotlin.

### Search 5: `String.format | "%.2f"` in `core` and `feature`
- **Occurrences**:
  - `ReportTableBuilders.kt`: `String.format(Locale.US, "%.2f", quantity)`
  - `ReceiptRenderer.kt`: `String.format(Locale.US, "%.2f", quantity)`
- **Analysis**: Used strictly for displaying quantity strings in UI/receipts/reports. No formatted strings are parsed back into monetary values.

---

## 3. Mandatory Remediation Plan (Phase 2 Step 2 & 3)

1. **Tooling & Dependency Upgrade**:
   - Upgrade Kotlin to 2.x with Compose Compiler plugin, latest stable AGP, Room (KSP), Hilt (KSP), Detekt 2.x.

2. **Refactor `CalculateCartTotalsUseCase` to Canonical `PricingEngine`**:
   - Step-by-step cart pipeline:
     1. Line gross = `unitPrice * quantity` (HALF_UP).
     2. Line discount (% or fixed) -> clamp to gross.
     3. Line net before cart discount = gross - line discount.
     4. Cart discount (% or fixed) -> spread across lines in proportion to net amounts using **largest-remainder method** (ties go to earlier line).
     5. Line taxable amount = line net - cart discount share.
     6. Tax per line: Exclusive (`taxable * rate / 100`) or Inclusive (`taxable * rate / (100 + rate)`).
     7. Service charge: applied to sum of line taxable amounts (before tax).
     8. Grand total before rounding = sum of line taxable (excl) + sum of line tax (excl) + service charge.
     9. Cash rounding applied last -> store `roundingAdjustment` as signed `Long`.
     10. Store all 9 components on `SaleItem` & `Sale`.

3. **Golden Test Suite (`GoldenCalculationTest.kt`)**:
   - Implement Golden Tests **T1 through T16** covering exact expected values.

4. **Refactor Reports & Receipts**:
   - Update `ShiftCloseCalculator`, `ProfitAndLossCalculator`, `ReturnEligibilityCalculator`, and `ReportTableBuilders` to strictly use stored line values and `BigDecimal` precision.
