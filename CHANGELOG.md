# Changelog

## Version 1.2 (v1.2.0) - 2026-12-19
- Added **Multi-Language Support (English & हिन्दी / Hindi)** with **English as the default language**.
- Added a top-right language switcher (`EN ▾` / `हिं ▾`) persisted locally across restarts.
- Translated all screens, dialogs, menus, toasts, date prefixes, and shareable text/PDF wage slips (`values/strings.xml` and `values-hi/strings.xml`).

## Version 1.3 (v1.3.0) - 2026-12-19
- Redesigned the **Wage Slip PDF** into a **multi-colour receipt-style A4 PDF** featuring the **KhetLedger** logo, app header banner, worker/task card, 4-column summary KPI cards, styled payment & attendance tables with coloured status pills, and a footer with **Manish Choudhary** and **https://github.com/MrManiesh/KhetLedger**.
- Replaced `PrintManager` with direct offline `PdfDocument` generation and a read-only `SlipContentProvider` so **View PDF Receipt**, **Share PDF Receipt**, and **Save PDF Receipt to Phone** work reliably without crashes.

---

## Core Features (In Short)
- **100% Offline & Private**: Pure Java + local SQLite (`khetledger.db`) with zero internet permission.
- **Isolated Field Tasks & Seasons**: Active & Completed tabs; completely separate workers, attendance, and wage ledgers per task.
- **Fast Daily Attendance**: One-tap Full (`1×`), Half (`0.5×`), and Absent (`0×`), plus optional Overtime/Bonus (`+`) or Deduction (`-`).
- **Worker Ledger & Bulk Payout**: Track earned wages, advances/payments, balance due, copy workers across tasks, search/sort lists, and settle dues in bulk.
- **Wage Slips & Dashboard**: Share text/PDF receipts, filter Dashboard by Task & Date Range, export CSV reports, and backup/restore local JSON files.
