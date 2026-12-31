package com.khetledger.app.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.RadioButton;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import com.khetledger.app.R;
import com.khetledger.app.db.DatabaseHelper;
import com.khetledger.app.model.AttendanceRecord;
import com.khetledger.app.model.StatementData;
import com.khetledger.app.model.Task;
import com.khetledger.app.model.TaskSummary;
import com.khetledger.app.model.Worker;
import com.khetledger.app.model.WorkerSummary;
import com.khetledger.app.util.DateUtils;
import com.khetledger.app.util.ExportImportUtils;
import com.khetledger.app.util.FormatUtils;
import com.khetledger.app.util.LocaleHelper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Displays a single isolated field task with Daily Attendance and Workers & Wages tabs.
 */
public class TaskDetailActivity extends Activity {

    public static final String EXTRA_TASK_ID = "extra_task_id";
    private static final int REQ_EXPORT_TASK_CSV = 2001;
    private static final int REQ_SAVE_TASK_STATEMENT_PDF = 2002;

    private static final int SUBTAB_ATTENDANCE = 0;
    private static final int SUBTAB_LEDGER = 1;

    private static final int SORT_NAME = 0;
    private static final int SORT_HIGHEST_DUE = 1;
    private static final int SORT_MOST_DAYS = 2;

    private DatabaseHelper db;
    private long taskId;
    private Task currentTask;

    private int currentSubTab = SUBTAB_ATTENDANCE;
    private String selectedDate = DateUtils.todayIso();
    private String searchQuery = "";
    private int sortMode = SORT_NAME;
    private StatementData pendingStatementData;

    // Header & summary
    private TextView tvTaskName, tvTaskSeason;
    private TextView tvExpense, tvPaid, tvDue, tvWorkersDays;

    // Tabs & Search/Sort
    private TextView tabAttendance, tabWorkersLedger;
    private View panelAttendance, panelWorkersLedger;
    private EditText etWorkerSearch;
    private TextView btnClearSearch;
    private Spinner spWorkerSort;

    // Attendance views
    private TextView tvSelectedDate, tvDayStats;
    private TextView tvAttEmptyTitle, tvAttEmptyDesc;
    private LinearLayout attEmptyState, attendanceListContainer;

    // Workers ledger views
    private TextView tvLedgerEmptyTitle, tvLedgerEmptyDesc;
    private LinearLayout ledgerEmptyState, workersLedgerContainer;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(LocaleHelper.wrapContext(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_task_detail);

        db = DatabaseHelper.getInstance(this);
        taskId = getIntent().getLongExtra(EXTRA_TASK_ID, -1L);
        currentTask = db.getTaskById(taskId);
        if (currentTask == null) {
            finish();
            return;
        }

        bindViews();
        setupListeners();
        switchSubTab(SUBTAB_ATTENDANCE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        currentTask = db.getTaskById(taskId);
        if (currentTask == null) {
            finish();
            return;
        }
        refreshAll();
    }

    private void bindViews() {
        tvTaskName = findViewById(R.id.tvDetailTaskName);
        tvTaskSeason = findViewById(R.id.tvDetailTaskSeason);
        tvExpense = findViewById(R.id.tvTaskDetailExpense);
        tvPaid = findViewById(R.id.tvTaskDetailPaid);
        tvDue = findViewById(R.id.tvTaskDetailDue);
        tvWorkersDays = findViewById(R.id.tvTaskDetailWorkersDays);

        tabAttendance = findViewById(R.id.tabAttendance);
        tabWorkersLedger = findViewById(R.id.tabWorkersLedger);
        panelAttendance = findViewById(R.id.panelAttendance);
        panelWorkersLedger = findViewById(R.id.panelWorkersLedger);

        etWorkerSearch = findViewById(R.id.etWorkerSearch);
        btnClearSearch = findViewById(R.id.btnClearSearch);
        spWorkerSort = findViewById(R.id.spWorkerSort);

        tvSelectedDate = findViewById(R.id.tvSelectedDate);
        tvDayStats = findViewById(R.id.tvDayStats);
        tvAttEmptyTitle = findViewById(R.id.tvAttEmptyTitle);
        tvAttEmptyDesc = findViewById(R.id.tvAttEmptyDesc);
        attEmptyState = findViewById(R.id.attEmptyState);
        attendanceListContainer = findViewById(R.id.attendanceListContainer);

        tvLedgerEmptyTitle = findViewById(R.id.tvLedgerEmptyTitle);
        tvLedgerEmptyDesc = findViewById(R.id.tvLedgerEmptyDesc);
        ledgerEmptyState = findViewById(R.id.ledgerEmptyState);
        workersLedgerContainer = findViewById(R.id.workersLedgerContainer);
    }

    private void setupListeners() {
        findViewById(R.id.btnBackTask).setOnClickListener(v -> finish());
        findViewById(R.id.btnExportTaskCsv).setOnClickListener(v -> showExportChooser());
        findViewById(R.id.btnTaskDetailMenu).setOnClickListener(this::showTaskDetailMenu);

        tabAttendance.setOnClickListener(v -> switchSubTab(SUBTAB_ATTENDANCE));
        tabWorkersLedger.setOnClickListener(v -> switchSubTab(SUBTAB_LEDGER));

        etWorkerSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s == null ? "" : s.toString().trim().toLowerCase(Locale.US);
                btnClearSearch.setVisibility(searchQuery.isEmpty() ? View.GONE : View.VISIBLE);
                renderActiveTabList();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        btnClearSearch.setOnClickListener(v -> etWorkerSearch.setText(""));

        String[] sortOptions = new String[]{
                getString(R.string.sort_name),
                getString(R.string.sort_highest_due),
                getString(R.string.sort_most_days)
        };
        ArrayAdapter<String> sortAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, sortOptions);
        sortAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spWorkerSort.setAdapter(sortAdapter);
        spWorkerSort.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                sortMode = position;
                renderActiveTabList();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        findViewById(R.id.btnPrevDate).setOnClickListener(v -> {
            selectedDate = DateUtils.shiftDays(selectedDate, -1);
            renderAttendanceList();
        });
        findViewById(R.id.btnNextDate).setOnClickListener(v -> {
            selectedDate = DateUtils.shiftDays(selectedDate, 1);
            renderAttendanceList();
        });
        findViewById(R.id.btnPickDate).setOnClickListener(v ->
                UiHelper.showDatePicker(this, selectedDate, picked -> {
                    selectedDate = picked;
                    renderAttendanceList();
                }));

        findViewById(R.id.btnMarkAllFull).setOnClickListener(v -> handleMarkAllFull());
        findViewById(R.id.fabAddWorker).setOnClickListener(v -> showAddWorkerDialog());
        findViewById(R.id.btnAttEmptyCopy).setOnClickListener(v -> showCopyWorkersDialog());
        findViewById(R.id.btnCopyWorkers).setOnClickListener(v -> showCopyWorkersDialog());
        findViewById(R.id.btnBulkSettle).setOnClickListener(v -> showBulkSettleDialog());
    }

