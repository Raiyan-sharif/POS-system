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

