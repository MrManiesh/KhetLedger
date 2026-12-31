<p align="center">
  <img src="docs/logo.png" alt="KhetLedger Logo" width="128" />
</p>

<h1 align="center">KhetLedger</h1>

<p align="center">
  <strong>100% Offline Android Field Worker Attendance &amp; Wage Ledger</strong>
</p>

<p align="center">
  Built in pure Java with local SQLite storage &bull; Zero internet permission &bull; Indian Rupee (₹) accounting
</p>

<p align="center">
  <a href="https://github.com/MrManiesh/KhetLedger/releases/latest">
    <img src="https://img.shields.io/badge/Download-APK%20v1.5.0-276342?style=for-the-badge&logo=android" alt="Download APK" />
  </a>
  <img src="https://img.shields.io/badge/Min%20SDK-24%20(Android%207.0)-153B27?style=for-the-badge" alt="Min SDK 24" />
  <img src="https://img.shields.io/badge/Offline-100%25%20Local-D99B38?style=for-the-badge" alt="100% Offline" />
</p>

---

## Overview

**KhetLedger** is a lightweight, standalone Android application designed for farmers and field managers to manage daily worker attendance, track daily wages, record payments/advances, and monitor field expenses completely offline.

Each field task or season (for example, *Cutting the Field*, *Jeera Field*, *Weeding*, or *Harvesting*) is kept **strictly isolated**—with its own workers, daily attendance sheet, wage calculations, and payment history.

---

## Features

- **100% Offline & Private**: Requests zero permissions (no `INTERNET` permission). All records stay locally on your phone in SQLite (`khetledger.db`).
- **Multi-Language & Theme Support**: Defaults to **English** and **System Theme**, with instant top-right switchers for **Language (`EN ▾` / `हिं ▾`)** and **Theme (`System Default` / `Light` / `Dark`)** across all screens, dialogs, and receipts.
- **Task & Season Isolation (Active & Completed)**: Create separate field tasks with optional season notes. Workers, attendance, and wage ledgers in one task have zero overlap with any other task. Mark finished seasons as **Completed** to keep your main Tasks list tidy while retaining all history on the Dashboard.
- **Copy Workers Across Tasks**: One-time import of worker names and basic wages from another task into a new task without linking them.
- **Fast Daily Attendance + Overtime/Deductions**:
  - One-tap **Full Day** (`1.0×` wage), **Half Day** (`0.5×` wage), or **Absent** (`0×`) marking per worker.
  - Long-press a row (or tap `± Adj`) to add optional **Overtime / Bonus (`+`)** or **Deduction (`-`)** with a note.
  - Step day-by-day (`<` / `>`) or jump to any date with the calendar picker, plus quick **All Full / Clear Day** action.
- **Search, Sort & Bulk Settlement**:
  - Search workers by name and sort by **Name (A-Z)**, **Highest Due**, or **Most Days**.
  - **Bulk Settle Due**: Mark remaining balances as paid for multiple workers in one transaction.
- **Worker Wage & Payment Ledger + Shareable Slip**:
  - Add workers with just **Name** and **Basic Daily Wage (`₹`)**.
  - View each worker's effective days (`Full · Half · Absent`), overtime/adjustments, **Total Earned**, **Paid / Advances**, and **Balance Due** (with circular initial avatars and a green **`Settled ✓`** badge when cleared).
  - Interactive **Monthly Attendance Calendar Grid** (`< Month Year >`) with colour-coded days and tap-to-mark/edit attendance & overtime/deductions.
  - **Share Wage Slip** as formatted text (WhatsApp / SMS) or as a multi-colour receipt-style **PDF** (View, Share, or Save offline).
- **Owner Dashboard, 7-Day Chart & PDF Statements**:
  - Shows **Total Field Expense (`₹`)**, **Paid / Advances**, **Balance Due**, **Workers Worked**, and **Total Work-Days**.
  - Interactive **7-Day Activity Bar Chart** showing daily field expenses (`₹`) and worker counts (tap any bar for details).
  - Filter by **Task** and **Date Range** (*All Time*, *Today*, *Last 7 Days*, *This Month*, or *Custom Range*).
  - Generate multi-colour **PDF Field Statements** with bold **`TOTAL`** summary rows (for *All Tasks* or a single *Task*, across *All Dates* or *From – To* dates, with optional daily log) from the Dashboard, inside any Task, or from **Export & Backup**.
  - Per-task breakdown cards for instant drill-down.
- **CSV Reports & JSON Backup/Restore**:
  - Export **All Tasks Summary (`.csv`)** or per-task detailed **`.csv`** (worker summary + full daily attendance log).
  - Save and restore full local **`.json` backups** via Android's Storage Access Framework (no storage permission required).

---

## Screenshots

### Core App &amp; Multi-Language
| Dashboard &amp; Task Filters | English &amp; Hindi Language Switcher | Active &amp; Completed Tasks |
| :---: | :---: | :---: |
| <img src="docs/screenshots/01_dashboard.jpg" width="240" alt="Dashboard" /> | <img src="docs/screenshots/02_language_switcher.jpg" width="240" alt="Language Switcher" /> | <img src="docs/screenshots/03_tasks_active_completed.jpg" width="240" alt="Active and Completed Tasks" /> |

### Attendance, Search/Sort &amp; Worker Ledger
| Daily Attendance &amp; Overtime (`+₹50`) | Workers, Copy &amp; Bulk Settle | Task Options Menu |
| :---: | :---: | :---: |
| <img src="docs/screenshots/04_daily_attendance.jpg" width="240" alt="Daily Attendance" /> | <img src="docs/screenshots/05_workers_wages.jpg" width="240" alt="Workers and Wages" /> | <img src="docs/screenshots/10_task_menu.jpg" width="240" alt="Task Menu" /> |

