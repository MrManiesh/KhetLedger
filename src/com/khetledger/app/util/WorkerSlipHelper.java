package com.khetledger.app.util;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.print.PageRange;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintDocumentInfo;
import android.print.PrintManager;
import android.print.pdf.PrintedPdfDocument;

import com.khetledger.app.R;
import com.khetledger.app.model.AttendanceRecord;
import com.khetledger.app.model.PaymentRecord;
import com.khetledger.app.model.Task;
import com.khetledger.app.model.WorkerSummary;

import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Generates localized shareable plain-text worker wage slips and offline printable/savable PDF slips.
 */
public final class WorkerSlipHelper {

    private WorkerSlipHelper() {}

    public static String buildShareTextSlip(Context ctx, Task task, WorkerSummary ws, List<PaymentRecord> payments) {
        StringBuilder sb = new StringBuilder();
        sb.append('*').append(ctx.getString(R.string.slip_title)).append("*\n");
        if (task != null) {
            String taskName = task.name + (task.seasonNote.isEmpty() ? "" : " (" + task.seasonNote + ")");
            sb.append(ctx.getString(R.string.slip_task, taskName)).append('\n');
        }
        sb.append(ctx.getString(R.string.slip_worker, ws.worker.name, FormatUtils.formatRupees(ws.worker.dailyWage))).append('\n');
        sb.append("----------------------------\n");
        sb.append(ctx.getString(R.string.slip_attendance,
                FormatUtils.formatDays(ws.getEffectiveDays()),
                ws.fullDays, ws.halfDays, ws.absentDays)).append('\n');

        if (Math.abs(ws.totalExtra) >= 0.005) {
            String sign = ws.totalExtra > 0 ? "+" : "";
            sb.append(ctx.getString(R.string.slip_adj, sign + FormatUtils.formatRupees(ws.totalExtra))).append('\n');
        }

        sb.append(ctx.getString(R.string.slip_earned, FormatUtils.formatRupees(ws.totalEarned))).append('\n');
        sb.append(ctx.getString(R.string.slip_paid, FormatUtils.formatRupees(ws.totalPaid))).append('\n');
        sb.append('*').append(ctx.getString(R.string.slip_due, FormatUtils.formatRupees(ws.getBalanceDue()))).append("*\n");

        if (payments != null && !payments.isEmpty()) {
            sb.append("----------------------------\n");
            sb.append(ctx.getString(R.string.slip_payments)).append('\n');
            int limit = Math.min(payments.size(), 10);
            for (int i = 0; i < limit; i++) {
                PaymentRecord p = payments.get(i);
                sb.append("• ").append(DateUtils.formatShortDisplay(p.payDate))
                  .append(": ").append(FormatUtils.formatRupees(p.amount));
                if (!p.note.isEmpty()) {
                    sb.append(" (").append(p.note).append(")");
                }
                sb.append('\n');
            }
            if (payments.size() > limit) {
                sb.append(ctx.getString(R.string.slip_more_payments, payments.size() - limit)).append('\n');
            }
        }
        sb.append("----------------------------\n");
        sb.append(ctx.getString(R.string.slip_date, DateUtils.formatShortDisplay(DateUtils.todayIso())));
        return sb.toString();
    }

    public static void printOrSavePdfSlip(Activity activity,
                                          final Task task,
                                          final WorkerSummary ws,
                                          final List<AttendanceRecord> logs,
                                          final List<PaymentRecord> payments) {
        PrintManager printManager = (PrintManager) activity.getSystemService(Context.PRINT_SERVICE);
        if (printManager == null) return;

        String jobName = "KhetLedger_" + ws.worker.name.replaceAll("[^a-zA-Z0-9]+", "_") + "_Slip";
        PrintAttributes attrs = new PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                .build();

        printManager.print(jobName, new SlipPrintAdapter(activity, task, ws, logs, payments), attrs);
    }

    private static final class SlipPrintAdapter extends PrintDocumentAdapter {
        private final Context context;
        private final Task task;
        private final WorkerSummary ws;
        private final List<AttendanceRecord> logs;
        private final List<PaymentRecord> payments;
        private PrintedPdfDocument pdfDoc;
        private final List<String> detailLines = new ArrayList<>();

