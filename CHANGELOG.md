# Changelog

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
- **Multi-Language (English & Hindi)**: English default with instant top-right language switcher (`EN ▾` / `हिं ▾`).
- **Isolated Field Tasks & Seasons**: Active & Completed tabs; completely separate workers, attendance, and wage ledgers per task.
- **Fast Daily Attendance**: One-tap Full (`1×`), Half (`0.5×`), and Absent (`0×`), plus optional Overtime/Bonus (`+`) or Deduction (`-`).
- **Worker Ledger & Bulk Payout**: Track earned wages, advances/payments, balance due, copy workers across tasks, search/sort lists, and settle dues in bulk.
- **Multi-Colour PDF Receipts & Statements**: Per-worker wage slips plus From–To date-range and per-task PDF statements (View, Share, or Save offline), alongside WhatsApp/SMS text slips, CSV exports, and JSON backup/restore.
