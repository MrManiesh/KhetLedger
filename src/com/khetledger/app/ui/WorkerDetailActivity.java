package com.khetledger.app.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.khetledger.app.R;
import com.khetledger.app.db.DatabaseHelper;
import com.khetledger.app.model.AttendanceRecord;
import com.khetledger.app.model.PaymentRecord;
import com.khetledger.app.model.Task;
import com.khetledger.app.model.Worker;
import com.khetledger.app.model.WorkerSummary;
import com.khetledger.app.util.DateUtils;
import com.khetledger.app.util.FormatUtils;

import java.util.List;

/**
 * Displays a worker's full attendance log, payment/advance history, and edit/delete actions.
 */
public class WorkerDetailActivity extends Activity {

    public static final String EXTRA_WORKER_ID = "extra_worker_id";

    private DatabaseHelper db;
    private long workerId;
    private WorkerSummary summary;
    private Task parentTask;

    private TextView tvHeaderName, tvHeaderSub;
    private TextView tvSummaryDays, tvTotalEarned, tvTotalPaid, tvBalanceDue;
    private TextView tvNoPayments, tvNoAttLog;
    private LinearLayout paymentsContainer, attendanceLogContainer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_worker_detail);

        db = DatabaseHelper.getInstance(this);
        workerId = getIntent().getLongExtra(EXTRA_WORKER_ID, -1L);

        bindViews();
        setupListeners();
        refreshAll();
    }

    private void bindViews() {
        tvHeaderName = findViewById(R.id.tvWorkerHeaderName);
        tvHeaderSub = findViewById(R.id.tvWorkerHeaderSub);
        tvSummaryDays = findViewById(R.id.tvWorkerSummaryDays);
        tvTotalEarned = findViewById(R.id.tvWorkerTotalEarned);
        tvTotalPaid = findViewById(R.id.tvWorkerTotalPaid);
        tvBalanceDue = findViewById(R.id.tvWorkerBalanceDue);
        tvNoPayments = findViewById(R.id.tvNoPayments);
        tvNoAttLog = findViewById(R.id.tvNoAttendanceLog);
        paymentsContainer = findViewById(R.id.paymentsContainer);
        attendanceLogContainer = findViewById(R.id.attendanceLogContainer);
    }

    private void setupListeners() {
        findViewById(R.id.btnBackWorker).setOnClickListener(v -> finish());
        findViewById(R.id.btnEditWorker).setOnClickListener(v -> showEditWorkerDialog());
        findViewById(R.id.btnDeleteWorker).setOnClickListener(v -> confirmDeleteWorker());
        findViewById(R.id.btnRecordPayment).setOnClickListener(v -> showPaymentDialog());
    }

    private void refreshAll() {
        summary = db.getWorkerSummary(workerId);
        if (summary == null) {
            finish();
            return;
        }
        parentTask = db.getTaskById(summary.worker.taskId);

        Worker w = summary.worker;
        tvHeaderName.setText(w.name);
        String sub = FormatUtils.formatRupees(w.dailyWage) + "/day";
        if (parentTask != null) {
            sub = parentTask.name + " · " + sub;
        }
        tvHeaderSub.setText(sub);

        tvSummaryDays.setText(FormatUtils.formatDays(summary.getEffectiveDays())
                + " effective days (" + summary.fullDays + " Full · "
                + summary.halfDays + " Half · " + summary.absentDays + " Absent)");
        tvTotalEarned.setText(FormatUtils.formatRupees(summary.totalEarned));
        tvTotalPaid.setText(FormatUtils.formatRupees(summary.totalPaid));
        tvBalanceDue.setText(FormatUtils.formatRupees(summary.getBalanceDue()));

        renderPayments();
        renderAttendanceLogs();
    }

    private void renderPayments() {
        List<PaymentRecord> payments = db.getPaymentsForWorker(workerId);
        paymentsContainer.removeAllViews();

        if (payments.isEmpty()) {
            tvNoPayments.setVisibility(View.VISIBLE);
            return;
        }
        tvNoPayments.setVisibility(View.GONE);

        LayoutInflater inflater = LayoutInflater.from(this);
        for (final PaymentRecord p : payments) {
            View row = inflater.inflate(R.layout.item_payment_row, paymentsContainer, false);
            TextView tvDate = row.findViewById(R.id.tvPayDate);
            TextView tvNote = row.findViewById(R.id.tvPayNote);
            TextView tvAmt = row.findViewById(R.id.tvPayAmount);

            tvDate.setText(DateUtils.formatShortDisplay(p.payDate));
            if (p.note.isEmpty()) {
                tvNote.setVisibility(View.GONE);
            } else {
                tvNote.setVisibility(View.VISIBLE);
                tvNote.setText(p.note);
            }
            tvAmt.setText(FormatUtils.formatRupees(p.amount));

            row.findViewById(R.id.btnDeletePayment).setOnClickListener(v ->
                    new AlertDialog.Builder(this)
                            .setTitle("Delete Payment?")
                            .setMessage("Remove payment of " + FormatUtils.formatRupees(p.amount) + " on " + DateUtils.formatShortDisplay(p.payDate) + "?")
                            .setPositiveButton("Delete", (d, which) -> {
                                db.deletePayment(p.id);
                                refreshAll();
                            })
                            .setNegativeButton("Cancel", null)
                            .show());

            paymentsContainer.addView(row);
        }
    }

    private void renderAttendanceLogs() {
        List<AttendanceRecord> logs = db.getAttendanceForWorker(workerId);
        attendanceLogContainer.removeAllViews();

        if (logs.isEmpty()) {
            tvNoAttLog.setVisibility(View.VISIBLE);
            return;
        }
        tvNoAttLog.setVisibility(View.GONE);

        LayoutInflater inflater = LayoutInflater.from(this);
        for (final AttendanceRecord rec : logs) {
            View row = inflater.inflate(R.layout.item_attendance_log, attendanceLogContainer, false);
            TextView tvDate = row.findViewById(R.id.tvLogDate);
            TextView tvWage = row.findViewById(R.id.tvLogWage);
            TextView tvStatus = row.findViewById(R.id.tvLogStatus);

            tvDate.setText(DateUtils.formatShortDisplay(rec.workDate));
            tvWage.setText("Earned: " + FormatUtils.formatRupees(rec.getEarnedAmount())
                    + " (Rate: " + FormatUtils.formatRupees(rec.wageSnapshot) + ")");

            if (rec.status == AttendanceRecord.STATUS_FULL) {
                tvStatus.setText("Full Day");
                tvStatus.setBackground(UiHelper.makeRoundedRect(this, getColor(R.color.emerald_soft), getColor(R.color.emerald_light), 8));
                tvStatus.setTextColor(getColor(R.color.emerald_dark));
            } else if (rec.status == AttendanceRecord.STATUS_HALF) {
                tvStatus.setText("Half Day");
                tvStatus.setBackground(UiHelper.makeRoundedRect(this, getColor(R.color.amber_bg), getColor(R.color.amber_border), 8));
                tvStatus.setTextColor(getColor(R.color.amber_text));
            } else {
                tvStatus.setText("Absent");
                tvStatus.setBackground(UiHelper.makeRoundedRect(this, getColor(R.color.red_bg), getColor(R.color.red_border), 8));
                tvStatus.setTextColor(getColor(R.color.red_text));
            }

            row.setOnClickListener(v -> showEditLogStatusDialog(rec));
            row.findViewById(R.id.btnDeleteAttLog).setOnClickListener(v ->
                    new AlertDialog.Builder(this)
                            .setTitle("Remove Attendance Entry?")
                            .setMessage("Remove attendance on " + DateUtils.formatShortDisplay(rec.workDate) + "?")
                            .setPositiveButton("Remove", (d, which) -> {
                                db.deleteAttendanceById(rec.id);
                                refreshAll();
                            })
                            .setNegativeButton("Cancel", null)
                            .show());

            attendanceLogContainer.addView(row);
        }
    }

    private void showEditLogStatusDialog(final AttendanceRecord rec) {
        final String[] options = new String[]{"Full Day (1x)", "Half Day (0.5x)", "Absent (0x)"};
        final int[] statuses = new int[]{AttendanceRecord.STATUS_FULL, AttendanceRecord.STATUS_HALF, AttendanceRecord.STATUS_ABSENT};
        int checked = rec.status == AttendanceRecord.STATUS_FULL ? 0 : (rec.status == AttendanceRecord.STATUS_HALF ? 1 : 2);

        new AlertDialog.Builder(this)
                .setTitle(DateUtils.formatShortDisplay(rec.workDate))
                .setSingleChoiceItems(options, checked, (dialog, which) -> {
                    db.setAttendance(rec.taskId, rec.workerId, rec.workDate, statuses[which], rec.wageSnapshot);
                    dialog.dismiss();
                    refreshAll();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showPaymentDialog() {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_payment, null);
        EditText etAmount = view.findViewById(R.id.etPayAmount);
        final TextView tvDate = view.findViewById(R.id.tvPayDatePicker);
        EditText etNote = view.findViewById(R.id.etPayNote);

        if (summary.getBalanceDue() > 0) {
            etAmount.setText(FormatUtils.formatPlainAmount(summary.getBalanceDue()));
        }

        final String[] pickedDate = new String[]{DateUtils.todayIso()};
        tvDate.setText(DateUtils.formatDisplay(pickedDate[0]));
        tvDate.setOnClickListener(v -> UiHelper.showDatePicker(this, pickedDate[0], iso -> {
            pickedDate[0] = iso;
            tvDate.setText(DateUtils.formatDisplay(iso));
        }));

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Record Payment / Advance")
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
            db.insertPayment(summary.worker.taskId, workerId, pickedDate[0], amount, note);
            dialog.dismiss();
            refreshAll();
            Toast.makeText(this, "Payment recorded.", Toast.LENGTH_SHORT).show();
        }));
        dialog.show();
    }

    private void showEditWorkerDialog() {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_worker, null);
        EditText etName = view.findViewById(R.id.etWorkerName);
        EditText etWage = view.findViewById(R.id.etWorkerWage);
        CheckBox cbPast = view.findViewById(R.id.cbUpdatePastWages);

        etName.setText(summary.worker.name);
        etWage.setText(FormatUtils.formatPlainAmount(summary.worker.dailyWage));
        cbPast.setVisibility(View.VISIBLE);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Edit Worker")
                .setView(view)
                .setPositiveButton("Save", null)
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
            db.updateWorker(workerId, name, wage, cbPast.isChecked());
            dialog.dismiss();
            refreshAll();
        }));
        dialog.show();
    }

    private void confirmDeleteWorker() {
        new AlertDialog.Builder(this)
                .setTitle("Delete \"" + summary.worker.name + "\"?")
                .setMessage("This removes this worker and all their attendance and payment records in this task.")
                .setPositiveButton("Delete", (d, which) -> {
                    db.deleteWorker(workerId);
                    finish();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