        SlipPrintAdapter(Context context, Task task, WorkerSummary ws,
                         List<AttendanceRecord> logs, List<PaymentRecord> payments) {
            this.context = context;
            this.task = task;
            this.ws = ws;
            this.logs = logs == null ? new ArrayList<>() : logs;
            this.payments = payments == null ? new ArrayList<>() : payments;
            prepareDetailLines();
        }

        private void prepareDetailLines() {
            detailLines.add("SECTION:" + context.getString(R.string.pdf_sec_payments));
            if (payments.isEmpty()) {
                detailLines.add(context.getString(R.string.no_payments_recorded));
            } else {
                for (PaymentRecord p : payments) {
                    String line = DateUtils.formatShortDisplay(p.payDate) + "   |   "
                            + FormatUtils.formatRupees(p.amount);
                    if (!p.note.isEmpty()) line += "   (" + p.note + ")";
                    detailLines.add(line);
                }
            }
            detailLines.add("SPACER");
            detailLines.add("SECTION:" + context.getString(R.string.pdf_sec_attendance));
            if (logs.isEmpty()) {
                detailLines.add(context.getString(R.string.no_attendance_worker));
            } else {
                for (AttendanceRecord r : logs) {
                    String st = r.status == AttendanceRecord.STATUS_FULL ? context.getString(R.string.full_day)
                            : (r.status == AttendanceRecord.STATUS_HALF ? context.getString(R.string.half_day)
                            : context.getString(R.string.absent));
                    String line = DateUtils.formatShortDisplay(r.workDate) + "   |   " + st
                            + "   |   " + FormatUtils.formatRupees(r.getEarnedAmount());
                    if (Math.abs(r.extraAmount) >= 0.005) {
                        String sign = r.extraAmount > 0 ? "+" : "";
                        line += "  [" + sign + FormatUtils.formatRupees(r.extraAmount);
                        if (!r.extraNote.isEmpty()) line += " " + r.extraNote;
                        line += "]";
                    }
                    detailLines.add(line);
                }
            }
        }