### Per-Worker Wage Slips &amp; Multi-Colour Receipt PDF
| Worker Ledger &amp; History | Share Slip Options | Multi-Colour Wage Receipt PDF |
| :---: | :---: | :---: |
| <img src="docs/screenshots/06_worker_detail.jpg" width="240" alt="Worker Detail" /> | <img src="docs/screenshots/07_share_slip_options.jpg" width="240" alt="Share Wage Slip Options" /> | <img src="docs/screenshots/08_worker_receipt_pdf.jpg" width="240" alt="Worker Wage Receipt PDF" /> |

### Date-Range / Per-Task Statements &amp; Offline Backup
| Export &amp; Backup Tab | Per-Task Export Chooser | Generate Statement Dialog | Multi-Colour Field Statement PDF |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/11_export_backup.jpg" width="210" alt="Export and Backup" /> | <img src="docs/screenshots/09_task_export_options.jpg" width="210" alt="Task Export Options" /> | <img src="docs/screenshots/12_statement_dialog.jpg" width="210" alt="Generate PDF Statement Dialog" /> | <img src="docs/screenshots/13_statement_pdf.jpg" width="210" alt="Field Statement PDF" /> |

---

## Download & Install

1. Download **`KhetLedger-v1.5.0.apk`** from the [Releases page](https://github.com/MrManiesh/KhetLedger/releases/latest).
2. Open it from your phone's **Downloads** / **Files** app and tap **Install**.

---

## Tech Stack &amp; Project Structure

- **Language**: Pure Java (`--release 11`, `minSdkVersion 24`, `targetSdkVersion 34`)
- **UI**: Native Android SDK views &amp; VectorDrawables (no external libraries)
- **Database**: Local `SQLiteOpenHelper` with foreign-key cascading (`tasks`, `workers`, `attendance`, `payments`)
- **Build Toolchain**: Direct compilation via `aapt2`, `javac`, `d8`, and `apksigner` (no Gradle required)

```text
.
├── AndroidManifest.xml
├── build.sh                        # Builds & signs APK via aapt2, javac, d8, apksigner
├── docs/
│   ├── logo.png                    # High-res app logo (PNG)
│   └── screenshots/                # App screenshots
├── res/
│   ├── drawable/                   # Adaptive icon layers, vector icons & card shapes
│   ├── layout/                     # Activity, card, row, and dialog layouts
│   ├── mipmap-*/                   # Launcher icons (adaptive v26 + PNG fallbacks)
│   ├── values/                     # English strings, colors, and Material Light theme
│   ├── values-hi/                  # Hindi (हिन्दी) localization strings
│   └── values-night/               # Forest-dark theme colors & styles (Dark Mode)
└── src/com/khetledger/app/
    ├── db/DatabaseHelper.java      # SQLite schema, CRUD, and dashboard aggregations
    ├── model/                      # Task, Worker, Attendance, Payment, Chart & Summary models
    ├── ui/                         # Activities, MiniBarChartView, StatementHelper & UI helpers
    └── util/                       # Rupee formatting, ISO dates, Locale/Theme, PDF slips, CSV & JSON backup
```

---

## Building from Source

Requires **Java 11+**, **Android SDK Platform 34** (`android.jar`), **`aapt2`**, **`d8`**, **`apksigner`**, **`keytool`**, and **`python3`**:

```bash
chmod +x build.sh
./build.sh
```

The signed, 4-byte-aligned APK is generated at `dist/KhetLedger-v1.5.0.apk`.

---

## Changelog

See [CHANGELOG.md](CHANGELOG.md) for full details:

- **Version 1.5 (`v1.5.0`)**: Added **Dark Mode (`values-night`)** + top-right **Theme Switcher** (`System Default`, `Light`, `Dark`), **7-Day Activity Bar Chart** on Dashboard, **Monthly Attendance Calendar Grid** on Worker Detail, worker initial avatars + **`Settled ✓`** badge + FAB clearance, and **Statement PDF `TOTAL` rows** + header counter alignment.
- **Version 1.4 (`v1.4.0`)**: Added **Date-Range & Per-Task PDF Statements** with the multi-colour receipt layout (logo, banner, 4 KPI cards, Task Breakdown, Worker Summary, Payments, optional Daily Log, and author/GitHub footer), accessible from Dashboard, Export & Backup, and inside any Task.
- **Version 1.3 (`v1.3.0`)**: Redesigned the **Wage Slip PDF** into a **multi-colour receipt** with the KhetLedger logo, app name, KPI cards, coloured status pills, and footer (**Manish Choudhary** + GitHub link); switched to direct offline `PdfDocument` + `SlipContentProvider` for reliable **View / Share / Save PDF**.
- **Version 1.2 (`v1.2.0`)**: Added **Multi-Language support (English & Hindi)** with **English as default** and a top-right switcher (`EN ▾` / `हिं ▾`) across all screens, dialogs, and wage slips.

### Features in Short
- 100% offline SQLite ledger (zero internet permission)
- Multi-language UI (English default & हिन्दी) + Dark Mode (System Default / Light / Dark)
- Dashboard 7-day activity chart & Monthly worker attendance calendar grid
- Isolated Active & Completed tasks with separate worker lists
- One-tap Full / Half / Absent attendance + optional Overtime / Deduction
- Copy workers across tasks, Search & Sort, Bulk "Settle Due" payout & `Settled ✓` badges
- Multi-colour PDF Receipts & Date/Task Statements (`TOTAL` rows), Text slips, CSV export & JSON backup/restore
