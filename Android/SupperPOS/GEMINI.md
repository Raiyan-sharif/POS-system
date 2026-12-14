# SupperPOS — Phase 2 Prompt: Audit, Fix Calculations & Complete the Product

> Give this whole file to Gemini (or save it as `GEMINI.md` / `docs/PHASE2.md` in the repo root). It builds on the existing SupperPOS codebase (multi-module, Compose, Room + SQLCipher, Hilt, Ktor/Supabase, outbox sync).

---

## 0. Your role and the rules for this phase

You are a senior Android engineer taking over an existing project. SupperPOS already has a good foundation. Your job now is:

1. **Audit and fix every money, tax, stock and report calculation** so the results are exact and consistent everywhere (cart, receipt, database, reports, sync).
2. **Close the gaps** between what exists and what a production POS for Bangladesh needs.
3. **Add the next set of features** in the order given in Section 5.

**Working loop (mandatory after every change):**
```
./gradlew assembleDebug
./gradlew testDebugUnitTest
./gradlew lintDebug detekt
./gradlew connectedDebugAndroidTest   # when an emulator is available
```
If any step fails: read the full error → find the root cause → fix → run the loop again. Never continue with a red build.

**Hard rules**
- Do **not** delete, weaken or `@Ignore` a test to make it pass. Fix the code. If a test is truly wrong, explain why in the commit message.
- No `TODO()`, empty bodies, placeholder screens or fake data in production code.
- Before you change any code, **read the existing implementation** of the class you are touching. Do not rewrite working code from scratch.
- Keep `PROGRESS.md` (what's done, test counts, open issues, next step) and `DECISIONS.md` (rules chosen and why) up to date. Read both at the start of each session.
- Small commits, clear messages: `fix(calc): prorate cart discount with largest remainder`.
- If a rule below conflicts with existing behaviour, **the rule below wins**. Record the change in `DECISIONS.md`.

---

## 1. Step 1 — Write `AUDIT.md` before fixing anything

Read the whole codebase and create `AUDIT.md` with a table of **every place a number is calculated**:

| # | Calculation | File / class / function | Type used (Long / BigDecimal / Double) | Rounding used | Matches Section 2 rule? | Problem found |
|---|---|---|---|---|---|---|

At minimum, check: `Money`, `MoneyFormatter`, `CalculateCartTotalsUseCase`, `SplitPaymentValidator`, `ProcessReturnUseCase`, `ReturnEligibilityCalculator`, `VoidSaleUseCase`, `WeightedBarcodeParser`, `WeightedAverageCostUseCase`, `ShiftCloseCalculator`, `ProfitAndLossCalculator`, loyalty points, store credit, every report query (SQL `SUM`/`AVG` in DAOs), receipt rendering totals, `ReportPdfWriter`, product import (price parsing), and sync payload serialization of money.

Also run these searches and list every hit in `AUDIT.md`:
```
grep -rn "Double\|Float\|toDouble\|toFloat" --include=*.kt core feature | grep -iv test
grep -rn "roundToInt\|roundToLong\|Math.round\|kotlin.math.round" --include=*.kt core feature
grep -rn "REAL" --include=*.kt core/core-database
grep -rn "SUM(\|AVG(\|TOTAL(" --include=*.kt core/core-database
grep -rn "String.format\|\"%.2f\"" --include=*.kt core feature
```
Every money value stored, summed or sent over the network as `Double`/`Float`/SQLite `REAL` is a bug. It must become `Long` paisa (minor units).

Commit `AUDIT.md`, then fix the problems one at a time. Each fix must come with a test that would have caught it.

---

## 2. Canonical calculation rules (the single source of truth)

Put all of these in **one place**: a pure Kotlin `PricingEngine` in `core-model` (or the existing `CalculateCartTotalsUseCase`, refactored). The cart screen, receipt, saved sale, returns and reports **must all use the stored results of this engine**. Never recalculate totals a second way in the UI or in SQL.

### 2.1 Money
- Store all money as `Long` **minor units (paisa)**. `৳12.50` = `1250`.
- Quantities: store as `Long` in **milli-units** (`1.250 kg` = `1250`), or `BigDecimal` with scale 3. No `Double`.
- Intermediate maths: use `BigDecimal` with `RoundingMode.HALF_UP`. Round to paisa **only at the points named below**.
- Rates (tax %, discount %) are stored as `BigDecimal` or as basis points (`15%` = `1500`).
- Room columns for money are `INTEGER`. Write a migration that converts existing `REAL` columns with `CAST(ROUND(x * 100) AS INTEGER)`, plus a migration test.
- Supabase columns for money are `bigint` (paisa). Never `float`/`real`/`double precision`.

### 2.2 Order of operations for a cart (always this order)
1. **Line gross** = unit price × quantity → round to paisa (HALF_UP).
2. **Line discount** (% or fixed) → round to paisa. Cannot exceed the line gross.
3. **Line net before cart discount** = gross − line discount.
4. **Cart discount** (% or fixed) → total rounded to paisa, then **spread across lines in proportion to their net amounts using the largest-remainder method**. The line shares must add up exactly to the cart discount. Ties go to the earlier line.
5. **Line taxable amount** = line net − its share of the cart discount.
6. **Tax per line, rounded per line:**
   - Exclusive tax: `tax = taxable × rate / 100`
   - Inclusive tax: `tax = taxable × rate / (100 + rate)`, and `net = taxable − tax`
7. **Service charge** (if on): applied to the sum of the line taxable amounts (before tax), rounded to paisa. Store it as its own field.
8. **Grand total before rounding** = Σ taxable (exclusive) + Σ tax (exclusive only) + service charge.
9. **Cash rounding** (setting: none / 0.50 / 1.00) applied **last** to the grand total. Store the `roundingAdjustment` as its own signed field. It is **not** revenue and **not** tax. Reports show it as a separate line.
10. Store on each `SaleItem`: `unitPrice, qty, gross, lineDiscount, cartDiscountShare, taxable, taxAmount, netAmount (excl. tax), costPriceAtSale`. Store on `Sale`: every subtotal above, plus `roundingAdjustment` and `grandTotal`. Reports read these stored values.

### 2.3 Payments
- Sum of payments must equal `grandTotal`, except that the balance becomes **customer due** when due is allowed and a customer is attached.
- **Change can only come from cash.** If non-cash payments alone exceed the total, reject the payment.
- Store a cash payment as `tendered`, `change` and `amount = tendered − change`. Shift and reports use `amount`.
- Mobile money (bKash/Nagad/Rocket): store provider, transaction ID (required unless offline-manual mode), payer phone.

### 2.4 Returns & refunds
- Refund per unit = (line taxable + line tax for exclusive) ÷ qty sold, **using the stored line values**. Do not use today's price or recalculate the discount.
- Refunding the last remaining unit of a line uses "remaining amount of the line" so that the total refunded for a line equals exactly what was paid for it. Do not refund the leftover remainder through per-unit rounding.
- The sale's `roundingAdjustment` is **not refunded** unless the whole sale is returned.
- Cannot return more than (qty sold − qty already returned) for each line.
- Refund also reverses: stock (unless marked damaged), COGS (at the stored `costPriceAtSale`), loyalty points earned on those items, and tax in reports.
- Void = full reversal record in the same shift. Never delete.

### 2.5 Inventory cost (weighted average)
- `newAvg = (onHandQty × oldAvg + receivedQty × receivedUnitCost) / (onHandQty + receivedQty)`, rounded to paisa.
- If on-hand stock is ≤ 0 when goods arrive, new average = received unit cost.
- COGS for a sale = qty × average cost **at the moment of sale**. Save it as `costPriceAtSale`. Never recalculate old COGS from today's cost.
- Purchase returns reduce stock at the purchase line's cost and do not change the average unless the setting says so.
- Stock on hand = Σ stock movements. Add a debug-only `StockIntegrityChecker` that compares `stock_summary` with Σ movements and reports any difference.

### 2.6 Shift close
`expectedCash = openingCash + cashSales(amount) + dueCollectedInCash − cashRefunds + cashIn − cashOut − supplierPaymentsInCash − expensesPaidInCash`

Work out the expected amount for each payment method separately. Over/short = counted − expected.

### 2.7 Profit & Loss
- **Net sales** = Σ line net amount (excluding VAT, after all discounts) − returns' net amount.
- VAT collected is a **liability**, not revenue. Show it separately.
- Rounding adjustments are shown separately.
- **COGS** = Σ (qty × costPriceAtSale) − COGS of returned (not damaged) items.
- **Gross profit** = net sales − COGS.
- **Net profit** = gross profit − expenses (by expense date) − stock write-offs (damage/loss at average cost).
- Due sales count as revenue on the sale date (accrual). Show a separate cash-flow report for cash received.

### 2.8 Loyalty & store credit
- Earn: `floor(net sales amount excl. VAT ÷ earnRate)` points. Nothing is earned on the part paid with points or store credit.
- Redeem: points × value per point, used as a payment method (not a discount), so tax stays correct.
- Store credit = a customer ledger balance. It is derived from ledger entries and never stored as an editable number.

### 2.9 Customer due (baki)
- Due balance = Σ ledger (sales on due − payments − credit notes). Always derived.
- Credit limit check: `existingDue + newDue > creditLimit` → block, unless a manager override is given (log it in the audit log).

### 2.10 Formatting
- BDT: `৳1,23,456.78` (lakh/crore grouping). Optional Bangla digits `৳১,২৩,৪৫৬.৭৮`. Other currencies use the locale's grouping.
- Formatting is display-only. Never parse a formatted string back into money (except in import, which needs its own strict parser with tests).

---

## 3. Golden test cases (add all of these as unit tests; expected values are exact)

Put these in `core-model/src/test/.../GoldenCalculationTest.kt`. If the current code gives a different answer, the code is wrong.

**T1 — Exclusive VAT 15%, 10% cart discount, round to ৳1**
- Item A ৳100.00 × 3, Item B ৳45.50 × 2
- Subtotal 391.00 · Cart discount 39.10 → A share 30.00, B share 9.10
- Taxable A 270.00, B 81.90 · VAT A 40.50, B 12.285 → 12.29 · Total VAT 52.79
- Grand total before rounding **404.69** → rounded **405.00**, roundingAdjustment **+0.31**

**T2 — Inclusive VAT 15%**
- Item ৳115.00 × 1 → tax **15.00**, net **100.00**, total **115.00**

**T3 — Inclusive VAT 15% with line discount**
- Item ৳115.00 × 2 = 230.00, line discount ৳30.00 → taxable 200.00
- Tax = 200 × 15/115 = **26.09**, net **173.91**, total **200.00**

**T4 — Fixed cart discount spread by largest remainder**
- Three lines of ৳10.00 each, cart discount ৳10.00
- Shares **3.34, 3.33, 3.33** (sum exactly 10.00)

**T5 — Weighted average cost**
- On hand 10 @ ৳50.00. Receive 20 @ ৳56.00 → avg **54.00**
- Sell 5 → COGS **270.00**, on hand 25
- Receive 5 @ ৳60.00 → avg (25×54 + 5×60)/30 = **55.00**
- On hand −2, receive 10 @ ৳60.00 → avg **60.00**

**T6 — Weighted barcode (weight-embedded, prefix 2, format `2 IIIII WWWWW C`, weight in grams)**
- Barcode `2012340125006` → item code `01234`, weight **1.250 kg**, check digit valid
- Price ৳480.00/kg → line **600.00**
- Barcode `2012340125007` → rejected (bad check digit)
- Also test the price-embedded format (prefix configurable, e.g. `22 IIII PPPPP C`, price in paisa).

**T7 — Split payment with change**
- Total ৳405.00. bKash ৳200.00 + cash tendered ৳500.00
- Cash change **295.00**, cash amount recorded **205.00**, total paid 405.00
- bKash ৳500.00 alone for ৳405.00 → **rejected** (change only from cash)

**T8 — Partial return of T1**
- Return 1 × Item A → refund **103.50** (taxable 90.00 + VAT 13.50). Rounding adjustment not refunded.
- Return 2 more × Item A → refund **207.00**. Total refunded for line A = 310.50 = 270.00 + 40.50 ✔
- A 4th unit of A → **rejected**

**T9 — Remainder on the last returned unit**
- Line: 3 × ৳10.00 with a cart-discount share of ৳1.00 → taxable 29.00 (no tax)
- Return 1 → **9.67**, return 1 → **9.67**, return last → **9.66** (total 29.00 exactly)

**T10 — Shift close**
- Opening 1,000.00 · cash sales 5,250.00 · due collected in cash 400.00 · cash refunds 300.00 · cash-in 200.00 · cash-out 500.00 · cash expense 150.00
- Expected **5,900.00** · counted 5,850.00 → short **−50.00**

**T11 — P&L**
- Net sales 10,000.00 · returns (net) 500.00 · COGS 6,000.00 · COGS returned 300.00 · expenses 1,200.00 · damage write-off 100.00 · VAT collected 1,425.00
- Net sales after returns **9,500.00** · COGS **5,700.00** · gross profit **3,800.00** · net profit **2,500.00** · VAT shown separately, not in revenue

**T12 — Due & credit limit**
- Total ৳1,000.00, cash ৳600.00 → due **400.00**
- Customer existing due 4,800.00, limit 5,000.00 → **blocked** without override. With override → allowed and an audit log row is written.

**T13 — Loyalty**
- Earn rate ৳100 = 1 point. Net sale ৳1,250.00, of which ৳200.00 paid with points → points earned on 1,050.00 = **10**

**T14 — Formatting**
- `12345678` paisa → `৳1,23,456.78` · Bangla digits → `৳১,২৩,৪৫৬.৭৮` · `-5000` → `-৳50.00`

**T15 — Consistency (property test)**
- Generate 1,000 random carts (random prices, quantities, discounts, inclusive/exclusive tax, rounding modes).
- For each, assert:
  - Σ line shares = cart discount
  - Σ payments + due = grand total
  - receipt total = saved sale total = report total for that day
  - full return refund + rounding adjustment = grand total

**T16 — Report vs database**
- Seed a fixed dataset (30 sales, 3 returns, 1 void, 2 purchases, 4 expenses, 2 shifts) in an in-memory Room DB.
- Assert that every report (sales summary, by payment method, by category, VAT, P&L, stock value, shift Z) equals hand-calculated values stored in `core-testing/GoldenDataset.kt`.

---

## 4. Gaps to close in what already exists

Check each item. If it is missing or incomplete, build it. Mark each one done in `PROGRESS.md`.

### 4.1 Sync & backend (Supabase)
- [ ] **Pull sync**, not only push: per-table `updated_at` cursor, paging, upsert locally, tombstones (`is_deleted`).
- [ ] **Idempotent push**: client-generated UUIDv7 used as the primary key; use upsert `on conflict (id) do update` only for master data. Sales, payments, stock movements and ledger entries are insert-only.
- [ ] Server timestamp: a Postgres trigger sets `server_updated_at = now()` on every insert/update.
- [ ] **Row Level Security** on every table: a user can only read/write rows where `business_id` = their business, plus role checks for sensitive tables. Write SQL migrations in `/supabase/migrations` and tests for the policies.
- [ ] Conflict handling for master data (products, customers, prices): last-write-wins by `updated_at`. If both sides changed, save the loser in a `sync_conflicts` table and show it in Settings → Sync → Conflicts.
- [ ] Sync status in the top bar: Online / Offline / Syncing / N pending / Error. A screen lists pending and failed items with a retry button.
- [ ] Device registration with a device code (D01, D02…) for invoice numbers: `{BRANCH}-{DEVICE}-{YYMMDD}-{SEQ}`. Check that numbers are unique across devices while offline.
- [ ] Two-device scenario test: both offline, both sell the same product, both reconnect → no duplicates, stock correct on both.

### 4.2 Bangladesh-specific
- [ ] Payment methods **bKash, Nagad, Rocket, Upay** (and card, bank, cash) with transaction ID and payer phone. "Mobile Money" alone is not enough.
- [ ] **Customer due book (baki khata)**: customer ledger, due collection screen, due statement PDF, due reminder by SMS/WhatsApp share intent (in Bangla and English).
- [ ] **Supplier ledger**: supplier payable, partial payments, supplier statement.
- [ ] **Full Bangla UI** (`values-bn`), Bangla product names, Bangla digits option, Bangla font (Noto Sans Bengali / Hind Siliguri).
- [ ] **Bangla receipt printing as a bitmap** (most thermal printers have no Bangla font).
- [ ] BDT lakh/crore number format.
- [ ] VAT settings matching NBR practice (standard 15%, reduced rates, VAT-exempt items). Add an option to print **BIN** on the receipt and produce a **Mushak-6.3-style invoice** layout (A4 PDF) for VAT-registered shops. Mark it "for reference" and let the owner check it with their accountant.

### 4.3 Sales & shifts
- [ ] **X-report** (mid-shift) and **Z-report** (close) printing, using the T10 formula.
- [ ] Cash in / cash out (petty cash) with reason.
- [ ] Quick cash buttons (৳100 / 500 / 1000 / exact) and change display.
- [ ] Coupon codes and cart-level promotions (see 5.1).
- [ ] Cart survives app kill (persisted draft cart).
- [ ] Receipt QR code with the invoice number. Scanning it on the Returns screen opens that sale.
- [ ] Share receipt as PDF via WhatsApp/SMS/email.
- [ ] Reprint any past receipt.

### 4.4 Inventory & purchases
- [ ] **Batch & expiry** with FEFO selection at sale time (needed for pharmacy and grocery). Expiry report and alerts.
- [ ] **Stock count sessions** (scan, compare, post differences as adjustments).
- [ ] **Stock transfers** between branches with an "in transit" state.
- [ ] **Purchase returns** to supplier.
- [ ] Unit conversion (buy by box of 12, sell by piece).
- [ ] Low-stock alerts and a reorder suggestion: `reorderQty = (avgDailySales × leadTimeDays + safetyStock) − onHand`.
- [ ] `StockIntegrityChecker` (see 2.5).

### 4.5 Security, audit & reliability
- [ ] **Audit log** table + screen: login/logout, price override, discount over limit, refund, void, delete, stock adjustment, settings change, drawer open, manager override. Store user, device, time, and before/after values.
- [ ] Auto-lock after idle time; optional biometric unlock.
- [ ] Automatic daily encrypted backup (keep the last 7) and a tested restore.
- [ ] Process-death safety: `SavedStateHandle` in ViewModels.
- [ ] R8 release build works (keep rules for Room, Ktor, Supabase, kotlinx-serialization, SQLCipher).

### 4.6 Tooling
- [ ] Upgrade to **Kotlin 2.x** with the Compose compiler Gradle plugin, latest stable AGP, Compose BOM, Room (KSP), Hilt (KSP). Fix all deprecations. Do this as its own commit with a green loop before any feature work.
- [ ] **Kover** coverage. Aim for at least 85% on `core-model`, `core-data`, `core-sync` and `core-printing`.
- [ ] GitHub Actions: build + unit tests + lint + detekt + Kover report on each push/PR.
- [ ] Baseline Profile for the sales screen. Check that product search over 50,000 products returns in under 100 ms (benchmark test).

---

## 5. New features to add (in this order, after Sections 1–4 are green)

### 5.1 Promotions engine
- Rule types: % off a category, buy X get Y free (BOGO), buy 2+ get a price, combo/bundle price, time-based (happy hour), customer-group price (wholesale/VIP), min-cart-amount discount, coupon codes with a usage limit and expiry.
- Apply the rules **before step 4 of 2.2** and store which promotion was applied to each line.
- Clear rule for stacking: best price for the customer, no stacking unless the rule says so.
- Unit tests for every rule type and for conflicts between rules.

### 5.2 Quotations, orders & invoices
- Quotation/estimate → convert to sale.
- Customer orders with an advance payment (the advance goes to the customer ledger) → deliver later.
- A4 invoice PDF with business logo, BIN and terms.

### 5.3 Electronics / serial tracking
- Optional **serial/IMEI** per unit: capture on purchase, choose on sale, search sale history by IMEI.
- Warranty period per product; warranty lookup by serial or invoice.

### 5.4 Pharmacy mode
- Generic name, strength, form, manufacturer; search by generic.
- Batch + expiry required; block sale of expired stock; near-expiry discount suggestion.
- Sell by strip/box with unit conversion.

### 5.5 Restaurant improvements
- Modifiers and add-ons with price, required/optional groups.
- Split bill (by item and by amount) and merge tables.
- Order types: dine-in, takeaway, delivery (with delivery charge). Manually tag orders from delivery platforms (Foodpanda/Pathao Food) as a channel for reporting.
- Kitchen Display screen mode on a second tablet over local network/sync.

### 5.6 Customer-facing display
- A second-screen mode (Android `Presentation` API or a second device) showing cart lines, total, payment QR and a thank-you message.

### 5.7 Owner multi-branch dashboard
- Cloud aggregates (Supabase SQL views or functions) of daily sales, profit, stock value and due per branch.
- Owner sees all branches; manager sees their own branch only.
- Branch comparison charts.

### 5.8 Notifications & automation
- Local notifications: low stock, expiry, shift not closed by a set time, sync failing for more than 24 h, high customer due.
- Daily summary notification to the owner (sales, profit, cash) at a chosen time.
- Scheduled report e-mail/share (PDF) — optional.

### 5.9 Hardware
- Label printer support (thermal label, 40×30 mm and 50×25 mm) for barcode labels.
- Cash drawer kick via the printer, with an audit log entry.
- Bluetooth/USB weighing scale (read weight via serial). This is optional; build it behind an interface.

### 5.10 Data import/export & onboarding
- Import customers and suppliers (CSV/XLSX) with opening balances.
- Opening stock import.
- Sample product catalogs per business type (grocery, pharmacy, clothing, electronics, restaurant).
- In-app help/tutorial overlays for first use of Sales, Products and Shift close.

### 5.11 Subscription / licensing (prepare only)
- Plan limits (devices, branches, products) read from Supabase. Show a grace period when offline for more than N days.
- Do **not** add a real payment integration yet. Build the structure and a "Contact sales" screen.

---

## 6. Order of work

1. Write `AUDIT.md` (Section 1).
2. Kotlin/AGP/library upgrade (4.6), green loop.
3. Money migration to `Long` paisa + `PricingEngine` refactor (Section 2) + golden tests T1–T16 (Section 3). **Do not start anything else until all golden tests pass.**
4. Fix every report and the receipt so they read stored values. Re-run T15 and T16.
5. Gaps 4.1 → 4.5.
6. New features 5.1 → 5.11.
7. Final pass: Bangla translation complete, accessibility (TalkBack, font scale 200%), performance, release build, README update.

At the end of each step, give me a short report:
- What changed
- Tests (passed / failed / new)
- Bugs found and fixed — **especially calculation bugs, with before → after numbers**
- Decisions made
- Next step

Then continue unless I say stop.

---

## 7. Definition of Done for this phase

- [ ] `AUDIT.md` complete; every listed problem fixed or explained
- [ ] No `Double`/`Float`/`REAL` used for money anywhere (the grep in Section 1 returns no production hits)
- [ ] Golden tests T1–T16 all pass
- [ ] Receipt total = saved sale total = report total for every sale in the golden dataset
- [ ] Pull + push sync with RLS, conflict screen, two-device offline test passing
- [ ] All items in Section 4 checked
- [ ] Features 5.1–5.6 complete (5.7–5.11 complete or documented as next phase in `PROGRESS.md`)
- [ ] `assembleRelease`, unit tests, instrumented tests, lint and detekt all green; Kover targets met
- [ ] English and Bangla UI complete; README updated