        @Override
        public void onLayout(PrintAttributes oldAttributes, PrintAttributes newAttributes,
                             CancellationSignal cancellationSignal, LayoutResultCallback callback, Bundle extras) {
            pdfDoc = new PrintedPdfDocument(context, newAttributes);
            if (cancellationSignal.isCanceled()) {
                callback.onLayoutCancelled();
                return;
            }
            int firstPageCap = 26;
            int nextPageCap = 42;
            int totalPages = 1;
            if (detailLines.size() > firstPageCap) {
                int remaining = detailLines.size() - firstPageCap;
                totalPages += (remaining + nextPageCap - 1) / nextPageCap;
            }
            PrintDocumentInfo info = new PrintDocumentInfo.Builder("KhetLedger_Wage_Slip.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(totalPages)
                    .build();
            callback.onLayoutFinished(info, true);
        }

        @Override
        public void onWrite(PageRange[] pages, ParcelFileDescriptor destination,
                            CancellationSignal cancellationSignal, WriteResultCallback callback) {
            try {
                int firstPageCap = 26;
                int nextPageCap = 42;
                int lineIdx = 0;
                int pageNum = 0;

                while (pageNum == 0 || lineIdx < detailLines.size()) {
                    if (cancellationSignal.isCanceled()) {
                        callback.onWriteCancelled();
                        return;
                    }
                    PdfDocument.Page page = pdfDoc.startPage(pageNum);
                    Canvas c = page.getCanvas();
                    int w = page.getInfo().getPageWidth();
                    float margin = 36f;
                    float y = 44f;

                    if (pageNum == 0) {
                        y = drawPageHeaderAndSummary(c, w, margin, y);
                        int end = Math.min(detailLines.size(), lineIdx + firstPageCap);
                        drawLines(c, margin, y, lineIdx, end);
                        lineIdx = end;
                    } else {
                        int end = Math.min(detailLines.size(), lineIdx + nextPageCap);
                        drawLines(c, margin, y, lineIdx, end);
                        lineIdx = end;
                    }
                    pdfDoc.finishPage(page);
                    pageNum++;
                }

                try (FileOutputStream out = new FileOutputStream(destination.getFileDescriptor())) {
                    pdfDoc.writeTo(out);
                }
                callback.onWriteFinished(new PageRange[]{PageRange.ALL_PAGES});
            } catch (IOException e) {
                callback.onWriteFailed(e.getMessage());
            } finally {
                if (pdfDoc != null) {
                    pdfDoc.close();
                    pdfDoc = null;
                }
            }
        }

        private float drawPageHeaderAndSummary(Canvas c, int w, float margin, float y) {
            Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            titlePaint.setColor(Color.parseColor("#153B27"));
            titlePaint.setTextSize(20f);
            titlePaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

            Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            subPaint.setColor(Color.parseColor("#3D5245"));
            subPaint.setTextSize(11f);

            Paint accentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            accentPaint.setColor(Color.parseColor("#276342"));
            accentPaint.setStrokeWidth(2f);

            c.drawText(context.getString(R.string.slip_title), margin, y, titlePaint);
            y += 18f;
            String taskName = (task != null ? task.name : "-")
                    + (task != null && !task.seasonNote.isEmpty() ? " (" + task.seasonNote + ")" : "");
            c.drawText(context.getString(R.string.slip_task, taskName), margin, y, subPaint);
            c.drawText(context.getString(R.string.pdf_generated, DateUtils.formatShortDisplay(DateUtils.todayIso())),
                    w - margin - 140f, y, subPaint);
            y += 12f;
            c.drawLine(margin, y, w - margin, y, accentPaint);
            y += 20f;

            Paint boxBg = new Paint(Paint.ANTI_ALIAS_FLAG);
            boxBg.setColor(Color.parseColor("#EDF4F0"));
            c.drawRoundRect(margin, y, w - margin, y + 92f, 8f, 8f, boxBg);

            Paint boldPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            boldPaint.setColor(Color.parseColor("#153B27"));
            boldPaint.setTextSize(14f);
            boldPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

            c.drawText(context.getString(R.string.slip_worker, ws.worker.name, FormatUtils.formatRupees(ws.worker.dailyWage)),
                    margin + 14f, y + 22f, boldPaint);

            String attText = context.getString(R.string.slip_attendance,
                    FormatUtils.formatDays(ws.getEffectiveDays()),
                    ws.fullDays, ws.halfDays, ws.absentDays);
            c.drawText(attText, margin + 14f, y + 42f, subPaint);

            if (Math.abs(ws.totalExtra) >= 0.005) {
                String sign = ws.totalExtra > 0 ? "+" : "";
                c.drawText(context.getString(R.string.slip_adj, sign + FormatUtils.formatRupees(ws.totalExtra)),
                        margin + 14f, y + 58f, subPaint);
            }

            Paint duePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            duePaint.setColor(Color.parseColor("#9E6B19"));
            duePaint.setTextSize(13f);
            duePaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

            float col2 = margin + 175f;
            float col3 = margin + 345f;
            c.drawText(context.getString(R.string.earned_label) + ": " + FormatUtils.formatRupees(ws.totalEarned), margin + 14f, y + 78f, boldPaint);
            c.drawText(context.getString(R.string.paid_label) + ": " + FormatUtils.formatRupees(ws.totalPaid), col2, y + 78f, boldPaint);
            c.drawText(context.getString(R.string.balance_due) + ": " + FormatUtils.formatRupees(ws.getBalanceDue()), col3, y + 78f, duePaint);

            return y + 114f;
        }

        private void drawLines(Canvas c, float margin, float y, int start, int end) {
            Paint secPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            secPaint.setColor(Color.parseColor("#276342"));
            secPaint.setTextSize(12f);
            secPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

            Paint rowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            rowPaint.setColor(Color.parseColor("#153B27"));
            rowPaint.setTextSize(10.5f);

            for (int i = start; i < end; i++) {
                String line = detailLines.get(i);
                if ("SPACER".equals(line)) {
                    y += 10f;
                } else if (line.startsWith("SECTION:")) {
                    c.drawText(line.substring(8), margin, y, secPaint);
                    y += 16f;
                } else {
                    c.drawText(line, margin + 6f, y, rowPaint);
                    y += 15f;
                }
            }
        }
    }
}
