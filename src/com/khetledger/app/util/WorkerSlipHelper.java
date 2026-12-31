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
import com.khetledger.app.model.StatementData;
import com.khetledger.app.model.Task;
import com.khetledger.app.model.TaskSummary;
import com.khetledger.app.model.WorkerSummary;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Generates localized shareable plain-text worker wage slips and multi-colour receipt-style PDFs
 * (both per-worker wage receipts and date-range / per-task statements) via Android PdfDocument.
 */
public final class WorkerSlipHelper {

    private static final int PAGE_WIDTH = 595;   // A4 width in 72-dpi points
    private static final int PAGE_HEIGHT = 842;  // A4 height in 72-dpi points
    private static final float MARGIN = 32f;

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

    private interface PdfContentWriter {
        void write(OutputStream out) throws IOException;
    }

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

    public static String buildStatementFileName(StatementData data) {
        String scope;
        if (data.singleTask != null) {
            scope = data.singleTask.name.toLowerCase(Locale.US).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
            if (scope.isEmpty()) scope = "Task_" + data.singleTask.id;
        } else {
            scope = "All_Tasks";
        }
        if (data.startDate != null && !data.startDate.isEmpty() && data.endDate != null && !data.endDate.isEmpty()) {
            return "KhetLedger_Statement_" + scope + "_" + data.startDate + "_to_" + data.endDate + ".pdf";
        }
        return "KhetLedger_Statement_" + scope + "_" + DateUtils.todayIso() + ".pdf";
    }

    public static Uri generateCachedPdfUri(Context ctx,
                                           Task task,
                                           WorkerSummary ws,
                                           List<AttendanceRecord> logs,
                                           List<PaymentRecord> payments) throws IOException {
        return writeToCacheAndGetUri(ctx, buildPdfFileName(ws), out ->
                writeReceiptPdf(ctx, task, ws, logs, payments, out));
    }

    public static Uri generateCachedStatementPdfUri(Context ctx, StatementData data) throws IOException {
        return writeToCacheAndGetUri(ctx, buildStatementFileName(data), out ->
                writeStatementPdf(ctx, data, out));
    }

