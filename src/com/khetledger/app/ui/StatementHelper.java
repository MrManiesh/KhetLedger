package com.khetledger.app.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import com.khetledger.app.R;
import com.khetledger.app.db.DatabaseHelper;
import com.khetledger.app.model.StatementData;
import com.khetledger.app.model.Task;
import com.khetledger.app.util.DateUtils;
import com.khetledger.app.util.WorkerSlipHelper;

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Shared UI helper for generating, viewing, sharing, and saving PDF Statements and Receipts.
 */
public final class StatementHelper {

    public interface OnSaveStatementRequestedListener {
        void onSaveStatementRequested(StatementData data, String suggestedFileName);
    }

    private StatementHelper() {}

    public static void openPdfUri(Activity activity, Uri pdfUri) {
        try {
            Intent viewIntent = new Intent(Intent.ACTION_VIEW);
            viewIntent.setDataAndType(pdfUri, "application/pdf");
            viewIntent.setClipData(ClipData.newRawUri("", pdfUri));
            viewIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Intent chooser = Intent.createChooser(viewIntent, activity.getString(R.string.view_pdf_file));
            chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            activity.startActivity(chooser);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(activity, R.string.no_pdf_app, Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(activity, activity.getString(R.string.op_failed, e.getMessage()), Toast.LENGTH_LONG).show();
        }
    }

    public static void sharePdfUri(Activity activity, Uri pdfUri, String subject) {
        try {
            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType("application/pdf");
            shareIntent.putExtra(Intent.EXTRA_STREAM, pdfUri);
            shareIntent.putExtra(Intent.EXTRA_SUBJECT, subject);
            shareIntent.setClipData(ClipData.newRawUri("", pdfUri));
            shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Intent chooser = Intent.createChooser(shareIntent, activity.getString(R.string.share_slip_title));
            chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            activity.startActivity(chooser);
        } catch (Exception e) {
            Toast.makeText(activity, activity.getString(R.string.op_failed, e.getMessage()), Toast.LENGTH_LONG).show();
        }
    }

    public static void writeStatementToUri(Activity activity, Uri uri, StatementData data) {
        try (OutputStream out = activity.getContentResolver().openOutputStream(uri)) {
            if (out == null) throw new IOException("Could not open output file.");
            WorkerSlipHelper.writeStatementPdf(activity, data, out);
            Toast.makeText(activity, R.string.statement_pdf_saved, Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(activity, activity.getString(R.string.op_failed, e.getMessage()), Toast.LENGTH_LONG).show();
        }
    }

    public static void showStatementDialog(final Activity activity,
                                           final DatabaseHelper db,
                                           Long initialTaskId,
                                           String initialStartDate,
                                           String initialEndDate,
                                           final OnSaveStatementRequestedListener saveListener) {
        final List<Task> tasks = db.getAllTasks();
        View view = LayoutInflater.from(activity).inflate(R.layout.dialog_statement, null);

        Spinner spTask = view.findViewById(R.id.spStmtTask);
        RadioGroup rgPeriod = view.findViewById(R.id.rgStmtPeriod);
        RadioButton rbAllDates = view.findViewById(R.id.rbStmtAllDates);
        final RadioButton rbDateRange = view.findViewById(R.id.rbStmtDateRange);
        final View dateRow = view.findViewById(R.id.stmtDateRow);
        final TextView tvFrom = view.findViewById(R.id.tvStmtFromDate);
        final TextView tvTo = view.findViewById(R.id.tvStmtToDate);
        final CheckBox cbDaily = view.findViewById(R.id.cbStmtIncludeDaily);

        List<String> taskLabels = new ArrayList<>();
        taskLabels.add(activity.getString(R.string.all_tasks));
        int initialIdx = 0;
        String completedSuffix = " (" + activity.getString(R.string.completed_label) + ")";
        for (int i = 0; i < tasks.size(); i++) {
            Task t = tasks.get(i);
            taskLabels.add(t.isArchived ? t.name + completedSuffix : t.name);
            if (initialTaskId != null && t.id == initialTaskId) {
                initialIdx = i + 1;
            }
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(activity, android.R.layout.simple_spinner_item, taskLabels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spTask.setAdapter(adapter);
        spTask.setSelection(initialIdx);

        boolean hasInitRange = initialStartDate != null && !initialStartDate.isEmpty()
                && initialEndDate != null && !initialEndDate.isEmpty();
        final String[] fromIso = new String[]{hasInitRange ? initialStartDate : DateUtils.startOfMonthIso()};
        final String[] toIso = new String[]{hasInitRange ? initialEndDate : DateUtils.todayIso()};

        if (hasInitRange) {
            rbDateRange.setChecked(true);
            dateRow.setVisibility(View.VISIBLE);
        } else {
            rbAllDates.setChecked(true);
            dateRow.setVisibility(View.GONE);
        }

        tvFrom.setText(activity.getString(R.string.from_date, DateUtils.formatShortDisplay(fromIso[0])));
        tvTo.setText(activity.getString(R.string.to_date, DateUtils.formatShortDisplay(toIso[0])));

        rgPeriod.setOnCheckedChangeListener((group, checkedId) ->
                dateRow.setVisibility(checkedId == R.id.rbStmtDateRange ? View.VISIBLE : View.GONE));

        tvFrom.setOnClickListener(v -> UiHelper.showDatePicker(activity, fromIso[0], picked -> {
            fromIso[0] = picked;
            if (fromIso[0].compareTo(toIso[0]) > 0) toIso[0] = fromIso[0];
            tvFrom.setText(activity.getString(R.string.from_date, DateUtils.formatShortDisplay(fromIso[0])));
            tvTo.setText(activity.getString(R.string.to_date, DateUtils.formatShortDisplay(toIso[0])));
        }));

        tvTo.setOnClickListener(v -> UiHelper.showDatePicker(activity, toIso[0], picked -> {
            toIso[0] = picked;
            if (toIso[0].compareTo(fromIso[0]) < 0) fromIso[0] = toIso[0];
            tvFrom.setText(activity.getString(R.string.from_date, DateUtils.formatShortDisplay(fromIso[0])));
            tvTo.setText(activity.getString(R.string.to_date, DateUtils.formatShortDisplay(toIso[0])));
        }));

        final AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(R.string.statement_dialog_title)
                .setView(view)
                .setNegativeButton(R.string.cancel, null)
                .create();

        Runnable buildDataAndRun = null; // built per button below
        view.findViewById(R.id.btnStmtViewPdf).setOnClickListener(v -> {
            StatementData data = buildFromUi(db, tasks, spTask, rbDateRange, fromIso[0], toIso[0], cbDaily.isChecked());
            try {
                Uri uri = WorkerSlipHelper.generateCachedStatementPdfUri(activity, data);
                dialog.dismiss();
                openPdfUri(activity, uri);
            } catch (Exception e) {
                Toast.makeText(activity, activity.getString(R.string.op_failed, e.getMessage()), Toast.LENGTH_LONG).show();
            }
        });

        view.findViewById(R.id.btnStmtSharePdf).setOnClickListener(v -> {
            StatementData data = buildFromUi(db, tasks, spTask, rbDateRange, fromIso[0], toIso[0], cbDaily.isChecked());
            try {
                Uri uri = WorkerSlipHelper.generateCachedStatementPdfUri(activity, data);
                dialog.dismiss();
                sharePdfUri(activity, uri, activity.getString(R.string.statement_subject));
            } catch (Exception e) {
                Toast.makeText(activity, activity.getString(R.string.op_failed, e.getMessage()), Toast.LENGTH_LONG).show();
            }
        });

        view.findViewById(R.id.btnStmtSavePdf).setOnClickListener(v -> {
            StatementData data = buildFromUi(db, tasks, spTask, rbDateRange, fromIso[0], toIso[0], cbDaily.isChecked());
            dialog.dismiss();
            saveListener.onSaveStatementRequested(data, WorkerSlipHelper.buildStatementFileName(data));
        });

        dialog.show();
    }

    private static StatementData buildFromUi(DatabaseHelper db,
                                             List<Task> tasks,
                                             Spinner spTask,
                                             RadioButton rbDateRange,
                                             String fromIso,
                                             String toIso,
                                             boolean includeDaily) {
        int pos = spTask.getSelectedItemPosition();
        Long filterTaskId = (pos > 0 && pos - 1 < tasks.size()) ? tasks.get(pos - 1).id : null;
        String start = rbDateRange.isChecked() ? fromIso : null;
        String end = rbDateRange.isChecked() ? toIso : null;
        return db.getStatementData(filterTaskId, start, end, includeDaily);
    }
}
