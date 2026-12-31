package com.khetledger.app.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import com.khetledger.app.R;
import com.khetledger.app.model.DailyChartPoint;
import com.khetledger.app.util.FormatUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Lightweight custom Canvas 7-day bar chart showing daily field expenses (emerald bars)
 * and worker headcount badges (wheat gold) with tap-to-inspect selection.
 */
public class MiniBarChartView extends View {

    public interface OnBarSelectedListener {
        void onBarSelected(DailyChartPoint point);
    }

    private final List<DailyChartPoint> points = new ArrayList<>();
    private int selectedIndex = -1;
    private OnBarSelectedListener listener;

    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barSelectedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint emptyBarPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint valuePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint workerPillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint workerTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public MiniBarChartView(Context context) {
        super(context);
        init(context);
    }

    public MiniBarChartView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public MiniBarChartView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context ctx) {
        gridPaint.setColor(ctx.getColor(R.color.border_subtle));
        gridPaint.setStrokeWidth(dp(1));

        barPaint.setColor(ctx.getColor(R.color.emerald_primary));
        barSelectedPaint.setColor(ctx.getColor(R.color.amber_border));
        emptyBarPaint.setColor(ctx.getColor(R.color.bg_input));

        valuePaint.setColor(ctx.getColor(R.color.text_secondary));
        valuePaint.setTextSize(sp(9.5f));
        valuePaint.setTextAlign(Paint.Align.CENTER);
        valuePaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        labelPaint.setColor(ctx.getColor(R.color.text_muted));
        labelPaint.setTextSize(sp(10f));
        labelPaint.setTextAlign(Paint.Align.CENTER);

        workerPillPaint.setColor(ctx.getColor(R.color.amber_bg));
        workerTextPaint.setColor(ctx.getColor(R.color.amber_text));
        workerTextPaint.setTextSize(sp(8.5f));
        workerTextPaint.setTextAlign(Paint.Align.CENTER);
        workerTextPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
    }

    public void setData(List<DailyChartPoint> data, OnBarSelectedListener listener) {
        this.points.clear();
        if (data != null) {
            this.points.addAll(data);
        }
        this.listener = listener;
        // Default select the latest day with expense > 0, or the last day
        this.selectedIndex = -1;
        for (int i = points.size() - 1; i >= 0; i--) {
            if (points.get(i).expense > 0) {
                selectedIndex = i;
                break;
            }
        }
        if (selectedIndex == -1 && !points.isEmpty()) {
            selectedIndex = points.size() - 1;
        }
        invalidate();
        if (listener != null && selectedIndex >= 0 && selectedIndex < points.size()) {
            listener.onBarSelected(points.get(selectedIndex));
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (points.isEmpty()) return super.onTouchEvent(event);
        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            return true;
        }
        if (event.getAction() == MotionEvent.ACTION_UP) {
            float slotW = getWidth() / (float) points.size();
            int idx = (int) (event.getX() / slotW);
            idx = Math.max(0, Math.min(points.size() - 1, idx));
            selectedIndex = idx;
            invalidate();
            if (listener != null) {
                listener.onBarSelected(points.get(idx));
            }
            performClick();
            return true;
        }
        return super.onTouchEvent(event);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (points.isEmpty()) return;

        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float topPad = dp(28);
        float bottomPad = dp(24);
        float baseLineY = h - bottomPad;
        float maxBarH = Math.max(dp(20), baseLineY - topPad);

        // Baseline and subtle mid-grid line
        canvas.drawLine(dp(4), baseLineY, w - dp(4), baseLineY, gridPaint);
        canvas.drawLine(dp(4), baseLineY - maxBarH * 0.5f, w - dp(4), baseLineY - maxBarH * 0.5f, gridPaint);

        double maxExpense = 1.0;
        for (DailyChartPoint p : points) {
            if (p.expense > maxExpense) maxExpense = p.expense;
        }

        int n = points.size();
        float slotW = w / (float) n;
        float barW = Math.min(dp(28), slotW * 0.56f);
        float cornerR = dp(6);

        for (int i = 0; i < n; i++) {
            DailyChartPoint p = points.get(i);
            float cx = slotW * i + slotW * 0.5f;
            float left = cx - barW * 0.5f;
            float right = cx + barW * 0.5f;

            if (p.expense > 0) {
                float ratio = (float) (p.expense / maxExpense);
                float barH = Math.max(dp(8), ratio * maxBarH);
                float top = baseLineY - barH;

                Paint paint = (i == selectedIndex) ? barSelectedPaint : barPaint;
                canvas.drawRoundRect(new RectF(left, top, right, baseLineY), cornerR, cornerR, paint);
                // Flatten bottom corners cleanly against baseline
                canvas.drawRect(new RectF(left, Math.max(top, baseLineY - cornerR), right, baseLineY), paint);

                // Compact ₹ label above bar + worker badge pill
                String valText = compactRupees(p.expense);
                canvas.drawText(valText, cx, top - dp(15), valuePaint);

                String wBadge = p.workersWorked + "w";
                float pillW = workerTextPaint.measureText(wBadge) + dp(8);
                float pillTop = top - dp(13);
                canvas.drawRoundRect(new RectF(cx - pillW * 0.5f, pillTop, cx + pillW * 0.5f, pillTop + dp(11)),
                        dp(4), dp(4), workerPillPaint);
                canvas.drawText(wBadge, cx, pillTop + dp(8.5f), workerTextPaint);
            } else {
                float top = baseLineY - dp(4);
                canvas.drawRoundRect(new RectF(left, top, right, baseLineY), dp(2), dp(2), emptyBarPaint);
            }

            labelPaint.setTypeface(i == selectedIndex
                    ? Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    : Typeface.DEFAULT);
            labelPaint.setColor(getContext().getColor(i == selectedIndex ? R.color.text_primary : R.color.text_muted));
            canvas.drawText(p.shortLabel, cx, h - dp(6), labelPaint);
        }
    }

    private static String compactRupees(double amount) {
        if (amount >= 100000) {
            return String.format(Locale.US, "₹%.1fL", amount / 100000.0);
        }
        if (amount >= 1000) {
            double k = amount / 1000.0;
            return (Math.abs(k - Math.round(k)) < 0.05)
                    ? String.format(Locale.US, "₹%dk", Math.round(k))
                    : String.format(Locale.US, "₹%.1fk", k);
        }
        return FormatUtils.formatRupees(amount);
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    private float sp(float v) {
        return v * getResources().getDisplayMetrics().scaledDensity;
    }
}
