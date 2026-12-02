# Dhamu Budget – મારો હિસાબ

An offline-first Android personal finance management application built with **Kotlin**, **Jetpack Compose**, **Material Design 3**, and **Room Database** (`minSdk = 29` / Android 10+).

## Features

- **100% Offline-First**: Local Room SQLite storage, zero mandatory login, zero subscriptions, zero external data transmission.
- **Trilingual Support**: Gujarati (`ગુજરાતી` default), English, and Hindi (`हिन्दी`) with bundled `Noto Sans Gujarati`, `Noto Sans Devanagari`, `Plus Jakarta Sans`, and `JetBrains Mono` fonts.
- **Preloaded Baseline (Dec 2026 & Jan 2027)**:
  - **Dec 2026** (`02-12-2026` to `31-12-2026`): Income `₹4,850` (6 cancelled tiffins), Expenses `₹4,225`, Final Savings `₹300`, Extra Budget `₹325` (`₹150` protected reserve + `₹175` spendable).
  - **Jan 2027**: Income `₹4,775` (7 cancelled tiffins), Expenses `₹2,415`, Final Savings `₹1,360`, Extra Budget `₹1,000` (`₹150` protected reserve + `₹850` spendable). Combined savings: `₹1,660`.
  - **Separate Opening Cash Balance**: `₹400` maintained separately from monthly budget records.
- **Income Manager**: Tiffin-cycle formula `(Payable − Cancelled) × Price + Additional`, unlimited sources (Daily, Weekly, Monthly, Custom Interval, One-Time), date-specific cancelled tiffin logging, and expected vs. received overrides without cross-month double counting.
- **Expense Manager**: Type A (One-Time) & Type B (Recurring) with exact calendar math (28/29/30/31 days, leap years), pause/resume, partial payments, editable due dates preserving history, and carry-forward without double counting.
- **Advanced Editable Rules Engine (`Rules & Settings`)**: All 15 financial parameters editable via UI, rule toggles, execution order reordering, custom `IF / AND / OR / THEN` builder, live preview, validation (circular rules, division by zero, negative/contradictory limits), rule version history, undo/redo/reset, and locked report preservation.
- **Offline A4 PDF Reports**: Gujarati Unicode & `₹` support, Pie & Bar charts, customizable sections, in-app page preview (`PdfRenderer`), save to `Downloads/DhamuBudget/`, Share, and System Print.
- **Financial Simulator**: Isolated sandbox for Best-Case, Worst-Case, Custom, and 12-month Annual projections.
- **Backup, Security & Reminders**: JSON backup/restore, Excel-compatible UTF-8 BOM CSV export, optional PIN + Biometric lock, and 7 configurable offline WorkManager notifications.

## Build & Installation Instructions

### Prerequisites
- JDK 17+
- Android SDK Platform 36 (`compileSdk = 36`, `minSdk = 29`)
- Gradle 8.x+

### Build Debug & Release APKs
```bash
# Run all unit & Robolectric tests
gradle :app:testDebugUnitTest

# Build installable Debug APK
gradle :app:assembleDebug
# Output: app/build/outputs/apk/debug/app-debug.apk
```

### Install on Device
```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Architecture & Schema
- `domain/engine/FinancialRuleEngine.kt`: Pure deterministic savings, tiffin income, calendar recurrence, and custom IF/THEN engine.
- `data/local/`: Room Entities, DAOs, `DhamuDatabase`, `DatabaseSeeder`, and `SettingsDataStore`.
- `service/`: `PdfReportGenerator`, `BackupManager`, `ReminderWorker`, and `BiometricHelper`.
- `docs/DATABASE_SCHEMA.md`: Detailed SQLite/Room table definitions.
