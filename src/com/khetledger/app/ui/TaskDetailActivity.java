package com.khetledger.app.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.khetledger.app.R;
import com.khetledger.app.db.DatabaseHelper;
import com.khetledger.app.model.AttendanceRecord;
import com.khetledger.app.model.Task;
import com.khetledger.app.model.TaskSummary;
import com.khetledger.app.model.Worker;
import com.khetledger.app.model.WorkerSummary;
import com.khetledger.app.util.DateUtils;
import com.khetledger.app.util.ExportImportUtils;
import com.khetledger.app.util.FormatUtils;

import java.util.List;
import java.util.Map;

/**
 * Displays a single isolated field task with Daily Attendance and Workers & Wages tabs.
 */
public class TaskDetailActivity extends Activity {

    public static final String EXTRA_TASK_ID = "extra_task_id";
    private static final int REQ_EXPORT_TASK_CSV = 2001;

    private static final int SUBTAB_ATTENDANCE = 0;
    private static final int SUBTAB_LEDGER = 1;

    private DatabaseHelper db;
    private long taskId;
    private Task currentTask;

    private int currentSubTab = SUBTAB_ATTENDANCE;
    private String selectedDate = DateUtils.todayIso();

    // Header & summary
    private TextView tvTaskName, tvTaskSeason;
    private TextView tvExpense, tvPaid, tvDue, tvWorkersDays;

    // Tabs & panels
    private TextView tabAttendance, tabWorkersLedger;
    private View panelAttendance, panelWorkersLedger;

    // Attendance views
    private TextView tvSelectedDate, tvDayStats;
    private LinearLayout attEmptyState, attendanceListContainer;

    // Workers ledger views
    private LinearLayout ledgerEmptyState, workersLedgerContainer;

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

        tvSelectedDate = findViewById(R.id.tvSelectedDate);
        tvDayStats = findViewById(R.id.tvDayStats);
        attEmptyState = findViewById(R.id.attEmptyState);
        attendanceListContainer = findViewById(R.id.attendanceListContainer);

