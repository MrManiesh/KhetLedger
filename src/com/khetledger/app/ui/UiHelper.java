package com.khetledger.app.ui;

import android.app.DatePickerDialog;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.widget.TextView;

import com.khetledger.app.util.DateUtils;

import java.util.Calendar;
import java.util.Locale;

/**
 * Shared UI styling and picker helpers.
 */
public final class UiHelper {

    public interface OnDatePickedListener {
        void onDatePicked(String isoDate);
    }

    private UiHelper() {}

    public static int dp(Context ctx, int dp) {
        return Math.round(dp * ctx.getResources().getDisplayMetrics().density);
    }

    public static GradientDrawable makeRoundedRect(Context ctx, int fillColor, int strokeColor, int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setColor(fillColor);
        gd.setCornerRadius(dp(ctx, radiusDp));
        if (strokeColor != 0) {
            gd.setStroke(dp(ctx, 1), strokeColor);
        }
        return gd;
    }

    /** Creates an oval/circle drawable for dots and badges. */
    public static GradientDrawable makeCircle(Context ctx, int fillColor, int strokeColor) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.OVAL);
        gd.setColor(fillColor);
        if (strokeColor != 0) {
            gd.setStroke(dp(ctx, 1), strokeColor);
        }
        return gd;
    }

    /** Extracts 1 or 2 uppercase initials from a worker's name. */
    public static String getInitials(String name) {
        if (name == null) return "W";
        String trimmed = name.trim();
        if (trimmed.isEmpty()) return "W";
        String[] parts = trimmed.split("\\s+");
        String first = parts[0].substring(0, 1).toUpperCase(Locale.getDefault());
        if (parts.length > 1 && !parts[parts.length - 1].isEmpty()) {
            return first + parts[parts.length - 1].substring(0, 1).toUpperCase(Locale.getDefault());
        }
        return first;
    }

    public static void styleTogglePill(TextView tv, boolean active,
                                       int activeBg, int activeText, int activeStroke,
                                       int inactiveBg, int inactiveText, int inactiveStroke) {
        Context ctx = tv.getContext();
        if (active) {
            tv.setBackground(makeRoundedRect(ctx, activeBg, activeStroke, 8));
            tv.setTextColor(activeText);
            tv.setTypeface(null, Typeface.BOLD);
        } else {
            tv.setBackground(makeRoundedRect(ctx, inactiveBg, inactiveStroke, 8));
            tv.setTextColor(inactiveText);
            tv.setTypeface(null, Typeface.NORMAL);
        }
    }

    public static void showDatePicker(Context ctx, String currentIso, final OnDatePickedListener listener) {
        Calendar cal = Calendar.getInstance();
        if (currentIso != null && !currentIso.isEmpty()) {
            cal.setTime(DateUtils.parseIso(currentIso));
        }
        DatePickerDialog dlg = new DatePickerDialog(
                ctx,
                (view, year, month, dayOfMonth) -> {
                    String picked = DateUtils.formatIso(year, month, dayOfMonth);
                    listener.onDatePicked(picked);
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
        );
        dlg.show();
    }
}
