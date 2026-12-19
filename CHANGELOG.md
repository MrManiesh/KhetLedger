# Changelog

All notable changes to **KhetLedger** are documented in this file.

## [1.2.0] - 2026-12-19

### Added
- **Multi-Language Support (English & Hindi)**:
  - **English** is the default language.
  - Added a top-right language selector (`EN ▾` / `हिं ▾`) to switch anytime between **English** and **हिन्दी (Hindi)**, persisted locally across app restarts.
  - Translated all screens, dialogs, menus, toasts, date prefixes, and shareable text/PDF worker wage slips (`res/values/strings.xml` and `res/values-hi/strings.xml`), while keeping SQLite ISO dates consistent.

## [1.1.0] - 2026-12-19

### Added
- **Copy Workers from Another Task**: One-time isolated import of worker names and basic daily wages from another task without linking tasks.
- **Shareable Worker Wage Slip (Text / PDF)**: Share a formatted worker summary via WhatsApp/SMS or print/save an offline PDF slip.
- **Active vs. Completed (Archived) Tasks**: Separate Active and Completed tabs in Tasks while preserving all historical totals on the Dashboard and in exports.
- **Search & Sort for Worker Lists**: Live name search and sorting by *Name (A-Z)*, *Highest Due*, or *Most Days* inside both Daily Attendance and Workers & Wages.
- **Bulk "Settle Due" Payout**: Record settlement payments across multiple workers with remaining balances in one transaction.
- **Optional Overtime / Bonus / Deduction**: Long-press any attendance row or tap `± Adj` to add extra pay (`+`) or deductions (`-`) with an optional note, included in CSV/JSON exports.

## [1.0.0] - 2026-12-19

### Added
- Initial 100% offline Android app in pure Java (`minSdk 24`, `targetSdk 34`) with local SQLite storage (`khetledger.db`).
- Isolated field tasks/seasons, worker management (Name + Basic Daily Wage `₹`), and one-tap Full Day (`1×`), Half Day (`0.5×`), and Absent (`0×`) daily attendance.
- Payment/advance tracking, Owner Dashboard with Task & Date Range filters, CSV report exports, and full local JSON backup & restore.
