package com.khetledger.app.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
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
import com.khetledger.app.util.LocaleHelper;
import com.khetledger.app.util.WorkerSlipHelper;

import java.io.OutputStream;
import java.util.List;

/**
 * Displays a worker's full attendance log, payment/advance history, shareable slip, and edit/delete actions.
 */
public class WorkerDetailActivity extends Activity {

    public static final String EXTRA_WORKER_ID = "extra_worker_id";
    private static final int REQ_SAVE_PDF_SLIP = 3001;

    private DatabaseHelper db;
    private long workerId;
    private WorkerSummary summary;
    private Task parentTask;

    private TextView tvHeaderName, tvHeaderSub;
    private TextView tvSummaryDays, tvWorkerExtraLine, tvTotalEarned, tvTotalPaid, tvBalanceDue;
    private TextView tvNoPayments, tvNoAttLog;
    private LinearLayout paymentsContainer, attendanceLogContainer;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(LocaleHelper.wrapContext(newBase));
    }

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
        tvWorkerExtraLine = findViewById(R.id.tvWorkerExtraLine);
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
        findViewById(R.id.btnShareSlip).setOnClickListener(v -> showShareSlipChooser());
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
        String sub = FormatUtils.formatRupees(w.dailyWage) + getString(R.string.per_day_suffix);
        if (parentTask != null) {
            sub = parentTask.name + " · " + sub;
        }
        tvHeaderSub.setText(sub);

        tvSummaryDays.setText(getString(R.string.worker_days_summary_fmt,
                FormatUtils.formatDays(summary.getEffectiveDays()),
                summary.fullDays, summary.halfDays, summary.absentDays));

        if (Math.abs(summary.totalExtra) >= 0.005) {
            tvWorkerExtraLine.setVisibility(View.VISIBLE);
            String sign = summary.totalExtra > 0 ? "+" : "";
            tvWorkerExtraLine.setText(getString(R.string.includes_adj_fmt, sign + FormatUtils.formatRupees(summary.totalExtra)));
        } else {
            tvWorkerExtraLine.setVisibility(View.GONE);
        }

        tvTotalEarned.setText(FormatUtils.formatRupees(summary.totalEarned));
        tvTotalPaid.setText(FormatUtils.formatRupees(summary.totalPaid));
        tvBalanceDue.setText(FormatUtils.formatRupees(summary.getBalanceDue()));

        renderPayments();
        renderAttendanceLogs();
    }

    private void showShareSlipChooser() {
        final List<PaymentRecord> payments = db.getPaymentsForWorker(workerId);
        final List<AttendanceRecord> logs = db.getAttendanceForWorker(workerId);
        String[] choices = new String[]{
                getString(R.string.share_as_text),
                getString(R.string.view_pdf_file),
                getString(R.string.share_pdf_file),
                getString(R.string.save_pdf_file)
        };
        new AlertDialog.Builder(this)
                .setTitle(R.string.share_slip_title)
                .setItems(choices, (dialog, which) -> {
                    if (which == 0) {
                        String text = WorkerSlipHelper.buildShareTextSlip(this, parentTask, summary, payments);
                        Intent sendIntent = new Intent(Intent.ACTION_SEND);
                        sendIntent.setType("text/plain");
                        sendIntent.putExtra(Intent.EXTRA_SUBJECT, getString(R.string.wage_slip_subject, summary.worker.name));
                        sendIntent.putExtra(Intent.EXTRA_TEXT, text);
                        startActivity(Intent.createChooser(sendIntent, getString(R.string.share_slip_title)));
                    } else if (which == 1) {
                        try {
                            Uri pdfUri = WorkerSlipHelper.generateCachedPdfUri(this, parentTask, summary, logs, payments);
                            Intent viewIntent = new Intent(Intent.ACTION_VIEW);
                            viewIntent.setDataAndType(pdfUri, "application/pdf");
                            viewIntent.setClipData(android.content.ClipData.newRawUri("", pdfUri));
                            viewIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            Intent chooser = Intent.createChooser(viewIntent, getString(R.string.view_pdf_file));
                            chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            startActivity(chooser);
                        } catch (ActivityNotFoundException e) {
                            Toast.makeText(this, R.string.no_pdf_app, Toast.LENGTH_LONG).show();
                        } catch (Exception e) {
                            Toast.makeText(this, getString(R.string.op_failed, e.getMessage()), Toast.LENGTH_LONG).show();
                        }
                    } else if (which == 2) {
                        try {
                            Uri pdfUri = WorkerSlipHelper.generateCachedPdfUri(this, parentTask, summary, logs, payments);
                            Intent shareIntent = new Intent(Intent.ACTION_SEND);
                            shareIntent.setType("application/pdf");
                            shareIntent.putExtra(Intent.EXTRA_STREAM, pdfUri);
                            shareIntent.putExtra(Intent.EXTRA_SUBJECT, getString(R.string.wage_slip_subject, summary.worker.name));
                            shareIntent.setClipData(android.content.ClipData.newRawUri("", pdfUri));
                            shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            Intent chooser = Intent.createChooser(shareIntent, getString(R.string.share_slip_title));
                            chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            startActivity(chooser);
                        } catch (Exception e) {
                            Toast.makeText(this, getString(R.string.op_failed, e.getMessage()), Toast.LENGTH_LONG).show();
                        }
                    } else if (which == 3) {
                        Intent createIntent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                        createIntent.addCategory(Intent.CATEGORY_OPENABLE);
                        createIntent.setType("application/pdf");
                        createIntent.putExtra(Intent.EXTRA_TITLE, WorkerSlipHelper.buildPdfFileName(summary));
                        startActivityForResult(createIntent, REQ_SAVE_PDF_SLIP);
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_SAVE_PDF_SLIP && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out == null) throw new java.io.IOException("Could not open file");
                List<PaymentRecord> payments = db.getPaymentsForWorker(workerId);
                List<AttendanceRecord> logs = db.getAttendanceForWorker(workerId);
                WorkerSlipHelper.writeReceiptPdf(this, parentTask, summary, logs, payments, out);
                Toast.makeText(this, R.string.pdf_saved, Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(this, getString(R.string.op_failed, e.getMessage()), Toast.LENGTH_LONG).show();
            }
        }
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
                            .setTitle(R.string.delete_payment_title)
                            .setMessage(getString(R.string.delete_payment_msg,
                                    FormatUtils.formatRupees(p.amount), DateUtils.formatShortDisplay(p.payDate)))
                            .setPositiveButton(R.string.delete, (d, which) -> {
                                db.deletePayment(p.id);
                                refreshAll();
                            })
                            .setNegativeButton(R.string.cancel, null)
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
            if (Math.abs(rec.extraAmount) >= 0.005) {
                String sign = rec.extraAmount > 0 ? "+" : "";
                String adjPart = sign + FormatUtils.formatRupees(rec.extraAmount)
                        + (rec.extraNote.isEmpty() ? "" : " · " + rec.extraNote);
                tvWage.setText(getString(R.string.earned_base_fmt,
                        FormatUtils.formatRupees(rec.getEarnedAmount()),
                        FormatUtils.formatRupees(rec.getBaseAmount()),
                        adjPart));
            } else {
                tvWage.setText(getString(R.string.earned_rate_fmt,
                        FormatUtils.formatRupees(rec.getEarnedAmount()),
                        FormatUtils.formatRupees(rec.wageSnapshot)));
            }

            if (rec.status == AttendanceRecord.STATUS_FULL) {
                tvStatus.setText(R.string.full_day);
                tvStatus.setBackground(UiHelper.makeRoundedRect(this, getColor(R.color.emerald_soft), getColor(R.color.emerald_light), 8));
                tvStatus.setTextColor(getColor(R.color.emerald_dark));
            } else if (rec.status == AttendanceRecord.STATUS_HALF) {
                tvStatus.setText(R.string.half_day);
                tvStatus.setBackground(UiHelper.makeRoundedRect(this, getColor(R.color.amber_bg), getColor(R.color.amber_border), 8));
                tvStatus.setTextColor(getColor(R.color.amber_text));
            } else {
                tvStatus.setText(R.string.absent);
                tvStatus.setBackground(UiHelper.makeRoundedRect(this, getColor(R.color.red_bg), getColor(R.color.red_border), 8));
                tvStatus.setTextColor(getColor(R.color.red_text));
            }

            row.setOnClickListener(v -> showEditLogWithAdjustmentDialog(rec));
            row.findViewById(R.id.btnDeleteAttLog).setOnClickListener(v ->
                    new AlertDialog.Builder(this)
                            .setTitle(R.string.remove_att_title)
                            .setMessage(getString(R.string.remove_att_msg, DateUtils.formatShortDisplay(rec.workDate)))
                            .setPositiveButton(R.string.remove, (d, which) -> {
                                db.deleteAttendanceById(rec.id);
                                refreshAll();
                            })
                            .setNegativeButton(R.string.cancel, null)
                            .show());

            attendanceLogContainer.addView(row);
        }
    }

    private void showEditLogWithAdjustmentDialog(final AttendanceRecord rec) {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_day_adjustment, null);

        RadioButton rbFull = view.findViewById(R.id.rbAdjFull);
        RadioButton rbHalf = view.findViewById(R.id.rbAdjHalf);
        RadioButton rbAbsent = view.findViewById(R.id.rbAdjAbsent);
        RadioButton rbBonus = view.findViewById(R.id.rbAdjBonus);
        RadioButton rbDeduct = view.findViewById(R.id.rbAdjDeduct);
        EditText etAmount = view.findViewById(R.id.etAdjAmount);
        EditText etNote = view.findViewById(R.id.etAdjNote);

        if (rec.status == AttendanceRecord.STATUS_HALF) rbHalf.setChecked(true);
        else if (rec.status == AttendanceRecord.STATUS_ABSENT) rbAbsent.setChecked(true);
        else rbFull.setChecked(true);

        if (Math.abs(rec.extraAmount) >= 0.005) {
            if (rec.extraAmount < 0) rbDeduct.setChecked(true);
            else rbBonus.setChecked(true);
            etAmount.setText(FormatUtils.formatPlainAmount(Math.abs(rec.extraAmount)));
            etNote.setText(rec.extraNote);
        }

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(getString(R.string.edit_date_title, DateUtils.formatShortDisplay(rec.workDate)))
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

            db.setAttendance(rec.taskId, rec.workerId, rec.workDate, chosenStatus, rec.wageSnapshot, signedExtra, note);
            dialog.dismiss();
            refreshAll();
        }));
        dialog.show();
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
        tvDate.setText(DateUtils.formatDisplay(this, pickedDate[0]));
        tvDate.setOnClickListener(v -> UiHelper.showDatePicker(this, pickedDate[0], iso -> {
            pickedDate[0] = iso;
            tvDate.setText(DateUtils.formatDisplay(this, iso));
        }));

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.record_payment_title)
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
            db.insertPayment(summary.worker.taskId, workerId, pickedDate[0], amount, note);
            dialog.dismiss();
            refreshAll();
            Toast.makeText(this, R.string.payment_recorded, Toast.LENGTH_SHORT).show();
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
                .setTitle(R.string.edit_worker_title)
                .setView(view)
                .setPositiveButton(R.string.save, null)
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
            db.updateWorker(workerId, name, wage, cbPast.isChecked());
            dialog.dismiss();
            refreshAll();
        }));
        dialog.show();
    }

    private void confirmDeleteWorker() {
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.delete_worker_title, summary.worker.name))
                .setMessage(R.string.delete_worker_msg)
                .setPositiveButton(R.string.delete, (d, which) -> {
                    db.deleteWorker(workerId);
                    finish();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }
}
