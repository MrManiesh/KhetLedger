package com.khetledger.app.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;

import com.khetledger.app.R;
import com.khetledger.app.model.AttendanceRecord;
import com.khetledger.app.model.PaymentRecord;
import com.khetledger.app.model.Task;
import com.khetledger.app.model.WorkerSummary;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Generates localized shareable plain-text worker wage slips and multi-colour receipt-style PDF slips
 * directly via Android PdfDocument (no PrintSpooler dependency).
 */
public final class WorkerSlipHelper {

    private static final int PAGE_WIDTH = 595;   // A4 width in 72-dpi points
    private static final int PAGE_HEIGHT = 842;  // A4 height in 72-dpi points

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

    public static String buildPdfFileName(WorkerSummary ws) {
        String safe = ws.worker.name.replaceAll("[^a-zA-Z0-9]+", "_").replaceAll("^_+|_+$", "");
        if (safe.isEmpty()) {
            safe = "Worker_" + ws.worker.id;
        }
        return "KhetLedger_" + safe + "_Receipt_" + DateUtils.todayIso() + ".pdf";
    }

    public static Uri generateCachedPdfUri(Context ctx,
                                           Task task,
                                           WorkerSummary ws,
                                           List<AttendanceRecord> logs,
                                           List<PaymentRecord> payments) throws IOException {
        File dir = new File(ctx.getCacheDir(), "slips");
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("Could not create cache directory.");
        }
        String fileName = buildPdfFileName(ws);
        File outFile = new File(dir, fileName);
        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            writeReceiptPdf(ctx, task, ws, logs, payments, fos);
        }
        return SlipContentProvider.getUriForFileName(fileName);
    }

    public static void writeReceiptPdf(Context ctx,
                                       Task task,
                                       WorkerSummary ws,
                                       List<AttendanceRecord> logs,
                                       List<PaymentRecord> payments,
                                       OutputStream out) throws IOException {
        ReceiptRenderer renderer = new ReceiptRenderer(ctx, task, ws, logs, payments);
        PdfDocument doc = new PdfDocument();
        try {
            int totalPages = renderer.getPageCount();
            for (int pageIdx = 0; pageIdx < totalPages; pageIdx++) {
                PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(
                        PAGE_WIDTH, PAGE_HEIGHT, pageIdx + 1).create();
                PdfDocument.Page page = doc.startPage(pageInfo);
                renderer.drawPage(page.getCanvas(), pageIdx, totalPages);
                doc.finishPage(page);
            }
            doc.writeTo(out);
            out.flush();
        } finally {
            doc.close();
            renderer.recycle();
        }
    }

    private enum RowType {
        SECTION_HEADER,
        PAY_TABLE_HEADER,
        PAY_ROW,
        ATT_TABLE_HEADER,
        ATT_ROW,
        EMPTY_ROW,
        SPACER
    }

    private static final class ReceiptRow {
        final RowType type;
        final float height;
        final String title;
        final PaymentRecord payment;
        final AttendanceRecord attendance;
        final int stripeIndex;

        ReceiptRow(RowType type, float height, String title, PaymentRecord payment, AttendanceRecord attendance, int stripeIndex) {
            this.type = type;
            this.height = height;
            this.title = title;
            this.payment = payment;
            this.attendance = attendance;
            this.stripeIndex = stripeIndex;
        }
    }

    private static final class ReceiptRenderer {
        private static final int COLOR_FOREST = Color.parseColor("#153B27");
        private static final int COLOR_GREEN = Color.parseColor("#276342");
        private static final int COLOR_GOLD = Color.parseColor("#D99B38");
        private static final int COLOR_GOLD_TEXT = Color.parseColor("#9E6B19");
        private static final int COLOR_GOLD_BG = Color.parseColor("#FDF3E1");
        private static final int COLOR_CREAM = Color.parseColor("#F7F6F1");
        private static final int COLOR_SAGE_BG = Color.parseColor("#EDF4F0");
        private static final int COLOR_SAGE_PAID = Color.parseColor("#E4F2EA");
        private static final int COLOR_SAGE_BORDER = Color.parseColor("#C8DDD0");
        private static final int COLOR_BORDER = Color.parseColor("#DDE3DC");
        private static final int COLOR_TEXT_SEC = Color.parseColor("#3D5245");
        private static final int COLOR_TEXT_MUTED = Color.parseColor("#64746A");
        private static final int COLOR_RED_BG = Color.parseColor("#FEE2E2");
        private static final int COLOR_RED_TEXT = Color.parseColor("#B91C1C");

        private final Context context;
        private final Task task;
        private final WorkerSummary ws;
        private final List<AttendanceRecord> logs;
        private final List<PaymentRecord> payments;
        private final List<ReceiptRow> rows = new ArrayList<>();
        private final List<List<ReceiptRow>> pagesPlan = new ArrayList<>();
        private Bitmap logoBitmap;

        ReceiptRenderer(Context context, Task task, WorkerSummary ws,
                        List<AttendanceRecord> logs, List<PaymentRecord> payments) {
            this.context = context;
            this.task = task;
            this.ws = ws;
            this.logs = logs == null ? new ArrayList<>() : logs;
            this.payments = payments == null ? new ArrayList<>() : payments;
            this.logoBitmap = renderLogoBitmap(context);
            buildRows();
            paginate();
        }

        int getPageCount() {
            return pagesPlan.size();
        }

        void recycle() {
            if (logoBitmap != null && !logoBitmap.isRecycled()) {
                logoBitmap.recycle();
                logoBitmap = null;
            }
        }

        private static Bitmap renderLogoBitmap(Context ctx) {
            Drawable d = ctx.getDrawable(R.drawable.ic_logo_mark);
            if (d == null) return null;
            int sz = 192;
            Bitmap bmp = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            d.setBounds(0, 0, sz, sz);
            d.draw(c);
            return bmp;
        }

        private void buildRows() {
            rows.add(new ReceiptRow(RowType.SECTION_HEADER, 24f, context.getString(R.string.pdf_sec_payments), null, null, 0));
            if (payments.isEmpty()) {
                rows.add(new ReceiptRow(RowType.EMPTY_ROW, 28f, context.getString(R.string.no_payments_recorded), null, null, 0));
            } else {
                rows.add(new ReceiptRow(RowType.PAY_TABLE_HEADER, 24f, null, null, null, 0));
                for (int i = 0; i < payments.size(); i++) {
                    rows.add(new ReceiptRow(RowType.PAY_ROW, 24f, null, payments.get(i), null, i));
                }
            }

            rows.add(new ReceiptRow(RowType.SPACER, 14f, null, null, null, 0));
            rows.add(new ReceiptRow(RowType.SECTION_HEADER, 24f, context.getString(R.string.pdf_sec_attendance), null, null, 0));
            if (logs.isEmpty()) {
                rows.add(new ReceiptRow(RowType.EMPTY_ROW, 28f, context.getString(R.string.no_attendance_worker), null, null, 0));
            } else {
                rows.add(new ReceiptRow(RowType.ATT_TABLE_HEADER, 24f, null, null, null, 0));
                for (int i = 0; i < logs.size(); i++) {
                    rows.add(new ReceiptRow(RowType.ATT_ROW, 25f, null, null, logs.get(i), i));
                }
            }
        }

        private void paginate() {
            pagesPlan.clear();
            float firstPageStartY = 274f;
            float nextPageStartY = 78f;
            float maxContentY = PAGE_HEIGHT - 58f;

            List<ReceiptRow> current = new ArrayList<>();
            float y = firstPageStartY;
            for (ReceiptRow r : rows) {
                if (y + r.height > maxContentY && !current.isEmpty()) {
                    pagesPlan.add(current);
                    current = new ArrayList<>();
                    y = nextPageStartY;
                }
                current.add(r);
                y += r.height;
            }
            if (!current.isEmpty() || pagesPlan.isEmpty()) {
                pagesPlan.add(current);
            }
        }

        void drawPage(Canvas c, int pageIdx, int totalPages) {
            float margin = 32f;
            // Clean white page background
            c.drawColor(Color.WHITE);

            float y = (pageIdx == 0)
                    ? drawFirstPageHeader(c, PAGE_WIDTH, margin)
                    : drawContinuationHeader(c, PAGE_WIDTH, margin);

            for (ReceiptRow r : pagesPlan.get(pageIdx)) {
                y = drawRow(c, PAGE_WIDTH, margin, y, r);
            }

            drawFooter(c, PAGE_WIDTH, PAGE_HEIGHT, margin, pageIdx + 1, totalPages);
        }

        private float drawFirstPageHeader(Canvas c, int w, float margin) {
            float contentW = w - 2 * margin;
            float bannerTop = 24f;
            float bannerH = 78f;

            Paint bannerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            bannerPaint.setShader(new LinearGradient(
                    margin, bannerTop, w - margin, bannerTop + bannerH,
                    COLOR_FOREST, COLOR_GREEN, Shader.TileMode.CLAMP));
            RectF bannerRect = new RectF(margin, bannerTop, w - margin, bannerTop + bannerH);
            c.drawRoundRect(bannerRect, 10f, 10f, bannerPaint);

            Paint goldPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            goldPaint.setColor(COLOR_GOLD);
            c.drawRect(margin, bannerTop + bannerH - 5f, w - margin, bannerTop + bannerH, goldPaint);

            float textStartX = margin + 16f;
            if (logoBitmap != null) {
                RectF logoBox = new RectF(margin + 14f, bannerTop + 14f, margin + 60f, bannerTop + 60f);
                Paint logoBg = new Paint(Paint.ANTI_ALIAS_FLAG);
                logoBg.setColor(COLOR_CREAM);
                c.drawRoundRect(logoBox, 10f, 10f, logoBg);
                Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                c.drawBitmap(logoBitmap, null, logoBox, bmpPaint);
                textStartX = margin + 72f;
            }

            Paint brandPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            brandPaint.setColor(Color.WHITE);
            brandPaint.setTextSize(20f);
            brandPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            c.drawText(context.getString(R.string.app_name), textStartX, bannerTop + 34f, brandPaint);

            Paint subBrandPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            subBrandPaint.setColor(Color.parseColor("#DCECE2"));
            subBrandPaint.setTextSize(9.5f);
            c.drawText(context.getString(R.string.app_subtitle), textStartX, bannerTop + 51f, subBrandPaint);

            Paint badgeTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            badgeTextPaint.setColor(COLOR_FOREST);
            badgeTextPaint.setTextSize(9.5f);
            badgeTextPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            String badgeText = context.getString(R.string.pdf_receipt_badge);
            float badgeW = badgeTextPaint.measureText(badgeText) + 20f;
            RectF badgeRect = new RectF(w - margin - 14f - badgeW, bannerTop + 15f, w - margin - 14f, bannerTop + 35f);
            c.drawRoundRect(badgeRect, 10f, 10f, goldPaint);
            c.drawText(badgeText, badgeRect.left + 10f, badgeRect.top + 13.5f, badgeTextPaint);

            Paint dateRightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            dateRightPaint.setColor(Color.parseColor("#DCECE2"));
            dateRightPaint.setTextSize(9.5f);
            dateRightPaint.setTextAlign(Paint.Align.RIGHT);
            c.drawText(context.getString(R.string.pdf_generated, DateUtils.formatShortDisplay(DateUtils.todayIso())),
                    w - margin - 14f, bannerTop + 54f, dateRightPaint);

            float infoTop = bannerTop + bannerH + 12f;
            float infoH = 62f;
            RectF infoRect = new RectF(margin, infoTop, w - margin, infoTop + infoH);
            Paint creamPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            creamPaint.setColor(COLOR_CREAM);
            c.drawRoundRect(infoRect, 8f, 8f, creamPaint);

            Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(1f);
            borderPaint.setColor(COLOR_BORDER);
            c.drawRoundRect(infoRect, 8f, 8f, borderPaint);

            Paint stripePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            stripePaint.setColor(COLOR_GREEN);
            c.drawRoundRect(new RectF(margin, infoTop, margin + 5f, infoTop + infoH), 3f, 3f, stripePaint);

            Paint workerNamePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            workerNamePaint.setColor(COLOR_FOREST);
            workerNamePaint.setTextSize(15f);
            workerNamePaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            c.drawText(truncateText(ws.worker.name, workerNamePaint, contentW * 0.52f),
                    margin + 16f, infoTop + 26f, workerNamePaint);

            Paint detailMutedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            detailMutedPaint.setColor(COLOR_TEXT_SEC);
            detailMutedPaint.setTextSize(10.5f);
            c.drawText(context.getString(R.string.basic_wage_fmt, FormatUtils.formatRupees(ws.worker.dailyWage)),
                    margin + 16f, infoTop + 45f, detailMutedPaint);

            Paint taskRightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            taskRightPaint.setColor(COLOR_GREEN);
            taskRightPaint.setTextSize(12f);
            taskRightPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            taskRightPaint.setTextAlign(Paint.Align.RIGHT);
            String taskTitle = task != null ? task.name : "-";
            c.drawText(truncateText(taskTitle, taskRightPaint, contentW * 0.42f),
                    w - margin - 14f, infoTop + 26f, taskRightPaint);

            Paint seasonRightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            seasonRightPaint.setColor(COLOR_TEXT_MUTED);
            seasonRightPaint.setTextSize(10f);
            seasonRightPaint.setTextAlign(Paint.Align.RIGHT);
            String taskMeta = "";
            if (task != null) {
                taskMeta = task.seasonNote;
                if (task.isArchived) {
                    taskMeta = taskMeta.isEmpty()
                            ? context.getString(R.string.completed_label)
                            : taskMeta + " · " + context.getString(R.string.completed_label);
                }
            }
            if (!taskMeta.isEmpty()) {
                c.drawText(truncateText(taskMeta, seasonRightPaint, contentW * 0.42f),
                        w - margin - 14f, infoTop + 45f, seasonRightPaint);
            }

            float kpiTop = infoTop + infoH + 12f;
            float kpiH = 68f;
            float gap = 8f;
            float cardW = (contentW - 3 * gap) / 4f;

            String daysVal = FormatUtils.formatDays(ws.getEffectiveDays()) + " " + context.getString(R.string.days_unit);
            String daysSub = context.getString(R.string.pdf_days_short, ws.fullDays, ws.halfDays, ws.absentDays);
            drawKpiCard(c, margin, kpiTop, cardW, kpiH,
                    COLOR_SAGE_BG, COLOR_SAGE_BORDER, COLOR_TEXT_MUTED, COLOR_FOREST, COLOR_GREEN,
                    context.getString(R.string.tab_daily_attendance), daysVal, daysSub);

            String earnedSub = "";
            if (Math.abs(ws.totalExtra) >= 0.005) {
                String sign = ws.totalExtra > 0 ? "+" : "";
                earnedSub = sign + FormatUtils.formatRupees(ws.totalExtra) + " " + context.getString(R.string.pdf_col_adj);
            }
            drawKpiCard(c, margin + (cardW + gap), kpiTop, cardW, kpiH,
                    COLOR_SAGE_BG, COLOR_SAGE_BORDER, COLOR_TEXT_MUTED, COLOR_FOREST, COLOR_GOLD_TEXT,
                    context.getString(R.string.earned_label), FormatUtils.formatRupees(ws.totalEarned), earnedSub);

            drawKpiCard(c, margin + 2 * (cardW + gap), kpiTop, cardW, kpiH,
                    COLOR_SAGE_PAID, COLOR_SAGE_BORDER, COLOR_TEXT_MUTED, COLOR_GREEN, COLOR_TEXT_SEC,
                    context.getString(R.string.paid_advances), FormatUtils.formatRupees(ws.totalPaid), "");

            drawKpiCard(c, margin + 3 * (cardW + gap), kpiTop, cardW, kpiH,
                    COLOR_GOLD_BG, COLOR_GOLD, COLOR_GOLD_TEXT, COLOR_GOLD_TEXT, COLOR_GOLD_TEXT,
                    context.getString(R.string.balance_due), FormatUtils.formatRupees(ws.getBalanceDue()), "");

            return kpiTop + kpiH + 18f;
        }

        private void drawKpiCard(Canvas c, float x, float y, float w, float h,
                                 int bgColor, int strokeColor, int labelColor, int valColor, int subColor,
                                 String label, String value, String sub) {
            RectF r = new RectF(x, y, x + w, y + h);
            Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
            bg.setColor(bgColor);
            c.drawRoundRect(r, 8f, 8f, bg);

            Paint st = new Paint(Paint.ANTI_ALIAS_FLAG);
            st.setStyle(Paint.Style.STROKE);
            st.setStrokeWidth(1f);
            st.setColor(strokeColor);
            c.drawRoundRect(r, 8f, 8f, st);

            Paint lp = new Paint(Paint.ANTI_ALIAS_FLAG);
            lp.setColor(labelColor);
            lp.setTextSize(8.5f);
            lp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            c.drawText(truncateText(label, lp, w - 16f), x + 9f, y + 18f, lp);

            Paint vp = new Paint(Paint.ANTI_ALIAS_FLAG);
            vp.setColor(valColor);
            vp.setTextSize(14f);
            vp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            c.drawText(truncateText(value, vp, w - 16f), x + 9f, y + 41f, vp);

            if (sub != null && !sub.isEmpty()) {
                Paint sp = new Paint(Paint.ANTI_ALIAS_FLAG);
                sp.setColor(subColor);
                sp.setTextSize(8.5f);
                c.drawText(truncateText(sub, sp, w - 16f), x + 9f, y + 57f, sp);
            }
        }

        private float drawContinuationHeader(Canvas c, int w, float margin) {
            Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
            bar.setColor(COLOR_FOREST);
            c.drawRoundRect(new RectF(margin, 22f, w - margin, 56f), 8f, 8f, bar);

            Paint gold = new Paint(Paint.ANTI_ALIAS_FLAG);
            gold.setColor(COLOR_GOLD);
            c.drawRect(margin, 53f, w - margin, 56f, gold);

            Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
            tp.setColor(Color.WHITE);
            tp.setTextSize(12f);
            tp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            c.drawText(context.getString(R.string.app_name) + "  ·  " + ws.worker.name, margin + 12f, 43f, tp);

            Paint dp = new Paint(Paint.ANTI_ALIAS_FLAG);
            dp.setColor(Color.parseColor("#DCECE2"));
            dp.setTextSize(9.5f);
            dp.setTextAlign(Paint.Align.RIGHT);
            c.drawText(context.getString(R.string.pdf_receipt_badge), w - margin - 12f, 43f, dp);

            return 74f;
        }

        private float drawRow(Canvas c, int w, float margin, float y, ReceiptRow r) {
            float contentW = w - 2 * margin;
            switch (r.type) {
                case SPACER:
                    return y + r.height;

                case SECTION_HEADER: {
                    Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                    dotPaint.setColor(COLOR_GOLD);
                    c.drawCircle(margin + 4f, y + 11f, 3.5f, dotPaint);

                    Paint secPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                    secPaint.setColor(COLOR_FOREST);
                    secPaint.setTextSize(11.5f);
                    secPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                    c.drawText(r.title, margin + 13f, y + 15f, secPaint);
                    return y + r.height;
                }

                case EMPTY_ROW: {
                    Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
                    bg.setColor(COLOR_CREAM);
                    c.drawRoundRect(new RectF(margin, y, w - margin, y + 24f), 6f, 6f, bg);
                    Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
                    tp.setColor(COLOR_TEXT_MUTED);
                    tp.setTextSize(9.5f);
                    c.drawText(r.title, margin + 10f, y + 15.5f, tp);
                    return y + r.height;
                }

                case PAY_TABLE_HEADER: {
                    Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
                    bg.setColor(COLOR_GREEN);
                    c.drawRoundRect(new RectF(margin, y, w - margin, y + 22f), 5f, 5f, bg);

                    Paint hp = new Paint(Paint.ANTI_ALIAS_FLAG);
                    hp.setColor(Color.WHITE);
                    hp.setTextSize(9.5f);
                    hp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                    c.drawText(context.getString(R.string.pdf_col_date), margin + 10f, y + 14.5f, hp);
                    c.drawText(context.getString(R.string.pdf_col_note), margin + 135f, y + 14.5f, hp);
                    hp.setTextAlign(Paint.Align.RIGHT);
                    c.drawText(context.getString(R.string.pdf_col_amount), w - margin - 10f, y + 14.5f, hp);
                    return y + r.height;
                }

                case PAY_ROW: {
                    if (r.stripeIndex % 2 == 1) {
                        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
                        bg.setColor(COLOR_CREAM);
                        c.drawRect(margin, y, w - margin, y + 23f, bg);
                    }
                    Paint div = new Paint();
                    div.setColor(COLOR_BORDER);
                    c.drawLine(margin, y + 23f, w - margin, y + 23f, div);

                    Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
                    tp.setColor(COLOR_FOREST);
                    tp.setTextSize(9.5f);
                    c.drawText(DateUtils.formatShortDisplay(r.payment.payDate), margin + 10f, y + 15f, tp);

                    Paint np = new Paint(Paint.ANTI_ALIAS_FLAG);
                    np.setColor(COLOR_TEXT_SEC);
                    np.setTextSize(9.5f);
                    String note = r.payment.note.isEmpty() ? "-" : r.payment.note;
                    c.drawText(truncateText(note, np, contentW - 235f), margin + 135f, y + 15f, np);

                    Paint ap = new Paint(Paint.ANTI_ALIAS_FLAG);
                    ap.setColor(COLOR_GREEN);
                    ap.setTextSize(10f);
                    ap.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                    ap.setTextAlign(Paint.Align.RIGHT);
                    c.drawText(FormatUtils.formatRupees(r.payment.amount), w - margin - 10f, y + 15f, ap);
                    return y + r.height;
                }

                case ATT_TABLE_HEADER: {
                    Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
                    bg.setColor(COLOR_FOREST);
                    c.drawRoundRect(new RectF(margin, y, w - margin, y + 22f), 5f, 5f, bg);

                    Paint hp = new Paint(Paint.ANTI_ALIAS_FLAG);
                    hp.setColor(Color.WHITE);
                    hp.setTextSize(9.5f);
                    hp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                    c.drawText(context.getString(R.string.pdf_col_date), margin + 10f, y + 14.5f, hp);
                    c.drawText(context.getString(R.string.pdf_col_status), margin + 125f, y + 14.5f, hp);
                    c.drawText(context.getString(R.string.pdf_col_adj), margin + 235f, y + 14.5f, hp);
                    hp.setTextAlign(Paint.Align.RIGHT);
                    c.drawText(context.getString(R.string.pdf_col_earned), w - margin - 10f, y + 14.5f, hp);
                    return y + r.height;
                }

                case ATT_ROW: {
                    AttendanceRecord rec = r.attendance;
                    if (r.stripeIndex % 2 == 1) {
                        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
                        bg.setColor(COLOR_CREAM);
                        c.drawRect(margin, y, w - margin, y + 24f, bg);
                    }
                    Paint div = new Paint();
                    div.setColor(COLOR_BORDER);
                    c.drawLine(margin, y + 24f, w - margin, y + 24f, div);

                    Paint dp = new Paint(Paint.ANTI_ALIAS_FLAG);
                    dp.setColor(COLOR_FOREST);
                    dp.setTextSize(9.5f);
                    c.drawText(DateUtils.formatShortDisplay(rec.workDate), margin + 10f, y + 15.5f, dp);

                    String stLabel;
                    int pillBgColor;
                    int pillTextColor;
                    if (rec.status == AttendanceRecord.STATUS_FULL) {
                        stLabel = context.getString(R.string.full_day);
                        pillBgColor = COLOR_SAGE_BG;
                        pillTextColor = COLOR_GREEN;
                    } else if (rec.status == AttendanceRecord.STATUS_HALF) {
                        stLabel = context.getString(R.string.half_day);
                        pillBgColor = COLOR_GOLD_BG;
                        pillTextColor = COLOR_GOLD_TEXT;
                    } else {
                        stLabel = context.getString(R.string.absent);
                        pillBgColor = COLOR_RED_BG;
                        pillTextColor = COLOR_RED_TEXT;
                    }
                    Paint pillTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                    pillTextPaint.setColor(pillTextColor);
                    pillTextPaint.setTextSize(8.5f);
                    pillTextPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                    float pillW = pillTextPaint.measureText(stLabel) + 14f;
                    Paint pillBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                    pillBgPaint.setColor(pillBgColor);
                    c.drawRoundRect(new RectF(margin + 123f, y + 4f, margin + 123f + pillW, y + 20f), 6f, 6f, pillBgPaint);
                    c.drawText(stLabel, margin + 130f, y + 15f, pillTextPaint);

                    Paint adjPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                    adjPaint.setTextSize(9f);
                    String adjText = "-";
                    if (Math.abs(rec.extraAmount) >= 0.005) {
                        String sign = rec.extraAmount > 0 ? "+" : "";
                        adjText = sign + FormatUtils.formatRupees(rec.extraAmount);
                        if (!rec.extraNote.isEmpty()) adjText += " (" + rec.extraNote + ")";
                        adjPaint.setColor(rec.extraAmount > 0 ? COLOR_GOLD_TEXT : COLOR_RED_TEXT);
                    } else {
                        adjPaint.setColor(COLOR_TEXT_MUTED);
                    }
                    c.drawText(truncateText(adjText, adjPaint, contentW - 315f), margin + 235f, y + 15.5f, adjPaint);

                    Paint ep = new Paint(Paint.ANTI_ALIAS_FLAG);
                    ep.setColor(COLOR_FOREST);
                    ep.setTextSize(10f);
                    ep.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                    ep.setTextAlign(Paint.Align.RIGHT);
                    c.drawText(FormatUtils.formatRupees(rec.getEarnedAmount()), w - margin - 10f, y + 15.5f, ep);
                    return y + r.height;
                }
            }
            return y + r.height;
        }

        private void drawFooter(Canvas c, int w, int h, float margin, int pageNum, int totalPages) {
            float footerTop = h - 44f;

            Paint goldLine = new Paint();
            goldLine.setColor(COLOR_GOLD);
            goldLine.setStrokeWidth(1.5f);
            c.drawLine(margin, footerTop, w - margin, footerTop, goldLine);

            Paint leftPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            leftPaint.setColor(COLOR_FOREST);
            leftPaint.setTextSize(9f);
            leftPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            c.drawText(context.getString(R.string.app_name) + "  ·  " + context.getString(R.string.pdf_footer_author),
                    margin, footerTop + 15f, leftPaint);

            Paint repoPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            repoPaint.setColor(COLOR_GREEN);
            repoPaint.setTextSize(8.5f);
            c.drawText(context.getString(R.string.pdf_footer_repo), margin, footerTop + 28f, repoPaint);

            Paint pagePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            pagePaint.setColor(COLOR_TEXT_MUTED);
            pagePaint.setTextSize(8.5f);
            pagePaint.setTextAlign(Paint.Align.RIGHT);
            c.drawText(context.getString(R.string.pdf_page_fmt, pageNum, totalPages),
                    w - margin, footerTop + 21f, pagePaint);
        }

        private static String truncateText(String text, Paint paint, float maxWidth) {
            if (text == null) return "";
            if (paint.measureText(text) <= maxWidth) return text;
            String ellipsis = "...";
            float ellW = paint.measureText(ellipsis);
            int end = text.length();
            while (end > 0 && paint.measureText(text, 0, end) + ellW > maxWidth) {
                end--;
            }
            return end <= 0 ? ellipsis : text.substring(0, end) + ellipsis;
        }
    }
}