    private void showTaskDetailMenu(View anchor) {
        PopupMenu popup = new PopupMenu(this, anchor);
        popup.getMenu().add(0, 1, 0, R.string.edit_task);
        popup.getMenu().add(0, 2, 1, R.string.copy_workers_from_other);
        popup.getMenu().add(0, 3, 2, R.string.export_task_pdf);
        popup.getMenu().add(0, 4, 3, currentTask.isArchived ? R.string.move_to_active_tasks : R.string.mark_task_completed);
        popup.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == 1) {
                showEditTaskDialog();
            } else if (id == 2) {
                showCopyWorkersDialog();
            } else if (id == 3) {
                openTaskStatementDialog();
            } else if (id == 4) {
                boolean nextArchived = !currentTask.isArchived;
                db.setTaskArchived(taskId, nextArchived);
                currentTask = db.getTaskById(taskId);
                refreshHeaderAndTotals();
                Toast.makeText(this, nextArchived ? R.string.marked_completed : R.string.moved_to_active, Toast.LENGTH_SHORT).show();
            }
            return true;
        });
        popup.show();
    }

    private void switchSubTab(int subTab) {
        currentSubTab = subTab;
        panelAttendance.setVisibility(subTab == SUBTAB_ATTENDANCE ? View.VISIBLE : View.GONE);
        panelWorkersLedger.setVisibility(subTab == SUBTAB_LEDGER ? View.VISIBLE : View.GONE);

        int emPrimary = getColor(R.color.emerald_primary);
        int emSoft = getColor(R.color.emerald_soft);
        int emDark = getColor(R.color.emerald_dark);
        int white = getColor(R.color.bg_card);
        int muted = getColor(R.color.text_secondary);
        int border = getColor(R.color.border_subtle);

        UiHelper.styleTogglePill(tabAttendance, subTab == SUBTAB_ATTENDANCE,
                emSoft, emDark, emPrimary, white, muted, border);
        UiHelper.styleTogglePill(tabWorkersLedger, subTab == SUBTAB_LEDGER,
                emSoft, emDark, emPrimary, white, muted, border);

        refreshAll();
    }

    private void refreshAll() {
        refreshHeaderAndTotals();
        renderActiveTabList();
    }

    private void renderActiveTabList() {
        if (currentSubTab == SUBTAB_ATTENDANCE) {
            renderAttendanceList();
        } else {
            renderWorkersLedger();
        }
    }

    private void refreshHeaderAndTotals() {
        tvTaskName.setText(currentTask.name);
        String seasonText = currentTask.seasonNote;
        if (currentTask.isArchived) {
            String done = getString(R.string.completed_label);
            seasonText = seasonText.isEmpty() ? done : seasonText + " · " + done;
        }
        if (seasonText.isEmpty()) {
            tvTaskSeason.setVisibility(View.GONE);
        } else {
            tvTaskSeason.setVisibility(View.VISIBLE);
            tvTaskSeason.setText(seasonText);
        }

        TaskSummary ts = db.getTaskSummary(currentTask, null, null);
        tvExpense.setText(FormatUtils.formatRupees(ts.totalExpense));
        tvPaid.setText(FormatUtils.formatRupees(ts.totalPaid));
        tvDue.setText(FormatUtils.formatRupees(ts.getBalanceDue()));
        tvWorkersDays.setText(ts.totalWorkers + " · " + FormatUtils.formatDays(ts.totalEffectiveDays));
    }

    private List<WorkerSummary> getFilteredAndSortedSummaries() {
        List<WorkerSummary> all = db.getWorkerSummariesForTask(taskId);
        List<WorkerSummary> filtered = new ArrayList<>();
        for (WorkerSummary ws : all) {
            if (searchQuery.isEmpty() || ws.worker.name.toLowerCase(Locale.US).contains(searchQuery)) {
                filtered.add(ws);
            }
        }
        Collections.sort(filtered, (a, b) -> {
            if (sortMode == SORT_HIGHEST_DUE) {
                int cmp = Double.compare(b.getBalanceDue(), a.getBalanceDue());
                if (cmp != 0) return cmp;
            } else if (sortMode == SORT_MOST_DAYS) {
                int cmp = Double.compare(b.getEffectiveDays(), a.getEffectiveDays());
                if (cmp != 0) return cmp;
            }
            return a.worker.name.compareToIgnoreCase(b.worker.name);
        });
        return filtered;
    }

    private void renderAttendanceList() {
        tvSelectedDate.setText(DateUtils.formatDisplay(this, selectedDate));

        List<Worker> allWorkers = db.getWorkersForTask(taskId);
        List<WorkerSummary> visibleSummaries = getFilteredAndSortedSummaries();
        Map<Long, AttendanceRecord> attMap = db.getAttendanceMapForTaskAndDate(taskId, selectedDate);

        attendanceListContainer.removeAllViews();
        if (allWorkers.isEmpty()) {
            attEmptyState.setVisibility(View.VISIBLE);
            tvAttEmptyTitle.setText(R.string.no_workers_title);
            tvAttEmptyDesc.setText(R.string.no_workers_desc);
            findViewById(R.id.btnAttEmptyCopy).setVisibility(View.VISIBLE);
            tvDayStats.setText(getString(R.string.day_stats_fmt, 0, 0, 0, FormatUtils.formatRupees(0)));
            return;
        }
        if (visibleSummaries.isEmpty()) {
            attEmptyState.setVisibility(View.VISIBLE);
            tvAttEmptyTitle.setText(R.string.no_matching_workers);
            tvAttEmptyDesc.setText(getString(R.string.no_matching_workers_desc, etWorkerSearch.getText().toString().trim()));
            findViewById(R.id.btnAttEmptyCopy).setVisibility(View.GONE);
            updateDayStatsText(attMap);
            return;
        }
        attEmptyState.setVisibility(View.GONE);

        LayoutInflater inflater = LayoutInflater.from(this);
        for (WorkerSummary ws : visibleSummaries) {
            final Worker w = ws.worker;
            final View row = inflater.inflate(R.layout.item_attendance_row, attendanceListContainer, false);
            TextView tvAvatar = row.findViewById(R.id.tvAttAvatar);
            TextView tvName = row.findViewById(R.id.tvAttWorkerName);
            TextView tvWage = row.findViewById(R.id.tvAttWorkerWage);
            final TextView tvAdjChip = row.findViewById(R.id.tvAttAdjChip);
            final TextView tvEarned = row.findViewById(R.id.tvAttDayEarned);
            final TextView btnFull = row.findViewById(R.id.btnAttFull);
            final TextView btnHalf = row.findViewById(R.id.btnAttHalf);
            final TextView btnAbsent = row.findViewById(R.id.btnAttAbsent);

            tvAvatar.setText(UiHelper.getInitials(w.name));
            tvName.setText(w.name);
            tvWage.setText(FormatUtils.formatRupees(w.dailyWage) + getString(R.string.per_day_suffix));

            AttendanceRecord currentRec = attMap.get(w.id);
            applyAttendanceRowStyle(currentRec, tvEarned, tvAdjChip, btnFull, btnHalf, btnAbsent);

            btnFull.setOnClickListener(v -> toggleWorkerStatus(w, AttendanceRecord.STATUS_FULL, tvEarned, tvAdjChip, btnFull, btnHalf, btnAbsent));
            btnHalf.setOnClickListener(v -> toggleWorkerStatus(w, AttendanceRecord.STATUS_HALF, tvEarned, tvAdjChip, btnFull, btnHalf, btnAbsent));
            btnAbsent.setOnClickListener(v -> toggleWorkerStatus(w, AttendanceRecord.STATUS_ABSENT, tvEarned, tvAdjChip, btnFull, btnHalf, btnAbsent));

            tvAdjChip.setOnClickListener(v -> showDayAdjustmentDialog(w));
            row.setOnLongClickListener(v -> {
                showDayAdjustmentDialog(w);
                return true;
            });

            attendanceListContainer.addView(row);
        }

        updateDayStatsText(attMap);
    }

    private void toggleWorkerStatus(Worker worker, int targetStatus,
                                    TextView tvEarned, TextView tvAdjChip,
                                    TextView btnFull, TextView btnHalf, TextView btnAbsent) {
        Map<Long, AttendanceRecord> attMap = db.getAttendanceMapForTaskAndDate(taskId, selectedDate);
        AttendanceRecord existing = attMap.get(worker.id);

        if (existing != null && existing.status == targetStatus) {
            db.clearAttendance(worker.id, selectedDate);
            applyAttendanceRowStyle(null, tvEarned, tvAdjChip, btnFull, btnHalf, btnAbsent);
        } else {
            db.setAttendance(taskId, worker.id, selectedDate, targetStatus, worker.dailyWage);
            AttendanceRecord updated = db.getAttendanceMapForTaskAndDate(taskId, selectedDate).get(worker.id);
            applyAttendanceRowStyle(updated, tvEarned, tvAdjChip, btnFull, btnHalf, btnAbsent);
        }

        updateDayStatsText(db.getAttendanceMapForTaskAndDate(taskId, selectedDate));
        refreshHeaderAndTotals();
    }

    private void applyAttendanceRowStyle(AttendanceRecord rec, TextView tvEarned, TextView tvAdjChip,
                                         TextView btnFull, TextView btnHalf, TextView btnAbsent) {
        Integer status = rec == null ? null : rec.status;
        if (rec == null) {
            tvEarned.setText(R.string.not_marked);
            tvEarned.setTextColor(getColor(R.color.text_muted));
        } else if (rec.status == AttendanceRecord.STATUS_FULL) {
            tvEarned.setText(FormatUtils.formatRupees(rec.getEarnedAmount()));
            tvEarned.setTextColor(getColor(R.color.emerald_dark));
        } else if (rec.status == AttendanceRecord.STATUS_HALF) {
            tvEarned.setText(FormatUtils.formatRupees(rec.getEarnedAmount()));
            tvEarned.setTextColor(getColor(R.color.amber_text));
        } else {
            String absText = Math.abs(rec.extraAmount) >= 0.005
                    ? FormatUtils.formatRupees(rec.getEarnedAmount())
                    : getString(R.string.absent_zero);
            tvEarned.setText(absText);
            tvEarned.setTextColor(getColor(R.color.red_text));
        }

        if (rec != null && Math.abs(rec.extraAmount) >= 0.005) {
            String sign = rec.extraAmount > 0 ? "+" : "";
            tvAdjChip.setText(sign + FormatUtils.formatRupees(rec.extraAmount));
            if (rec.extraAmount > 0) {
                tvAdjChip.setBackground(UiHelper.makeRoundedRect(this, getColor(R.color.amber_bg), getColor(R.color.amber_border), 8));
                tvAdjChip.setTextColor(getColor(R.color.amber_text));
            } else {
                tvAdjChip.setBackground(UiHelper.makeRoundedRect(this, getColor(R.color.red_bg), getColor(R.color.red_border), 8));
                tvAdjChip.setTextColor(getColor(R.color.red_text));
            }
        } else {
            tvAdjChip.setText(R.string.adj_chip);
            tvAdjChip.setBackground(UiHelper.makeRoundedRect(this, getColor(R.color.bg_input), getColor(R.color.border_subtle), 8));
            tvAdjChip.setTextColor(getColor(R.color.text_muted));
        }

        int inactiveBg = getColor(R.color.bg_input);
        int inactiveText = getColor(R.color.text_secondary);
        int inactiveBorder = getColor(R.color.border_subtle);

        UiHelper.styleTogglePill(btnFull, status != null && status == AttendanceRecord.STATUS_FULL,
                getColor(R.color.emerald_primary), getColor(R.color.text_on_primary), getColor(R.color.emerald_dark),
                inactiveBg, inactiveText, inactiveBorder);

        UiHelper.styleTogglePill(btnHalf, status != null && status == AttendanceRecord.STATUS_HALF,
                getColor(R.color.amber_bg), getColor(R.color.amber_text), getColor(R.color.amber_border),
                inactiveBg, inactiveText, inactiveBorder);

        UiHelper.styleTogglePill(btnAbsent, status != null && status == AttendanceRecord.STATUS_ABSENT,
                getColor(R.color.red_bg), getColor(R.color.red_text), getColor(R.color.red_border),
                inactiveBg, inactiveText, inactiveBorder);
    }

    private void showDayAdjustmentDialog(final Worker worker) {
        AttendanceRecord rec = db.getAttendanceMapForTaskAndDate(taskId, selectedDate).get(worker.id);
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_day_adjustment, null);

        RadioButton rbFull = view.findViewById(R.id.rbAdjFull);
        RadioButton rbHalf = view.findViewById(R.id.rbAdjHalf);
        RadioButton rbAbsent = view.findViewById(R.id.rbAdjAbsent);
        RadioButton rbBonus = view.findViewById(R.id.rbAdjBonus);
        RadioButton rbDeduct = view.findViewById(R.id.rbAdjDeduct);
        EditText etAmount = view.findViewById(R.id.etAdjAmount);
        EditText etNote = view.findViewById(R.id.etAdjNote);

        int initStatus = rec == null ? AttendanceRecord.STATUS_FULL : rec.status;
        if (initStatus == AttendanceRecord.STATUS_HALF) rbHalf.setChecked(true);
        else if (initStatus == AttendanceRecord.STATUS_ABSENT) rbAbsent.setChecked(true);
        else rbFull.setChecked(true);

        if (rec != null && Math.abs(rec.extraAmount) >= 0.005) {
            if (rec.extraAmount < 0) rbDeduct.setChecked(true);
            else rbBonus.setChecked(true);
            etAmount.setText(FormatUtils.formatPlainAmount(Math.abs(rec.extraAmount)));
            etNote.setText(rec.extraNote);
        }

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(worker.name + " · " + DateUtils.formatShortDisplay(selectedDate))
                .setView(view)
                .setPositiveButton(R.string.save, null)
                .setNegativeButton(R.string.cancel, null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String amtStr = etAmount.getText().toString().trim();
            double absAmt = 0.0;
            if (!amtStr.isEmpty()) {
                try {
                    absAmt = Double.parseDouble(amtStr);
                    if (absAmt < 0) throw new NumberFormatException();
                } catch (NumberFormatException e) {
                    etAmount.setError(getString(R.string.err_valid_amount));
                    return;
                }
            }
            int chosenStatus = rbHalf.isChecked() ? AttendanceRecord.STATUS_HALF
                    : (rbAbsent.isChecked() ? AttendanceRecord.STATUS_ABSENT : AttendanceRecord.STATUS_FULL);
            double signedExtra = rbDeduct.isChecked() ? -absAmt : absAmt;
            String note = absAmt == 0 ? "" : etNote.getText().toString().trim();

            double wageSnap = rec != null ? rec.wageSnapshot : worker.dailyWage;
            db.setAttendance(taskId, worker.id, selectedDate, chosenStatus, wageSnap, signedExtra, note);
            dialog.dismiss();
            refreshAll();
        }));
        dialog.show();
    }

    private void updateDayStatsText(Map<Long, AttendanceRecord> attMap) {
        int full = 0, half = 0, absent = 0;
        double dayExpense = 0;
        for (AttendanceRecord r : attMap.values()) {
            if (r.status == AttendanceRecord.STATUS_FULL) full++;
            else if (r.status == AttendanceRecord.STATUS_HALF) half++;
            else absent++;
            dayExpense += r.getEarnedAmount();
        }
        tvDayStats.setText(getString(R.string.day_stats_fmt, full, half, absent, FormatUtils.formatRupees(dayExpense)));
    }

    private void handleMarkAllFull() {
        List<Worker> workers = db.getWorkersForTask(taskId);
        if (workers.isEmpty()) {
            Toast.makeText(this, R.string.add_workers_first, Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.mark_all_full_title)
                .setMessage(getString(R.string.mark_all_full_msg, workers.size(), DateUtils.formatDisplay(this, selectedDate)))
                .setPositiveButton(R.string.mark_all_full_btn, (d, w) -> {
                    db.markAllWorkersForDate(taskId, selectedDate, AttendanceRecord.STATUS_FULL);
                    refreshAll();
                })
                .setNegativeButton(R.string.clear_day_btn, (d, w) -> {
                    db.clearAllForDate(taskId, selectedDate);
                    refreshAll();
                })
                .setNeutralButton(R.string.cancel, null)
                .show();
    }

    private void renderWorkersLedger() {
        List<Worker> allWorkers = db.getWorkersForTask(taskId);
        List<WorkerSummary> summaries = getFilteredAndSortedSummaries();
        workersLedgerContainer.removeAllViews();

        if (allWorkers.isEmpty()) {
            ledgerEmptyState.setVisibility(View.VISIBLE);
            tvLedgerEmptyTitle.setText(R.string.no_workers_title);
            tvLedgerEmptyDesc.setText(R.string.no_workers_desc);
            return;
        }
        if (summaries.isEmpty()) {
            ledgerEmptyState.setVisibility(View.VISIBLE);
            tvLedgerEmptyTitle.setText(R.string.no_matching_workers);
            tvLedgerEmptyDesc.setText(getString(R.string.no_matching_workers_desc, etWorkerSearch.getText().toString().trim()));
            return;
        }
        ledgerEmptyState.setVisibility(View.GONE);

        LayoutInflater inflater = LayoutInflater.from(this);
        for (final WorkerSummary ws : summaries) {
            View card = inflater.inflate(R.layout.item_worker_ledger, workersLedgerContainer, false);
            TextView tvAvatar = card.findViewById(R.id.tvLedgerAvatar);
            TextView tvName = card.findViewById(R.id.tvLedgerWorkerName);
            TextView tvWage = card.findViewById(R.id.tvLedgerWorkerWage);
            TextView tvDays = card.findViewById(R.id.tvLedgerDaysBadge);
            TextView tvBreakdown = card.findViewById(R.id.tvLedgerBreakdown);
            TextView tvEarned = card.findViewById(R.id.tvLedgerEarned);
            TextView tvPaid = card.findViewById(R.id.tvLedgerPaid);
            TextView tvDue = card.findViewById(R.id.tvLedgerDue);

            tvAvatar.setText(UiHelper.getInitials(ws.worker.name));
            tvName.setText(ws.worker.name);
            tvWage.setText(getString(R.string.basic_wage_fmt, FormatUtils.formatRupees(ws.worker.dailyWage)));
            tvDays.setText(getString(R.string.days_badge_fmt, FormatUtils.formatDays(ws.getEffectiveDays())));
            String breakdown = getString(R.string.ledger_breakdown_fmt, ws.fullDays, ws.halfDays, ws.absentDays);
            if (Math.abs(ws.totalExtra) >= 0.005) {
                String sign = ws.totalExtra > 0 ? "+" : "";
                breakdown += getString(R.string.ledger_adj_fmt, sign + FormatUtils.formatRupees(ws.totalExtra));
            }
            tvBreakdown.setText(breakdown);
            tvEarned.setText(FormatUtils.formatRupees(ws.totalEarned));
            tvPaid.setText(FormatUtils.formatRupees(ws.totalPaid));
            double balanceDue = ws.getBalanceDue();
            if (ws.totalEarned > 0 && Math.abs(balanceDue) < 0.005) {
                tvDue.setText(R.string.settled_badge);
                tvDue.setTextColor(getColor(R.color.emerald_dark));
            } else {
                tvDue.setText(FormatUtils.formatRupees(balanceDue));
                tvDue.setTextColor(getColor(balanceDue < 0 ? R.color.emerald_dark : R.color.amber_text));
            }

            card.setOnClickListener(v -> openWorkerDetail(ws.worker.id));
            card.findViewById(R.id.btnWorkerHistory).setOnClickListener(v -> openWorkerDetail(ws.worker.id));
            card.findViewById(R.id.btnQuickPay).setOnClickListener(v -> showQuickPayDialog(ws));

            workersLedgerContainer.addView(card);
        }
    }

    // ==================== COPY WORKERS FROM ANOTHER TASK ====================

    private void showCopyWorkersDialog() {
        List<Task> allTasks = db.getAllTasks();
        final List<Task> sourceTasks = new ArrayList<>();
        final List<String> taskLabels = new ArrayList<>();
        for (Task t : allTasks) {
            if (t.id == taskId) continue;
            List<Worker> wList = db.getWorkersForTask(t.id);
            if (!wList.isEmpty()) {
                sourceTasks.add(t);
                String label = getString(R.string.task_workers_count, t.name, wList.size());
                if (!t.seasonNote.isEmpty()) label += " · " + t.seasonNote;
                taskLabels.add(label);
            }
        }

        if (sourceTasks.isEmpty()) {
            Toast.makeText(this, R.string.no_other_tasks_copy, Toast.LENGTH_SHORT).show();
            return;
        }

        new AlertDialog.Builder(this)
                .setTitle(R.string.copy_workers_title)
                .setItems(taskLabels.toArray(new String[0]), (dialog, which) ->
                        showPickWorkersToCopyDialog(sourceTasks.get(which)))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showPickWorkersToCopyDialog(Task sourceTask) {
        final List<Worker> sourceWorkers = db.getWorkersForTask(sourceTask.id);
        List<Worker> existingHere = db.getWorkersForTask(taskId);
        Set<String> existingNames = new HashSet<>();
        for (Worker w : existingHere) {
            existingNames.add(w.name.trim().toLowerCase(Locale.US));
        }

        String[] labels = new String[sourceWorkers.size()];
        final boolean[] checked = new boolean[sourceWorkers.size()];
        for (int i = 0; i < sourceWorkers.size(); i++) {
            Worker w = sourceWorkers.get(i);
            boolean dup = existingNames.contains(w.name.trim().toLowerCase(Locale.US));
            labels[i] = w.name + " · " + FormatUtils.formatRupees(w.dailyWage) + getString(R.string.per_day_suffix)
                    + (dup ? getString(R.string.already_in_task) : "");
            checked[i] = !dup;
        }

        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.select_workers_from, sourceTask.name))
                .setMultiChoiceItems(labels, checked, (dialog, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton(R.string.copy_selected, (dialog, which) -> {
                    List<Worker> toCopy = new ArrayList<>();
                    for (int i = 0; i < sourceWorkers.size(); i++) {
                        if (checked[i]) toCopy.add(sourceWorkers.get(i));
                    }
                    if (toCopy.isEmpty()) {
                        Toast.makeText(this, R.string.no_workers_selected, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    int copied = db.copyWorkersToTask(taskId, toCopy);
                    Toast.makeText(this, getString(R.string.copied_workers_toast, copied, currentTask.name), Toast.LENGTH_SHORT).show();
                    refreshAll();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    // ==================== BULK SETTLE DUE PAYOUT ====================

    private void showBulkSettleDialog() {
        List<WorkerSummary> all = db.getWorkerSummariesForTask(taskId);
        final List<WorkerSummary> dueWorkers = new ArrayList<>();
        for (WorkerSummary ws : all) {
            if (ws.getBalanceDue() > 0.005) {
                dueWorkers.add(ws);
            }
        }
        if (dueWorkers.isEmpty()) {
            Toast.makeText(this, R.string.all_workers_settled, Toast.LENGTH_SHORT).show();
            return;
        }

        View view = LayoutInflater.from(this).inflate(R.layout.dialog_bulk_settle, null);
        final TextView tvTotal = view.findViewById(R.id.tvBulkTotal);
        final TextView tvPayDate = view.findViewById(R.id.tvBulkPayDate);
        final EditText etNote = view.findViewById(R.id.etBulkPayNote);
        LinearLayout container = view.findViewById(R.id.bulkWorkersContainer);

        final String[] pickedDate = new String[]{DateUtils.todayIso()};
        tvPayDate.setText(DateUtils.formatShortDisplay(pickedDate[0]));
        tvPayDate.setOnClickListener(v -> UiHelper.showDatePicker(this, pickedDate[0], iso -> {
            pickedDate[0] = iso;
            tvPayDate.setText(DateUtils.formatShortDisplay(iso));
        }));

        final boolean[] selected = new boolean[dueWorkers.size()];
        for (int i = 0; i < dueWorkers.size(); i++) selected[i] = true;

        Runnable updateTotal = () -> {
            double total = 0;
            int cnt = 0;
            for (int i = 0; i < dueWorkers.size(); i++) {
                if (selected[i]) {
                    total += dueWorkers.get(i).getBalanceDue();
                    cnt++;
                }
            }
            tvTotal.setText(getString(R.string.bulk_total_fmt, FormatUtils.formatRupees(total), cnt));
        };

        for (int i = 0; i < dueWorkers.size(); i++) {
            final int idx = i;
            WorkerSummary ws = dueWorkers.get(i);
            CheckBox cb = new CheckBox(this);
            cb.setChecked(true);
            cb.setText(getString(R.string.bulk_worker_due_fmt, ws.worker.name, FormatUtils.formatRupees(ws.getBalanceDue())));
            cb.setTextSize(14f);
            cb.setPadding(4, 10, 4, 10);
            cb.setOnCheckedChangeListener((buttonView, isChecked) -> {
                selected[idx] = isChecked;
                updateTotal.run();
            });
            container.addView(cb);
        }
        updateTotal.run();

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.settle_due_title)
                .setView(view)
                .setPositiveButton(R.string.record_payout, null)
                .setNegativeButton(R.string.cancel, null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            List<WorkerSummary> chosen = new ArrayList<>();
            for (int i = 0; i < dueWorkers.size(); i++) {
                if (selected[i]) chosen.add(dueWorkers.get(i));
            }
            if (chosen.isEmpty()) {
                Toast.makeText(this, R.string.select_one_worker, Toast.LENGTH_SHORT).show();
                return;
            }
            String note = etNote.getText().toString().trim();
            double paidTotal = db.insertBulkPayments(taskId, pickedDate[0], chosen, note);
            dialog.dismiss();
            refreshAll();
            Toast.makeText(this, getString(R.string.settled_toast, FormatUtils.formatRupees(paidTotal), chosen.size()), Toast.LENGTH_LONG).show();
        }));
        dialog.show();
    }

    private void openWorkerDetail(long workerId) {
        Intent i = new Intent(this, WorkerDetailActivity.class);
        i.putExtra(WorkerDetailActivity.EXTRA_WORKER_ID, workerId);
        startActivity(i);
    }

    private void showAddWorkerDialog() {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_worker, null);
        EditText etName = view.findViewById(R.id.etWorkerName);
        EditText etWage = view.findViewById(R.id.etWorkerWage);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(getString(R.string.add_worker_to, currentTask.name))
                .setView(view)
                .setPositiveButton(R.string.add_worker, null)
                .setNegativeButton(R.string.cancel, null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = etName.getText().toString().trim();
            String wageStr = etWage.getText().toString().trim();
            if (name.isEmpty()) {
                etName.setError(getString(R.string.err_enter_worker_name));
                return;
            }
            double wage;
            try {
                wage = Double.parseDouble(wageStr);
                if (wage < 0) throw new NumberFormatException();
            } catch (NumberFormatException e) {
                etWage.setError(getString(R.string.err_enter_valid_wage));
                return;
            }
            db.insertWorker(taskId, name, wage);
            dialog.dismiss();
            refreshAll();
        }));
        dialog.show();
    }

    private void showQuickPayDialog(final WorkerSummary ws) {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_payment, null);
        EditText etAmount = view.findViewById(R.id.etPayAmount);
        final TextView tvDate = view.findViewById(R.id.tvPayDatePicker);
        EditText etNote = view.findViewById(R.id.etPayNote);

        if (ws.getBalanceDue() > 0) {
            etAmount.setText(FormatUtils.formatPlainAmount(ws.getBalanceDue()));
        }

        final String[] pickedDate = new String[]{DateUtils.todayIso()};
        tvDate.setText(DateUtils.formatDisplay(this, pickedDate[0]));
        tvDate.setOnClickListener(v -> UiHelper.showDatePicker(this, pickedDate[0], iso -> {
            pickedDate[0] = iso;
            tvDate.setText(DateUtils.formatDisplay(this, iso));
        }));

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(getString(R.string.pay_advance_title, ws.worker.name))
                .setView(view)
                .setPositiveButton(R.string.save_payment, null)
                .setNegativeButton(R.string.cancel, null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String amtStr = etAmount.getText().toString().trim();
            double amount;
            try {
                amount = Double.parseDouble(amtStr);
                if (amount <= 0) throw new NumberFormatException();
            } catch (NumberFormatException e) {
                etAmount.setError(getString(R.string.err_amount_gt_zero));
                return;
            }
            String note = etNote.getText().toString().trim();
            db.insertPayment(taskId, ws.worker.id, pickedDate[0], amount, note);
            dialog.dismiss();
            refreshAll();
            Toast.makeText(this, R.string.payment_recorded, Toast.LENGTH_SHORT).show();
        }));
        dialog.show();
    }

    private void showEditTaskDialog() {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_task, null);
        EditText etName = view.findViewById(R.id.etTaskName);
        EditText etSeason = view.findViewById(R.id.etTaskSeason);
        etName.setText(currentTask.name);
        etSeason.setText(currentTask.seasonNote);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.edit_task)
                .setView(view)
                .setPositiveButton(R.string.save, null)
                .setNegativeButton(R.string.cancel, null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = etName.getText().toString().trim();
            String season = etSeason.getText().toString().trim();
            if (name.isEmpty()) {
                etName.setError(getString(R.string.err_enter_task_name));
                return;
            }
            db.updateTask(taskId, name, season);
            currentTask = db.getTaskById(taskId);
            dialog.dismiss();
            refreshHeaderAndTotals();
        }));
        dialog.show();
    }

    private void showExportChooser() {
        String[] options = new String[]{
                getString(R.string.export_task_pdf),
                getString(R.string.export_task_csv)
        };
        new AlertDialog.Builder(this)
                .setTitle(R.string.export_chooser_title)
                .setItems(options, (d, which) -> {
                    if (which == 0) {
                        openTaskStatementDialog();
                    } else {
                        startExportTaskCsv();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void openTaskStatementDialog() {
        StatementHelper.showStatementDialog(this, db, taskId, null, null,
                (data, suggestedName) -> {
                    pendingStatementData = data;
                    Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("application/pdf");
                    intent.putExtra(Intent.EXTRA_TITLE, suggestedName);
                    startActivityForResult(intent, REQ_SAVE_TASK_STATEMENT_PDF);
                });
    }

    private void startExportTaskCsv() {
        String safeName = currentTask.name.toLowerCase(Locale.US).replaceAll("[^a-z0-9]+", "_");
        if (safeName.isEmpty()) safeName = "task";
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("text/csv");
        intent.putExtra(Intent.EXTRA_TITLE, "khetledger_" + safeName + "_" + DateUtils.todayIso() + ".csv");
        startActivityForResult(intent, REQ_EXPORT_TASK_CSV);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (requestCode == REQ_EXPORT_TASK_CSV) {
            try {
                String csv = ExportImportUtils.buildTaskDetailCsv(db, taskId);
                ExportImportUtils.writeTextToUri(getContentResolver(), uri, csv);
                Toast.makeText(this, R.string.task_csv_exported, Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(this, getString(R.string.export_failed, e.getMessage()), Toast.LENGTH_LONG).show();
            }
        } else if (requestCode == REQ_SAVE_TASK_STATEMENT_PDF && pendingStatementData != null) {
            StatementHelper.writeStatementToUri(this, uri, pendingStatementData);
            pendingStatementData = null;
        }
    }
}