    private static Uri writeToCacheAndGetUri(Context ctx, String fileName, PdfContentWriter writer) throws IOException {
        File dir = new File(ctx.getCacheDir(), "slips");
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("Could not create cache directory.");
        }
        File outFile = new File(dir, fileName);
        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            writer.write(fos);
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
        renderPdfDocument(renderer.getPageCount(), renderer::drawPage, renderer::recycle, out);
    }

    public static void writeStatementPdf(Context ctx, StatementData data, OutputStream out) throws IOException {
        StatementRenderer renderer = new StatementRenderer(ctx, data);
        renderPdfDocument(renderer.getPageCount(), renderer::drawPage, renderer::recycle, out);
    }

    private interface PageDrawer {
        void draw(Canvas canvas, int pageIdx, int totalPages);
    }

    private static void renderPdfDocument(int totalPages, PageDrawer drawer, Runnable cleanup, OutputStream out) throws IOException {
        PdfDocument doc = new PdfDocument();
        try {
            for (int pageIdx = 0; pageIdx < totalPages; pageIdx++) {
                PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(
                        PAGE_WIDTH, PAGE_HEIGHT, pageIdx + 1).create();
                PdfDocument.Page page = doc.startPage(pageInfo);
                drawer.draw(page.getCanvas(), pageIdx, totalPages);
                doc.finishPage(page);
            }
            doc.writeTo(out);
            out.flush();
        } finally {
            doc.close();
            if (cleanup != null) cleanup.run();
        }
    }

    // ==================== SHARED PDF VISUAL BUILDING BLOCKS ====================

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

    private static float drawBannerHeader(Context ctx, Canvas c, Bitmap logoBitmap, String badgeText) {
        float bannerTop = 24f;
        float bannerH = 78f;

        Paint bannerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bannerPaint.setShader(new LinearGradient(
                MARGIN, bannerTop, PAGE_WIDTH - MARGIN, bannerTop + bannerH,
                COLOR_FOREST, COLOR_GREEN, Shader.TileMode.CLAMP));
        c.drawRoundRect(new RectF(MARGIN, bannerTop, PAGE_WIDTH - MARGIN, bannerTop + bannerH), 10f, 10f, bannerPaint);

        Paint goldPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        goldPaint.setColor(COLOR_GOLD);
        c.drawRect(MARGIN, bannerTop + bannerH - 5f, PAGE_WIDTH - MARGIN, bannerTop + bannerH, goldPaint);

        float textStartX = MARGIN + 16f;
        if (logoBitmap != null) {
            RectF logoBox = new RectF(MARGIN + 14f, bannerTop + 14f, MARGIN + 60f, bannerTop + 60f);
            Paint logoBg = new Paint(Paint.ANTI_ALIAS_FLAG);
            logoBg.setColor(COLOR_CREAM);
            c.drawRoundRect(logoBox, 10f, 10f, logoBg);
            Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            c.drawBitmap(logoBitmap, null, logoBox, bmpPaint);
            textStartX = MARGIN + 72f;
        }

        Paint brandPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        brandPaint.setColor(Color.WHITE);
        brandPaint.setTextSize(20f);
        brandPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        String appName = ctx.getString(R.string.app_name);
        c.drawText(appName, textStartX, bannerTop + 34f, brandPaint);

        Paint subBrandPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        subBrandPaint.setColor(Color.parseColor("#DCECE2"));
        subBrandPaint.setTextSize(9.5f);
        c.drawText(ctx.getString(R.string.app_subtitle), textStartX, bannerTop + 51f, subBrandPaint);

        // Place pill beside app name so PDF viewers' top-right page counter never overlaps it
        Paint badgeTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        badgeTextPaint.setColor(COLOR_FOREST);
        badgeTextPaint.setTextSize(9.5f);
        badgeTextPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        float badgeW = badgeTextPaint.measureText(badgeText) + 20f;
        float badgeLeft = textStartX + brandPaint.measureText(appName) + 12f;
        float maxBadgeRight = PAGE_WIDTH - MARGIN - 90f;
        if (badgeLeft + badgeW > maxBadgeRight) {
            badgeLeft = Math.max(textStartX, maxBadgeRight - badgeW);
        }
        RectF badgeRect = new RectF(badgeLeft, bannerTop + 17f, badgeLeft + badgeW, bannerTop + 36f);
        c.drawRoundRect(badgeRect, 10f, 10f, goldPaint);
        c.drawText(badgeText, badgeRect.left + 10f, badgeRect.top + 13f, badgeTextPaint);

        Paint dateRightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        dateRightPaint.setColor(Color.parseColor("#DCECE2"));
        dateRightPaint.setTextSize(9.5f);
        dateRightPaint.setTextAlign(Paint.Align.RIGHT);
        c.drawText(ctx.getString(R.string.pdf_generated, DateUtils.formatShortDisplay(DateUtils.todayIso())),
                PAGE_WIDTH - MARGIN - 14f, bannerTop + 62f, dateRightPaint);

        return bannerTop + bannerH + 12f;
    }

    private static float drawInfoCard(Canvas c, float infoTop,
                                      String leftTitle, String leftSub,
                                      String rightTitle, String rightSub) {
        float contentW = PAGE_WIDTH - 2 * MARGIN;
        float infoH = 62f;
        RectF infoRect = new RectF(MARGIN, infoTop, PAGE_WIDTH - MARGIN, infoTop + infoH);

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
        c.drawRoundRect(new RectF(MARGIN, infoTop, MARGIN + 5f, infoTop + infoH), 3f, 3f, stripePaint);

        Paint leftTitlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        leftTitlePaint.setColor(COLOR_FOREST);
        leftTitlePaint.setTextSize(14.5f);
        leftTitlePaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        c.drawText(truncateText(leftTitle, leftTitlePaint, contentW * 0.52f),
                MARGIN + 16f, infoTop + 26f, leftTitlePaint);

        Paint leftSubPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        leftSubPaint.setColor(COLOR_TEXT_SEC);
        leftSubPaint.setTextSize(10.5f);
        c.drawText(truncateText(leftSub, leftSubPaint, contentW * 0.52f),
                MARGIN + 16f, infoTop + 45f, leftSubPaint);

        Paint rightTitlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        rightTitlePaint.setColor(COLOR_GREEN);
        rightTitlePaint.setTextSize(12f);
        rightTitlePaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        rightTitlePaint.setTextAlign(Paint.Align.RIGHT);
        c.drawText(truncateText(rightTitle, rightTitlePaint, contentW * 0.42f),
                PAGE_WIDTH - MARGIN - 14f, infoTop + 26f, rightTitlePaint);

        if (rightSub != null && !rightSub.isEmpty()) {
            Paint rightSubPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            rightSubPaint.setColor(COLOR_TEXT_MUTED);
            rightSubPaint.setTextSize(10f);
            rightSubPaint.setTextAlign(Paint.Align.RIGHT);
            c.drawText(truncateText(rightSub, rightSubPaint, contentW * 0.42f),
                    PAGE_WIDTH - MARGIN - 14f, infoTop + 45f, rightSubPaint);
        }

        return infoTop + infoH + 12f;
    }

    private static void drawKpiCard(Canvas c, float x, float y, float w, float h,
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

    private static float drawContinuationHeader(Canvas c, String leftTitle, String rightBadge) {
        Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
        bar.setColor(COLOR_FOREST);
        c.drawRoundRect(new RectF(MARGIN, 22f, PAGE_WIDTH - MARGIN, 56f), 8f, 8f, bar);

        Paint gold = new Paint(Paint.ANTI_ALIAS_FLAG);
        gold.setColor(COLOR_GOLD);
        c.drawRect(MARGIN, 53f, PAGE_WIDTH - MARGIN, 56f, gold);

        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        tp.setColor(Color.WHITE);
        tp.setTextSize(12f);
        tp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        c.drawText(truncateText(leftTitle, tp, 310f), MARGIN + 12f, 43f, tp);

        Paint dp = new Paint(Paint.ANTI_ALIAS_FLAG);
        dp.setColor(Color.parseColor("#DCECE2"));
        dp.setTextSize(9.5f);
        dp.setTextAlign(Paint.Align.RIGHT);
        // Inset from top-right corner so viewer page counter does not overlap
        c.drawText(rightBadge, PAGE_WIDTH - MARGIN - 74f, 43f, dp);

        return 74f;
    }

    private static void drawSectionHeader(Canvas c, float y, String title) {
        Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        dotPaint.setColor(COLOR_GOLD);
        c.drawCircle(MARGIN + 4f, y + 11f, 3.5f, dotPaint);

        Paint secPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        secPaint.setColor(COLOR_FOREST);
        secPaint.setTextSize(11.5f);
        secPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        c.drawText(title, MARGIN + 13f, y + 15f, secPaint);
    }

    private static void drawEmptyBox(Canvas c, float y, String message) {
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setColor(COLOR_CREAM);
        c.drawRoundRect(new RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 24f), 6f, 6f, bg);
        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        tp.setColor(COLOR_TEXT_MUTED);
        tp.setTextSize(9.5f);
        c.drawText(message, MARGIN + 10f, y + 15.5f, tp);
    }

    private static void drawStatusPill(Context ctx, Canvas c, float x, float y, int status) {
        String stLabel;
        int pillBgColor;
        int pillTextColor;
        if (status == AttendanceRecord.STATUS_FULL) {
            stLabel = ctx.getString(R.string.full_day);
            pillBgColor = COLOR_SAGE_BG;
            pillTextColor = COLOR_GREEN;
        } else if (status == AttendanceRecord.STATUS_HALF) {
            stLabel = ctx.getString(R.string.half_day);
            pillBgColor = COLOR_GOLD_BG;
            pillTextColor = COLOR_GOLD_TEXT;
        } else {
            stLabel = ctx.getString(R.string.absent);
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
        c.drawRoundRect(new RectF(x, y + 4f, x + pillW, y + 20f), 6f, 6f, pillBgPaint);
        c.drawText(stLabel, x + 7f, y + 15f, pillTextPaint);
    }

    private static void drawFooter(Context ctx, Canvas c, int pageNum, int totalPages) {
        float footerTop = PAGE_HEIGHT - 44f;

        Paint goldLine = new Paint();
        goldLine.setColor(COLOR_GOLD);
        goldLine.setStrokeWidth(1.5f);
        c.drawLine(MARGIN, footerTop, PAGE_WIDTH - MARGIN, footerTop, goldLine);

        Paint leftPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        leftPaint.setColor(COLOR_FOREST);
        leftPaint.setTextSize(9f);
        leftPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        c.drawText(ctx.getString(R.string.app_name) + "  ·  " + ctx.getString(R.string.pdf_footer_author),
                MARGIN, footerTop + 15f, leftPaint);

        Paint repoPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        repoPaint.setColor(COLOR_GREEN);
        repoPaint.setTextSize(8.5f);
        c.drawText(ctx.getString(R.string.pdf_footer_repo), MARGIN, footerTop + 28f, repoPaint);

        Paint pagePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        pagePaint.setColor(COLOR_TEXT_MUTED);
        pagePaint.setTextSize(8.5f);
        pagePaint.setTextAlign(Paint.Align.RIGHT);
        c.drawText(ctx.getString(R.string.pdf_page_fmt, pageNum, totalPages),
                PAGE_WIDTH - MARGIN, footerTop + 21f, pagePaint);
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

    // ==================== 1. PER-WORKER RECEIPT RENDERER ====================

    private enum ReceiptRowType {
        SECTION_HEADER, PAY_TABLE_HEADER, PAY_ROW, ATT_TABLE_HEADER, ATT_ROW, EMPTY_ROW, SPACER
    }

    private static final class ReceiptRow {
        final ReceiptRowType type;
        final float height;
        final String title;
        final PaymentRecord payment;
        final AttendanceRecord attendance;
        final int stripeIndex;

        ReceiptRow(ReceiptRowType type, float height, String title, PaymentRecord payment, AttendanceRecord attendance, int stripeIndex) {
            this.type = type;
            this.height = height;
            this.title = title;
            this.payment = payment;
            this.attendance = attendance;
            this.stripeIndex = stripeIndex;
        }
    }

    private static final class ReceiptRenderer {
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

        private void buildRows() {
            rows.add(new ReceiptRow(ReceiptRowType.SECTION_HEADER, 24f, context.getString(R.string.pdf_sec_payments), null, null, 0));
            if (payments.isEmpty()) {
                rows.add(new ReceiptRow(ReceiptRowType.EMPTY_ROW, 28f, context.getString(R.string.no_payments_recorded), null, null, 0));
            } else {
                rows.add(new ReceiptRow(ReceiptRowType.PAY_TABLE_HEADER, 24f, null, null, null, 0));
                for (int i = 0; i < payments.size(); i++) {
                    rows.add(new ReceiptRow(ReceiptRowType.PAY_ROW, 24f, null, payments.get(i), null, i));
                }
            }

            rows.add(new ReceiptRow(ReceiptRowType.SPACER, 14f, null, null, null, 0));
            rows.add(new ReceiptRow(ReceiptRowType.SECTION_HEADER, 24f, context.getString(R.string.pdf_sec_attendance), null, null, 0));
            if (logs.isEmpty()) {
                rows.add(new ReceiptRow(ReceiptRowType.EMPTY_ROW, 28f, context.getString(R.string.no_attendance_worker), null, null, 0));
            } else {
                rows.add(new ReceiptRow(ReceiptRowType.ATT_TABLE_HEADER, 24f, null, null, null, 0));
                for (int i = 0; i < logs.size(); i++) {
                    rows.add(new ReceiptRow(ReceiptRowType.ATT_ROW, 25f, null, null, logs.get(i), i));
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
            c.drawColor(Color.WHITE);

            float y;
            if (pageIdx == 0) {
                y = drawBannerHeader(context, c, logoBitmap, context.getString(R.string.pdf_receipt_badge));
                String taskTitle = task != null ? task.name : "-";
                String taskMeta = "";
                if (task != null) {
                    taskMeta = task.seasonNote;
                    if (task.isArchived) {
                        taskMeta = taskMeta.isEmpty()
                                ? context.getString(R.string.completed_label)
                                : taskMeta + " · " + context.getString(R.string.completed_label);
                    }
                }
                y = drawInfoCard(c, y,
                        ws.worker.name,
                        context.getString(R.string.basic_wage_fmt, FormatUtils.formatRupees(ws.worker.dailyWage)),
                        taskTitle,
                        taskMeta);

                float contentW = PAGE_WIDTH - 2 * MARGIN;
                float kpiH = 68f;
                float gap = 8f;
                float cardW = (contentW - 3 * gap) / 4f;

                String daysVal = FormatUtils.formatDays(ws.getEffectiveDays()) + " " + context.getString(R.string.days_unit);
                String daysSub = context.getString(R.string.pdf_days_short, ws.fullDays, ws.halfDays, ws.absentDays);
                drawKpiCard(c, MARGIN, y, cardW, kpiH,
                        COLOR_SAGE_BG, COLOR_SAGE_BORDER, COLOR_TEXT_MUTED, COLOR_FOREST, COLOR_GREEN,
                        context.getString(R.string.tab_daily_attendance), daysVal, daysSub);

                String earnedSub = "";
                if (Math.abs(ws.totalExtra) >= 0.005) {
                    String sign = ws.totalExtra > 0 ? "+" : "";
                    earnedSub = sign + FormatUtils.formatRupees(ws.totalExtra) + " " + context.getString(R.string.pdf_col_adj);
                }
                drawKpiCard(c, MARGIN + (cardW + gap), y, cardW, kpiH,
                        COLOR_SAGE_BG, COLOR_SAGE_BORDER, COLOR_TEXT_MUTED, COLOR_FOREST, COLOR_GOLD_TEXT,
                        context.getString(R.string.earned_label), FormatUtils.formatRupees(ws.totalEarned), earnedSub);

                drawKpiCard(c, MARGIN + 2 * (cardW + gap), y, cardW, kpiH,
                        COLOR_SAGE_PAID, COLOR_SAGE_BORDER, COLOR_TEXT_MUTED, COLOR_GREEN, COLOR_TEXT_SEC,
                        context.getString(R.string.paid_advances), FormatUtils.formatRupees(ws.totalPaid), "");

                drawKpiCard(c, MARGIN + 3 * (cardW + gap), y, cardW, kpiH,
                        COLOR_GOLD_BG, COLOR_GOLD, COLOR_GOLD_TEXT, COLOR_GOLD_TEXT, COLOR_GOLD_TEXT,
                        context.getString(R.string.balance_due), FormatUtils.formatRupees(ws.getBalanceDue()), "");

                y += kpiH + 18f;
            } else {
                y = drawContinuationHeader(c,
                        context.getString(R.string.app_name) + "  ·  " + ws.worker.name,
                        context.getString(R.string.pdf_receipt_badge));
            }

            for (ReceiptRow r : pagesPlan.get(pageIdx)) {
                y = drawRow(c, y, r);
            }

            drawFooter(context, c, pageIdx + 1, totalPages);
        }

        private float drawRow(Canvas c, float y, ReceiptRow r) {
            float contentW = PAGE_WIDTH - 2 * MARGIN;
            switch (r.type) {
                case SPACER:
                    return y + r.height;
                case SECTION_HEADER:
                    drawSectionHeader(c, y, r.title);
                    return y + r.height;
                case EMPTY_ROW:
                    drawEmptyBox(c, y, r.title);
                    return y + r.height;
                case PAY_TABLE_HEADER: {
                    Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
                    bg.setColor(COLOR_GREEN);
                    c.drawRoundRect(new RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 22f), 5f, 5f, bg);

                    Paint hp = new Paint(Paint.ANTI_ALIAS_FLAG);
                    hp.setColor(Color.WHITE);
                    hp.setTextSize(9.5f);
                    hp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                    c.drawText(context.getString(R.string.pdf_col_date), MARGIN + 10f, y + 14.5f, hp);
                    c.drawText(context.getString(R.string.pdf_col_note), MARGIN + 135f, y + 14.5f, hp);
                    hp.setTextAlign(Paint.Align.RIGHT);
                    c.drawText(context.getString(R.string.pdf_col_amount), PAGE_WIDTH - MARGIN - 10f, y + 14.5f, hp);
                    return y + r.height;
                }
                case PAY_ROW: {
                    if (r.stripeIndex % 2 == 1) {
                        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
                        bg.setColor(COLOR_CREAM);
                        c.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 23f, bg);
                    }
                    Paint div = new Paint();
                    div.setColor(COLOR_BORDER);
                    c.drawLine(MARGIN, y + 23f, PAGE_WIDTH - MARGIN, y + 23f, div);

                    Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
                    tp.setColor(COLOR_FOREST);
                    tp.setTextSize(9.5f);
                    c.drawText(DateUtils.formatShortDisplay(r.payment.payDate), MARGIN + 10f, y + 15f, tp);

                    Paint np = new Paint(Paint.ANTI_ALIAS_FLAG);
                    np.setColor(COLOR_TEXT_SEC);
                    np.setTextSize(9.5f);
                    String note = r.payment.note.isEmpty() ? "-" : r.payment.note;
                    c.drawText(truncateText(note, np, contentW - 235f), MARGIN + 135f, y + 15f, np);

                    Paint ap = new Paint(Paint.ANTI_ALIAS_FLAG);
                    ap.setColor(COLOR_GREEN);
                    ap.setTextSize(10f);
                    ap.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                    ap.setTextAlign(Paint.Align.RIGHT);
                    c.drawText(FormatUtils.formatRupees(r.payment.amount), PAGE_WIDTH - MARGIN - 10f, y + 15f, ap);
                    return y + r.height;
                }
                case ATT_TABLE_HEADER: {
                    Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
                    bg.setColor(COLOR_FOREST);
                    c.drawRoundRect(new RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 22f), 5f, 5f, bg);

                    Paint hp = new Paint(Paint.ANTI_ALIAS_FLAG);
                    hp.setColor(Color.WHITE);
                    hp.setTextSize(9.5f);
                    hp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                    c.drawText(context.getString(R.string.pdf_col_date), MARGIN + 10f, y + 14.5f, hp);
                    c.drawText(context.getString(R.string.pdf_col_status), MARGIN + 125f, y + 14.5f, hp);
                    c.drawText(context.getString(R.string.pdf_col_adj), MARGIN + 235f, y + 14.5f, hp);
                    hp.setTextAlign(Paint.Align.RIGHT);
                    c.drawText(context.getString(R.string.pdf_col_earned), PAGE_WIDTH - MARGIN - 10f, y + 14.5f, hp);
                    return y + r.height;
                }
                case ATT_ROW: {
                    AttendanceRecord rec = r.attendance;
                    if (r.stripeIndex % 2 == 1) {
                        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
                        bg.setColor(COLOR_CREAM);
                        c.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 24f, bg);
                    }
                    Paint div = new Paint();
                    div.setColor(COLOR_BORDER);
                    c.drawLine(MARGIN, y + 24f, PAGE_WIDTH - MARGIN, y + 24f, div);

                    Paint dp = new Paint(Paint.ANTI_ALIAS_FLAG);
                    dp.setColor(COLOR_FOREST);
                    dp.setTextSize(9.5f);
                    c.drawText(DateUtils.formatShortDisplay(rec.workDate), MARGIN + 10f, y + 15.5f, dp);

                    drawStatusPill(context, c, MARGIN + 123f, y, rec.status);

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
                    c.drawText(truncateText(adjText, adjPaint, contentW - 315f), MARGIN + 235f, y + 15.5f, adjPaint);

                    Paint ep = new Paint(Paint.ANTI_ALIAS_FLAG);
                    ep.setColor(COLOR_FOREST);
                    ep.setTextSize(10f);
                    ep.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                    ep.setTextAlign(Paint.Align.RIGHT);
                    c.drawText(FormatUtils.formatRupees(rec.getEarnedAmount()), PAGE_WIDTH - MARGIN - 10f, y + 15.5f, ep);
                    return y + r.height;
                }
            }
            return y + r.height;
        }
    }

    // ==================== 2. STATEMENT PDF RENDERER (DATE RANGE / PER TASK) ====================

    private enum StmtRowType {
        SECTION_HEADER,
        TASK_HEADER, TASK_ROW, TASK_TOTAL_ROW,
        WORKER_HEADER, WORKER_ROW, WORKER_TOTAL_ROW,
        PAY_HEADER, PAY_ROW,
        ATT_HEADER, ATT_ROW,
        EMPTY_ROW, SPACER
    }

    private static final class StmtRow {
        final StmtRowType type;
        final float height;
        final String title;
        final TaskSummary taskSummary;
        final StatementData.WorkerRow workerRow;
        final StatementData.PaymentRow paymentRow;
        final StatementData.AttendanceRow attendanceRow;
        final int stripeIndex;

        StmtRow(StmtRowType type, float height, String title,
                TaskSummary taskSummary,
                StatementData.WorkerRow workerRow,
                StatementData.PaymentRow paymentRow,
                StatementData.AttendanceRow attendanceRow,
                int stripeIndex) {
            this.type = type;
            this.height = height;
            this.title = title;
            this.taskSummary = taskSummary;
            this.workerRow = workerRow;
            this.paymentRow = paymentRow;
            this.attendanceRow = attendanceRow;
            this.stripeIndex = stripeIndex;
        }
    }

    private static final class StatementRenderer {
        private final Context context;
        private final StatementData data;
        private final List<StmtRow> rows = new ArrayList<>();
        private final List<List<StmtRow>> pagesPlan = new ArrayList<>();
        private Bitmap logoBitmap;

        StatementRenderer(Context context, StatementData data) {
            this.context = context;
            this.data = data;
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

        private void buildRows() {
            // 1. Task Breakdown (only when All Tasks and at least 1 task exists)
            if (data.singleTask == null && !data.summary.taskSummaries.isEmpty()) {
                rows.add(new StmtRow(StmtRowType.SECTION_HEADER, 24f, context.getString(R.string.task_breakdown), null, null, null, null, 0));
                rows.add(new StmtRow(StmtRowType.TASK_HEADER, 24f, null, null, null, null, null, 0));
                for (int i = 0; i < data.summary.taskSummaries.size(); i++) {
                    rows.add(new StmtRow(StmtRowType.TASK_ROW, 24f, null, data.summary.taskSummaries.get(i), null, null, null, i));
                }
                rows.add(new StmtRow(StmtRowType.TASK_TOTAL_ROW, 26f, null, null, null, null, null, 0));
                rows.add(new StmtRow(StmtRowType.SPACER, 14f, null, null, null, null, null, 0));
            }

            // 2. Worker-Wise Ledger Summary
            rows.add(new StmtRow(StmtRowType.SECTION_HEADER, 24f, context.getString(R.string.pdf_sec_worker_summary), null, null, null, null, 0));
            if (data.workerRows.isEmpty()) {
                rows.add(new StmtRow(StmtRowType.EMPTY_ROW, 28f, context.getString(R.string.pdf_no_worker_activity), null, null, null, null, 0));
            } else {
                rows.add(new StmtRow(StmtRowType.WORKER_HEADER, 24f, null, null, null, null, null, 0));
                for (int i = 0; i < data.workerRows.size(); i++) {
                    rows.add(new StmtRow(StmtRowType.WORKER_ROW, 25f, null, null, data.workerRows.get(i), null, null, i));
                }
                rows.add(new StmtRow(StmtRowType.WORKER_TOTAL_ROW, 26f, null, null, null, null, null, 0));
            }

            // 3. Payments & Advances
            rows.add(new StmtRow(StmtRowType.SPACER, 14f, null, null, null, null, null, 0));
            rows.add(new StmtRow(StmtRowType.SECTION_HEADER, 24f, context.getString(R.string.pdf_sec_payments), null, null, null, null, 0));
            if (data.paymentRows.isEmpty()) {
                rows.add(new StmtRow(StmtRowType.EMPTY_ROW, 28f, context.getString(R.string.no_payments_recorded), null, null, null, null, 0));
            } else {
                rows.add(new StmtRow(StmtRowType.PAY_HEADER, 24f, null, null, null, null, null, 0));
                for (int i = 0; i < data.paymentRows.size(); i++) {
                    rows.add(new StmtRow(StmtRowType.PAY_ROW, 24f, null, null, null, data.paymentRows.get(i), null, i));
                }
            }

            // 4. Optional Daily Attendance Log
            if (!data.attendanceRows.isEmpty()) {
                rows.add(new StmtRow(StmtRowType.SPACER, 14f, null, null, null, null, null, 0));
                rows.add(new StmtRow(StmtRowType.SECTION_HEADER, 24f, context.getString(R.string.pdf_sec_attendance), null, null, null, null, 0));
                rows.add(new StmtRow(StmtRowType.ATT_HEADER, 24f, null, null, null, null, null, 0));
                for (int i = 0; i < data.attendanceRows.size(); i++) {
                    rows.add(new StmtRow(StmtRowType.ATT_ROW, 25f, null, null, null, null, data.attendanceRows.get(i), i));
                }
            }
        }

        private void paginate() {
            pagesPlan.clear();
            float firstPageStartY = 274f;
            float nextPageStartY = 78f;
            float maxContentY = PAGE_HEIGHT - 58f;

            List<StmtRow> current = new ArrayList<>();
            float y = firstPageStartY;
            for (StmtRow r : rows) {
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

        private String formatScopeTitle() {
            return data.singleTask != null
                    ? data.singleTask.name
                    : context.getString(R.string.all_tasks);
        }

        private String formatScopeSubtitle() {
            if (data.singleTask != null) {
                String s = data.singleTask.seasonNote;
                if (data.singleTask.isArchived) {
                    s = s.isEmpty()
                            ? context.getString(R.string.completed_label)
                            : s + " · " + context.getString(R.string.completed_label);
                }
                return s.isEmpty() ? context.getString(R.string.pdf_single_task_scope) : s;
            }
            return context.getString(R.string.pdf_tasks_count_fmt, data.summary.taskSummaries.size());
        }

        private String formatPeriodValue() {
            if (data.startDate != null && !data.startDate.isEmpty()
                    && data.endDate != null && !data.endDate.isEmpty()) {
                if (data.startDate.equals(data.endDate)) {
                    return DateUtils.formatShortDisplay(data.startDate);
                }
                return DateUtils.formatShortDisplay(data.startDate) + " → " + DateUtils.formatShortDisplay(data.endDate);
            }
            return context.getString(R.string.preset_all_time);
        }

        void drawPage(Canvas c, int pageIdx, int totalPages) {
            c.drawColor(Color.WHITE);

            float y;
            if (pageIdx == 0) {
                y = drawBannerHeader(context, c, logoBitmap, context.getString(R.string.pdf_statement_badge));
                y = drawInfoCard(c, y,
                        formatScopeTitle(),
                        formatScopeSubtitle(),
                        formatPeriodValue(),
                        context.getString(R.string.date_range));

                float contentW = PAGE_WIDTH - 2 * MARGIN;
                float kpiH = 68f;
                float gap = 8f;
                float cardW = (contentW - 3 * gap) / 4f;

                String workersVal = data.summary.workersWorked + " / " + data.summary.totalRegisteredWorkers;
                String daysSub = FormatUtils.formatDays(data.summary.totalEffectiveDays) + " " + context.getString(R.string.days_unit);
                drawKpiCard(c, MARGIN, y, cardW, kpiH,
                        COLOR_SAGE_BG, COLOR_SAGE_BORDER, COLOR_TEXT_MUTED, COLOR_FOREST, COLOR_GREEN,
                        context.getString(R.string.workers_worked), workersVal, daysSub);

                drawKpiCard(c, MARGIN + (cardW + gap), y, cardW, kpiH,
                        COLOR_SAGE_BG, COLOR_SAGE_BORDER, COLOR_TEXT_MUTED, COLOR_FOREST, COLOR_TEXT_SEC,
                        context.getString(R.string.expense_label), FormatUtils.formatRupees(data.summary.totalExpense), "");

                drawKpiCard(c, MARGIN + 2 * (cardW + gap), y, cardW, kpiH,
                        COLOR_SAGE_PAID, COLOR_SAGE_BORDER, COLOR_TEXT_MUTED, COLOR_GREEN, COLOR_TEXT_SEC,
                        context.getString(R.string.paid_advances), FormatUtils.formatRupees(data.summary.totalPaid), "");

                drawKpiCard(c, MARGIN + 3 * (cardW + gap), y, cardW, kpiH,
                        COLOR_GOLD_BG, COLOR_GOLD, COLOR_GOLD_TEXT, COLOR_GOLD_TEXT, COLOR_GOLD_TEXT,
                        context.getString(R.string.balance_due), FormatUtils.formatRupees(data.summary.getBalanceDue()), "");

                y += kpiH + 18f;
            } else {
                y = drawContinuationHeader(c,
                        context.getString(R.string.app_name) + "  ·  " + formatScopeTitle(),
                        context.getString(R.string.pdf_statement_badge));
            }

            for (StmtRow r : pagesPlan.get(pageIdx)) {
                y = drawRow(c, y, r);
            }

            drawFooter(context, c, pageIdx + 1, totalPages);
        }

        private float drawRow(Canvas c, float y, StmtRow r) {
            float contentW = PAGE_WIDTH - 2 * MARGIN;
            switch (r.type) {
                case SPACER:
                    return y + r.height;
                case SECTION_HEADER:
                    drawSectionHeader(c, y, r.title);
                    return y + r.height;
                case EMPTY_ROW:
                    drawEmptyBox(c, y, r.title);
                    return y + r.height;

                case TASK_HEADER: {
                    Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
                    bg.setColor(COLOR_GREEN);
                    c.drawRoundRect(new RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 22f), 5f, 5f, bg);

                    Paint hp = new Paint(Paint.ANTI_ALIAS_FLAG);
                    hp.setColor(Color.WHITE);
                    hp.setTextSize(9f);
                    hp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                    c.drawText(context.getString(R.string.pdf_col_task), MARGIN + 10f, y + 14.5f, hp);
                    c.drawText(context.getString(R.string.pdf_col_workers), MARGIN + 190f, y + 14.5f, hp);
                    c.drawText(context.getString(R.string.pdf_col_days), MARGIN + 255f, y + 14.5f, hp);
                    hp.setTextAlign(Paint.Align.RIGHT);
                    c.drawText(context.getString(R.string.expense_label), PAGE_WIDTH - MARGIN - 155f, y + 14.5f, hp);
                    c.drawText(context.getString(R.string.paid_label), PAGE_WIDTH - MARGIN - 85f, y + 14.5f, hp);
                    c.drawText(context.getString(R.string.due_label), PAGE_WIDTH - MARGIN - 10f, y + 14.5f, hp);
                    return y + r.height;
                }
                case TASK_ROW: {
                    TaskSummary ts = r.taskSummary;
                    if (r.stripeIndex % 2 == 1) {
                        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
                        bg.setColor(COLOR_CREAM);
                        c.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 23f, bg);
                    }
                    Paint div = new Paint();
                    div.setColor(COLOR_BORDER);
                    c.drawLine(MARGIN, y + 23f, PAGE_WIDTH - MARGIN, y + 23f, div);

                    Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
                    tp.setColor(COLOR_FOREST);
                    tp.setTextSize(9.5f);
                    tp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                    String tLabel = ts.task.name + (ts.task.isArchived ? " (" + context.getString(R.string.completed_label) + ")" : "");
                    c.drawText(truncateText(tLabel, tp, 175f), MARGIN + 10f, y + 15f, tp);

                    Paint mp = new Paint(Paint.ANTI_ALIAS_FLAG);
                    mp.setColor(COLOR_TEXT_SEC);
                    mp.setTextSize(9.5f);
                    c.drawText(ts.workersWorked + "/" + ts.totalWorkers, MARGIN + 190f, y + 15f, mp);
                    c.drawText(FormatUtils.formatDays(ts.totalEffectiveDays), MARGIN + 255f, y + 15f, mp);

                    Paint ap = new Paint(Paint.ANTI_ALIAS_FLAG);
                    ap.setTextSize(9.5f);
                    ap.setTextAlign(Paint.Align.RIGHT);
                    ap.setColor(COLOR_FOREST);
                    c.drawText(FormatUtils.formatRupees(ts.totalExpense), PAGE_WIDTH - MARGIN - 155f, y + 15f, ap);
                    ap.setColor(COLOR_GREEN);
                    c.drawText(FormatUtils.formatRupees(ts.totalPaid), PAGE_WIDTH - MARGIN - 85f, y + 15f, ap);
                    ap.setColor(COLOR_GOLD_TEXT);
                    ap.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                    c.drawText(FormatUtils.formatRupees(ts.getBalanceDue()), PAGE_WIDTH - MARGIN - 10f, y + 15f, ap);
                    return y + r.height;
                }
                case TASK_TOTAL_ROW: {
                    Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
                    bg.setColor(COLOR_SAGE_BG);
                    c.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 25f, bg);

                    Paint linePaint = new Paint();
                    linePaint.setColor(COLOR_FOREST);
                    linePaint.setStrokeWidth(1.2f);
                    c.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint);
                    linePaint.setColor(COLOR_SAGE_BORDER);
                    linePaint.setStrokeWidth(1f);
                    c.drawLine(MARGIN, y + 25f, PAGE_WIDTH - MARGIN, y + 25f, linePaint);

                    Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
                    tp.setColor(COLOR_FOREST);
                    tp.setTextSize(9.5f);
                    tp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                    c.drawText(context.getString(R.string.pdf_total_row), MARGIN + 10f, y + 16f, tp);
                    c.drawText(data.summary.workersWorked + "/" + data.summary.totalRegisteredWorkers, MARGIN + 190f, y + 16f, tp);
                    c.drawText(FormatUtils.formatDays(data.summary.totalEffectiveDays), MARGIN + 255f, y + 16f, tp);

                    Paint ap = new Paint(Paint.ANTI_ALIAS_FLAG);
                    ap.setTextSize(9.5f);
                    ap.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                    ap.setTextAlign(Paint.Align.RIGHT);
                    ap.setColor(COLOR_FOREST);
                    c.drawText(FormatUtils.formatRupees(data.summary.totalExpense), PAGE_WIDTH - MARGIN - 155f, y + 16f, ap);
                    ap.setColor(COLOR_GREEN);
                    c.drawText(FormatUtils.formatRupees(data.summary.totalPaid), PAGE_WIDTH - MARGIN - 85f, y + 16f, ap);
                    ap.setColor(COLOR_GOLD_TEXT);
                    c.drawText(FormatUtils.formatRupees(data.summary.getBalanceDue()), PAGE_WIDTH - MARGIN - 10f, y + 16f, ap);
                    return y + r.height;
                }

                case WORKER_HEADER: {
                    Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
                    bg.setColor(COLOR_FOREST);
                    c.drawRoundRect(new RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 22f), 5f, 5f, bg);

                    Paint hp = new Paint(Paint.ANTI_ALIAS_FLAG);
                    hp.setColor(Color.WHITE);
                    hp.setTextSize(9f);
                    hp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                    c.drawText(context.getString(R.string.pdf_col_worker), MARGIN + 10f, y + 14.5f, hp);
                    c.drawText(context.getString(R.string.pdf_col_days), MARGIN + 185f, y + 14.5f, hp);
                    hp.setTextAlign(Paint.Align.RIGHT);
                    c.drawText(context.getString(R.string.earned_label), PAGE_WIDTH - MARGIN - 155f, y + 14.5f, hp);
                    c.drawText(context.getString(R.string.paid_label), PAGE_WIDTH - MARGIN - 85f, y + 14.5f, hp);
                    c.drawText(context.getString(R.string.due_label), PAGE_WIDTH - MARGIN - 10f, y + 14.5f, hp);
                    return y + r.height;
                }
                case WORKER_ROW: {
                    StatementData.WorkerRow wr = r.workerRow;
                    WorkerSummary ws = wr.summary;
                    if (r.stripeIndex % 2 == 1) {
                        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
                        bg.setColor(COLOR_CREAM);
                        c.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 24f, bg);
                    }
                    Paint div = new Paint();
                    div.setColor(COLOR_BORDER);
                    c.drawLine(MARGIN, y + 24f, PAGE_WIDTH - MARGIN, y + 24f, div);

                    Paint wp = new Paint(Paint.ANTI_ALIAS_FLAG);
                    wp.setColor(COLOR_FOREST);
                    wp.setTextSize(9.5f);
                    wp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                    String wName = data.singleTask == null ? ws.worker.name + " (" + wr.taskName + ")" : ws.worker.name;
                    c.drawText(truncateText(wName, wp, 170f), MARGIN + 10f, y + 15.5f, wp);

                    Paint dp = new Paint(Paint.ANTI_ALIAS_FLAG);
                    dp.setColor(COLOR_TEXT_SEC);
                    dp.setTextSize(9f);
                    String daysStr = FormatUtils.formatDays(ws.getEffectiveDays()) + "d (" + ws.fullDays + "F/" + ws.halfDays + "H)";
                    c.drawText(truncateText(daysStr, dp, 115f), MARGIN + 185f, y + 15.5f, dp);

                    Paint ap = new Paint(Paint.ANTI_ALIAS_FLAG);
                    ap.setTextSize(9.5f);
                    ap.setTextAlign(Paint.Align.RIGHT);
                    ap.setColor(COLOR_FOREST);
                    c.drawText(FormatUtils.formatRupees(ws.totalEarned), PAGE_WIDTH - MARGIN - 155f, y + 15.5f, ap);
                    ap.setColor(COLOR_GREEN);
                    c.drawText(FormatUtils.formatRupees(ws.totalPaid), PAGE_WIDTH - MARGIN - 85f, y + 15.5f, ap);
                    ap.setColor(COLOR_GOLD_TEXT);
                    ap.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                    c.drawText(FormatUtils.formatRupees(ws.getBalanceDue()), PAGE_WIDTH - MARGIN - 10f, y + 15.5f, ap);
                    return y + r.height;
                }
                case WORKER_TOTAL_ROW: {
                    double totalEffDays = 0.0;
                    int totalFull = 0;
                    int totalHalf = 0;
                    double sumEarned = 0.0;
                    double sumPaid = 0.0;
                    for (StatementData.WorkerRow wr : data.workerRows) {
                        WorkerSummary ws = wr.summary;
                        totalEffDays += ws.getEffectiveDays();
                        totalFull += ws.fullDays;
                        totalHalf += ws.halfDays;
                        sumEarned += ws.totalEarned;
                        sumPaid += ws.totalPaid;
                    }

                    Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
                    bg.setColor(COLOR_SAGE_BG);
                    c.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 25f, bg);

                    Paint linePaint = new Paint();
                    linePaint.setColor(COLOR_FOREST);
                    linePaint.setStrokeWidth(1.2f);
                    c.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint);
                    linePaint.setColor(COLOR_SAGE_BORDER);
                    linePaint.setStrokeWidth(1f);
                    c.drawLine(MARGIN, y + 25f, PAGE_WIDTH - MARGIN, y + 25f, linePaint);

                    Paint wp = new Paint(Paint.ANTI_ALIAS_FLAG);
                    wp.setColor(COLOR_FOREST);
                    wp.setTextSize(9.5f);
                    wp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                    String totalLabel = context.getString(R.string.pdf_total_row)
                            + " (" + context.getString(R.string.pdf_total_workers_fmt, data.workerRows.size()) + ")";
                    c.drawText(truncateText(totalLabel, wp, 170f), MARGIN + 10f, y + 16f, wp);

                    Paint dp = new Paint(Paint.ANTI_ALIAS_FLAG);
                    dp.setColor(COLOR_FOREST);
                    dp.setTextSize(9f);
                    dp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                    String daysStr = FormatUtils.formatDays(totalEffDays) + "d (" + totalFull + "F/" + totalHalf + "H)";
                    c.drawText(truncateText(daysStr, dp, 115f), MARGIN + 185f, y + 16f, dp);

                    Paint ap = new Paint(Paint.ANTI_ALIAS_FLAG);
                    ap.setTextSize(9.5f);
                    ap.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                    ap.setTextAlign(Paint.Align.RIGHT);
                    ap.setColor(COLOR_FOREST);
                    c.drawText(FormatUtils.formatRupees(sumEarned), PAGE_WIDTH - MARGIN - 155f, y + 16f, ap);
                    ap.setColor(COLOR_GREEN);
                    c.drawText(FormatUtils.formatRupees(sumPaid), PAGE_WIDTH - MARGIN - 85f, y + 16f, ap);
                    ap.setColor(COLOR_GOLD_TEXT);
                    c.drawText(FormatUtils.formatRupees(sumEarned - sumPaid), PAGE_WIDTH - MARGIN - 10f, y + 16f, ap);
                    return y + r.height;
                }

                case PAY_HEADER: {
                    Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
                    bg.setColor(COLOR_GREEN);
                    c.drawRoundRect(new RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 22f), 5f, 5f, bg);

                    Paint hp = new Paint(Paint.ANTI_ALIAS_FLAG);
                    hp.setColor(Color.WHITE);
                    hp.setTextSize(9f);
                    hp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                    c.drawText(context.getString(R.string.pdf_col_date), MARGIN + 10f, y + 14.5f, hp);
                    c.drawText(context.getString(R.string.pdf_col_worker), MARGIN + 105f, y + 14.5f, hp);
                    c.drawText(context.getString(R.string.pdf_col_note), MARGIN + 260f, y + 14.5f, hp);
                    hp.setTextAlign(Paint.Align.RIGHT);
                    c.drawText(context.getString(R.string.pdf_col_amount), PAGE_WIDTH - MARGIN - 10f, y + 14.5f, hp);
                    return y + r.height;
                }
                case PAY_ROW: {
                    StatementData.PaymentRow pr = r.paymentRow;
                    if (r.stripeIndex % 2 == 1) {
                        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
                        bg.setColor(COLOR_CREAM);
                        c.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 23f, bg);
                    }
                    Paint div = new Paint();
                    div.setColor(COLOR_BORDER);
                    c.drawLine(MARGIN, y + 23f, PAGE_WIDTH - MARGIN, y + 23f, div);

                    Paint dp = new Paint(Paint.ANTI_ALIAS_FLAG);
                    dp.setColor(COLOR_FOREST);
                    dp.setTextSize(9f);
                    c.drawText(DateUtils.formatShortDisplay(pr.record.payDate), MARGIN + 10f, y + 15f, dp);

                    Paint wp = new Paint(Paint.ANTI_ALIAS_FLAG);
                    wp.setColor(COLOR_FOREST);
                    wp.setTextSize(9.5f);
                    String who = data.singleTask == null ? pr.workerName + " (" + pr.taskName + ")" : pr.workerName;
                    c.drawText(truncateText(who, wp, 148f), MARGIN + 105f, y + 15f, wp);

                    Paint np = new Paint(Paint.ANTI_ALIAS_FLAG);
                    np.setColor(COLOR_TEXT_SEC);
                    np.setTextSize(9f);
                    String note = pr.record.note.isEmpty() ? "-" : pr.record.note;
                    c.drawText(truncateText(note, np, contentW - 345f), MARGIN + 260f, y + 15f, np);

                    Paint ap = new Paint(Paint.ANTI_ALIAS_FLAG);
                    ap.setColor(COLOR_GREEN);
                    ap.setTextSize(9.5f);
                    ap.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                    ap.setTextAlign(Paint.Align.RIGHT);
                    c.drawText(FormatUtils.formatRupees(pr.record.amount), PAGE_WIDTH - MARGIN - 10f, y + 15f, ap);
                    return y + r.height;
                }

                case ATT_HEADER: {
                    Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
                    bg.setColor(COLOR_FOREST);
                    c.drawRoundRect(new RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 22f), 5f, 5f, bg);

                    Paint hp = new Paint(Paint.ANTI_ALIAS_FLAG);
                    hp.setColor(Color.WHITE);
                    hp.setTextSize(9f);
                    hp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                    c.drawText(context.getString(R.string.pdf_col_date), MARGIN + 10f, y + 14.5f, hp);
                    c.drawText(context.getString(R.string.pdf_col_worker), MARGIN + 95f, y + 14.5f, hp);
                    c.drawText(context.getString(R.string.pdf_col_status), MARGIN + 235f, y + 14.5f, hp);
                    c.drawText(context.getString(R.string.pdf_col_adj), MARGIN + 335f, y + 14.5f, hp);
                    hp.setTextAlign(Paint.Align.RIGHT);
                    c.drawText(context.getString(R.string.pdf_col_earned), PAGE_WIDTH - MARGIN - 10f, y + 14.5f, hp);
                    return y + r.height;
                }
                case ATT_ROW: {
                    StatementData.AttendanceRow ar = r.attendanceRow;
                    AttendanceRecord rec = ar.record;
                    if (r.stripeIndex % 2 == 1) {
                        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
                        bg.setColor(COLOR_CREAM);
                        c.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 24f, bg);
                    }
                    Paint div = new Paint();
                    div.setColor(COLOR_BORDER);
                    c.drawLine(MARGIN, y + 24f, PAGE_WIDTH - MARGIN, y + 24f, div);

                    Paint dp = new Paint(Paint.ANTI_ALIAS_FLAG);
                    dp.setColor(COLOR_FOREST);
                    dp.setTextSize(9f);
                    c.drawText(DateUtils.formatShortDisplay(rec.workDate), MARGIN + 10f, y + 15.5f, dp);

                    Paint wp = new Paint(Paint.ANTI_ALIAS_FLAG);
                    wp.setColor(COLOR_FOREST);
                    wp.setTextSize(9f);
                    String who = data.singleTask == null ? ar.workerName + " (" + ar.taskName + ")" : ar.workerName;
                    c.drawText(truncateText(who, wp, 134f), MARGIN + 95f, y + 15.5f, wp);

                    drawStatusPill(context, c, MARGIN + 233f, y, rec.status);

                    Paint adjPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                    adjPaint.setTextSize(8.5f);
                    String adjText = "-";
                    if (Math.abs(rec.extraAmount) >= 0.005) {
                        String sign = rec.extraAmount > 0 ? "+" : "";
                        adjText = sign + FormatUtils.formatRupees(rec.extraAmount);
                        adjPaint.setColor(rec.extraAmount > 0 ? COLOR_GOLD_TEXT : COLOR_RED_TEXT);
                    } else {
                        adjPaint.setColor(COLOR_TEXT_MUTED);
                    }
                    c.drawText(truncateText(adjText, adjPaint, contentW - 410f), MARGIN + 335f, y + 15.5f, adjPaint);

                    Paint ep = new Paint(Paint.ANTI_ALIAS_FLAG);
                    ep.setColor(COLOR_FOREST);
                    ep.setTextSize(9.5f);
                    ep.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                    ep.setTextAlign(Paint.Align.RIGHT);
                    c.drawText(FormatUtils.formatRupees(rec.getEarnedAmount()), PAGE_WIDTH - MARGIN - 10f, y + 15.5f, ep);
                    return y + r.height;
                }
            }
            return y + r.height;
        }
    }
}