        ledgerEmptyState = findViewById(R.id.ledgerEmptyState);
        workersLedgerContainer = findViewById(R.id.workersLedgerContainer);
    }

    private void setupListeners() {
        findViewById(R.id.btnBackTask).setOnClickListener(v -> finish());
        findViewById(R.id.btnEditTaskDetail).setOnClickListener(v -> showEditTaskDialog());
        findViewById(R.id.btnExportTaskCsv).setOnClickListener(v -> startExportTaskCsv());

        tabAttendance.setOnClickListener(v -> switchSubTab(SUBTAB_ATTENDANCE));
        tabWorkersLedger.setOnClickListener(v -> switchSubTab(SUBTAB_LEDGER));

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
    }

    private void switchSubTab(int subTab) {
        currentSubTab = subTab;
        panelAttendance.setVisibility(subTab == SUBTAB_ATTENDANCE ? View.VISIBLE : View.GONE);
        panelWorkersLedger.setVisibility(subTab == SUBTAB_LEDGER ? View.VISIBLE : View.GONE);

        int emPrimary = getColor(R.color.emerald_primary);
        int emSoft = getColor(R.color.emerald_soft);
        int emDark = getColor(R.color.emerald_dark);
        int emLight = getColor(R.color.emerald_light);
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
        if (currentSubTab == SUBTAB_ATTENDANCE) {
            renderAttendanceList();
        } else {
            renderWorkersLedger();
        }
    }

    private void refreshHeaderAndTotals() {
        tvTaskName.setText(currentTask.name);
        if (currentTask.seasonNote.isEmpty()) {
            tvTaskSeason.setVisibility(View.GONE);
        } else {
            tvTaskSeason.setVisibility(View.VISIBLE);
            tvTaskSeason.setText(currentTask.seasonNote);
        }

        TaskSummary ts = db.getTaskSummary(currentTask, null, null);
        tvExpense.setText(FormatUtils.formatRupees(ts.totalExpense));
        tvPaid.setText(FormatUtils.formatRupees(ts.totalPaid));
        tvDue.setText(FormatUtils.formatRupees(ts.getBalanceDue()));
        tvWorkersDays.setText(ts.totalWorkers + " · " + FormatUtils.formatDays(ts.totalEffectiveDays) + "d");
    }

    private void renderAttendanceList() {
        tvSelectedDate.setText(DateUtils.formatDisplay(selectedDate));

        List<Worker> workers = db.getWorkersForTask(taskId);
        Map<Long, AttendanceRecord> attMap = db.getAttendanceMapForTaskAndDate(taskId, selectedDate);

        attendanceListContainer.removeAllViews();
        if (workers.isEmpty()) {
            attEmptyState.setVisibility(View.VISIBLE);
            tvDayStats.setText("Full: 0 · Half: 0 · Day: ₹0");
            return;
        }
        attEmptyState.setVisibility(View.GONE);

        LayoutInflater inflater = LayoutInflater.from(this);
        for (final Worker w : workers) {
            final View row = inflater.inflate(R.layout.item_attendance_row, attendanceListContainer, false);
            TextView tvName = row.findViewById(R.id.tvAttWorkerName);
            TextView tvWage = row.findViewById(R.id.tvAttWorkerWage);
            final TextView tvEarned = row.findViewById(R.id.tvAttDayEarned);
            final TextView btnFull = row.findViewById(R.id.btnAttFull);
            final TextView btnHalf = row.findViewById(R.id.btnAttHalf);
            final TextView btnAbsent = row.findViewById(R.id.btnAttAbsent);

            tvName.setText(w.name);
            tvWage.setText(FormatUtils.formatRupees(w.dailyWage) + "/day");

            AttendanceRecord currentRec = attMap.get(w.id);
            applyAttendanceRowStyle(currentRec, tvEarned, btnFull, btnHalf, btnAbsent);

            btnFull.setOnClickListener(v -> toggleWorkerStatus(w, AttendanceRecord.STATUS_FULL, tvEarned, btnFull, btnHalf, btnAbsent));
            btnHalf.setOnClickListener(v -> toggleWorkerStatus(w, AttendanceRecord.STATUS_HALF, tvEarned, btnFull, btnHalf, btnAbsent));
            btnAbsent.setOnClickListener(v -> toggleWorkerStatus(w, AttendanceRecord.STATUS_ABSENT, tvEarned, btnFull, btnHalf, btnAbsent));

            attendanceListContainer.addView(row);
        }

        updateDayStatsText(attMap);
    }

    private void toggleWorkerStatus(Worker worker, int targetStatus,
                                    TextView tvEarned, TextView btnFull, TextView btnHalf, TextView btnAbsent) {
        Map<Long, AttendanceRecord> attMap = db.getAttendanceMapForTaskAndDate(taskId, selectedDate);
        AttendanceRecord existing = attMap.get(worker.id);

        if (existing != null && existing.status == targetStatus) {
            db.clearAttendance(worker.id, selectedDate);
            applyAttendanceRowStyle(null, tvEarned, btnFull, btnHalf, btnAbsent);
        } else {
            db.setAttendance(taskId, worker.id, selectedDate, targetStatus, worker.dailyWage);
            AttendanceRecord updated = new AttendanceRecord(0, taskId, worker.id, selectedDate, targetStatus, worker.dailyWage);
            applyAttendanceRowStyle(updated, tvEarned, btnFull, btnHalf, btnAbsent);
        }

        updateDayStatsText(db.getAttendanceMapForTaskAndDate(taskId, selectedDate));
        refreshHeaderAndTotals();
    }

    private void applyAttendanceRowStyle(AttendanceRecord rec, TextView tvEarned,
                                         TextView btnFull, TextView btnHalf, TextView btnAbsent) {
        Integer status = rec == null ? null : rec.status;
        if (rec == null) {
            tvEarned.setText("Not marked");
            tvEarned.setTextColor(getColor(R.color.text_muted));
        } else if (rec.status == AttendanceRecord.STATUS_FULL) {
            tvEarned.setText(FormatUtils.formatRupees(rec.getEarnedAmount()));
            tvEarned.setTextColor(getColor(R.color.emerald_dark));
        } else if (rec.status == AttendanceRecord.STATUS_HALF) {
            tvEarned.setText(FormatUtils.formatRupees(rec.getEarnedAmount()));
            tvEarned.setTextColor(getColor(R.color.amber_text));
        } else {
            tvEarned.setText("₹0 (Absent)");
            tvEarned.setTextColor(getColor(R.color.red_text));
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

    private void updateDayStatsText(Map<Long, AttendanceRecord> attMap) {
        int full = 0, half = 0, absent = 0;
        double dayExpense = 0;
        for (AttendanceRecord r : attMap.values()) {
            if (r.status == AttendanceRecord.STATUS_FULL) full++;
            else if (r.status == AttendanceRecord.STATUS_HALF) half++;
            else absent++;
            dayExpense += r.getEarnedAmount();
        }
        tvDayStats.setText("Full: " + full + " · Half: " + half + " · Absent: " + absent
                + " · Day: " + FormatUtils.formatRupees(dayExpense));
    }

    private void handleMarkAllFull() {
        List<Worker> workers = db.getWorkersForTask(taskId);
        if (workers.isEmpty()) {
            Toast.makeText(this, "Add workers first.", Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Mark All Full Day?")
                .setMessage("Mark all " + workers.size() + " workers as Full Day for " + DateUtils.formatDisplay(selectedDate) + "?")
                .setPositiveButton("Mark All Full", (d, w) -> {
                    db.markAllWorkersForDate(taskId, selectedDate, AttendanceRecord.STATUS_FULL);
                    refreshAll();
                })
                .setNegativeButton("Clear Day", (d, w) -> {
                    db.clearAllForDate(taskId, selectedDate);
                    refreshAll();
                })
                .setNeutralButton("Cancel", null)
                .show();
    }

    private void renderWorkersLedger() {
        List<WorkerSummary> summaries = db.getWorkerSummariesForTask(taskId);
        workersLedgerContainer.removeAllViews();

        if (summaries.isEmpty()) {
            ledgerEmptyState.setVisibility(View.VISIBLE);
            return;
        }
        ledgerEmptyState.setVisibility(View.GONE);

        LayoutInflater inflater = LayoutInflater.from(this);
        for (final WorkerSummary ws : summaries) {
            View card = inflater.inflate(R.layout.item_worker_ledger, workersLedgerContainer, false);
            TextView tvName = card.findViewById(R.id.tvLedgerWorkerName);
            TextView tvWage = card.findViewById(R.id.tvLedgerWorkerWage);
            TextView tvDays = card.findViewById(R.id.tvLedgerDaysBadge);
            TextView tvBreakdown = card.findViewById(R.id.tvLedgerBreakdown);
            TextView tvEarned = card.findViewById(R.id.tvLedgerEarned);
            TextView tvPaid = card.findViewById(R.id.tvLedgerPaid);
            TextView tvDue = card.findViewById(R.id.tvLedgerDue);

            tvName.setText(ws.worker.name);
            tvWage.setText("Basic Wage: " + FormatUtils.formatRupees(ws.worker.dailyWage) + "/day");
            tvDays.setText(FormatUtils.formatDays(ws.getEffectiveDays()) + " days");
            tvBreakdown.setText("Full: " + ws.fullDays + " · Half: " + ws.halfDays + " · Absent: " + ws.absentDays);
            tvEarned.setText(FormatUtils.formatRupees(ws.totalEarned));
            tvPaid.setText(FormatUtils.formatRupees(ws.totalPaid));
            tvDue.setText(FormatUtils.formatRupees(ws.getBalanceDue()));

            card.setOnClickListener(v -> openWorkerDetail(ws.worker.id));
            card.findViewById(R.id.btnWorkerHistory).setOnClickListener(v -> openWorkerDetail(ws.worker.id));
            card.findViewById(R.id.btnQuickPay).setOnClickListener(v -> showQuickPayDialog(ws));

            workersLedgerContainer.addView(card);
        }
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
                .setTitle("Add Worker to " + currentTask.name)
                .setView(view)
                .setPositiveButton("Add Worker", null)
                .setNegativeButton("Cancel", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = etName.getText().toString().trim();
            String wageStr = etWage.getText().toString().trim();
            if (name.isEmpty()) {
                etName.setError("Enter worker name");
                return;
            }
            double wage;
            try {
                wage = Double.parseDouble(wageStr);
                if (wage < 0) throw new NumberFormatException();
            } catch (NumberFormatException e) {
                etWage.setError("Enter valid daily wage");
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
        tvDate.setText(DateUtils.formatDisplay(pickedDate[0]));
        tvDate.setOnClickListener(v -> UiHelper.showDatePicker(this, pickedDate[0], iso -> {
            pickedDate[0] = iso;
            tvDate.setText(DateUtils.formatDisplay(iso));
        }));

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Pay / Advance: " + ws.worker.name)
                .setView(view)
                .setPositiveButton("Save Payment", null)
                .setNegativeButton("Cancel", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String amtStr = etAmount.getText().toString().trim();
            double amount;
            try {
                amount = Double.parseDouble(amtStr);
                if (amount <= 0) throw new NumberFormatException();
            } catch (NumberFormatException e) {
                etAmount.setError("Enter amount > 0");
                return;
            }
            String note = etNote.getText().toString().trim();
            db.insertPayment(taskId, ws.worker.id, pickedDate[0], amount, note);
            dialog.dismiss();
            refreshAll();
            Toast.makeText(this, "Payment recorded.", Toast.LENGTH_SHORT).show();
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
                .setTitle("Edit Task")
                .setView(view)
                .setPositiveButton("Save", null)
                .setNegativeButton("Cancel", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = etName.getText().toString().trim();
            String season = etSeason.getText().toString().trim();
            if (name.isEmpty()) {
                etName.setError("Enter a task name");
                return;
            }
            db.updateTask(taskId, name, season);
            currentTask = db.getTaskById(taskId);
            dialog.dismiss();
            refreshHeaderAndTotals();
        }));
        dialog.show();
    }

    private void startExportTaskCsv() {
        String safeName = currentTask.name.toLowerCase().replaceAll("[^a-z0-9]+", "_");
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
        if (requestCode == REQ_EXPORT_TASK_CSV && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            try {
                String csv = ExportImportUtils.buildTaskDetailCsv(db, taskId);
                ExportImportUtils.writeTextToUri(getContentResolver(), uri, csv);
                Toast.makeText(this, "Task CSV exported.", Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(this, "Export failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        }
    }
}
