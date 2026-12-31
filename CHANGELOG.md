# Changelog

## Version 1.5 (v1.5.0) - 2026-12-31
- **Dark Mode & Theme Switcher**: Added a forest-dark theme (`values-night`) for comfortable evening use and an in-app **Theme Switcher** button in the top-right header (**System Default** by default, or **Light** / **Dark**) persisted locally across all screens.
- **7-Day Activity Bar Chart (Dashboard)**: Added a lightweight custom-drawn emerald & wheat-gold mini bar chart showing the last 7 days of daily field expenses (`₹`) and worker attendance counts; tap any bar to view that day's breakdown.
- **Monthly Attendance Calendar Grid (Worker Detail)**: Added an interactive monthly calendar (`< Month Year >`) with colour-coded status tiles (**Green** = Full, **Amber** = Half, **Red** = Absent, **Gold dot** = Overtime/Deduction) — tap any date to mark, edit, or remove attendance and adjustments.
- **Worker Card & FAB Overlap Polish**: Added circular initial badges on attendance and worker ledger rows, a green **`Settled ✓`** badge when a worker's balance due is `₹0`, and bottom scroll clearance so floating action buttons never cover the last card's actions.
- **Statement PDF Totals & Header Alignment**: Added bold **`TOTAL`** summary rows to both the **Task Breakdown** and **Worker-Wise Summary** tables in PDF statements, and repositioned the banner pill and continuation badge away from the top-right corner so PDF viewer page counters don't overlap them.
- **Localization**: Added full **English** and **हिन्दी (Hindi)** translations for all new UI elements, theme options, calendar labels, chart hints, and PDF total rows.

## Version 1.4 (v1.4.0) - 2026-12-19
- Added **Date-Range & Per-Task PDF Statements** with the same multi-colour receipt design (KhetLedger logo, header banner, scope & period card, 4-column summary KPI cards, Task Breakdown, Worker-Wise Summary, Payments & Advances table, optional Day-by-Day Attendance Log with coloured status pills, and footer with **Manish Choudhary** & GitHub link).
- Accessible directly from **Dashboard** (`Get Statement (PDF)` pre-filled with active filters), **Export & Backup** (`PDF Field Statements`), and inside any **Task** (`Export` icon or `⋮` menu → `PDF Statement`) with one-tap **View**, **Share**, or **Save** offline.
- Localized all new statement screens and PDF labels across **English** and **हिन्दी (Hindi)**.

## Version 1.3 (v1.3.0) - 2026-12-19
- Redesigned the **Per-Worker Wage Slip PDF** into a **multi-colour receipt-style A4 PDF** featuring the **KhetLedger** logo, app header banner, worker/task card, 4-column summary KPI cards, styled payment & attendance tables with coloured status pills, and a footer with **Manish Choudhary** and **https://github.com/MrManiesh/KhetLedger**.
- Replaced `PrintManager` with direct offline `PdfDocument` generation and a read-only `SlipContentProvider` so **View PDF Receipt**, **Share PDF Receipt**, and **Save PDF Receipt to Phone** work reliably without crashes.

## Version 1.2 (v1.2.0) - 2026-12-19
- Added **Multi-Language Support (English & हिन्दी / Hindi)** with **English as the default language**.
- Added a top-right language switcher (`EN ▾` / `हिं ▾`) persisted locally across restarts.
- Translated all screens, dialogs, menus, toasts, date prefixes, and shareable text/PDF wage slips (`values/strings.xml` and `values-hi/strings.xml`).

---

## All Features (In Short)
- **100% Offline & Private**: Pure Java + local SQLite (`khetledger.db`) with zero internet permission.
- **Multi-Language & Theme Support**: English (default) & Hindi switcher, plus Dark Mode (`System Default`, `Light`, `Dark`) from the top-right header.
- **Isolated Field Tasks & Seasons**: Active & Completed tabs; completely separate workers, attendance, and wage ledgers per task.
- **Fast Daily Attendance & Calendar View**: One-tap Full (`1×`), Half (`0.5×`), and Absent (`0×`), optional Overtime/Bonus (`+`) or Deduction (`-`), plus an interactive Monthly Attendance Calendar on each worker's page.
- **Worker Ledger & Bulk Payout**: Track earned wages, advances/payments, balance due (`Settled ✓` badge when cleared), copy workers across tasks, search/sort lists, and settle dues in bulk.
- **Dashboard Analytics & Multi-Colour PDFs**: 7-day daily expense & worker bar chart, per-worker wage slips, From–To date-range & per-task PDF statements with `TOTAL` rows, WhatsApp/SMS text slips, CSV exports, and JSON backup/restore.
