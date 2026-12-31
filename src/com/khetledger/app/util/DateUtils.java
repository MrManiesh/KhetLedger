package com.khetledger.app.util;

import android.content.Context;

import com.khetledger.app.R;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Date conversion and arithmetic helpers using ISO yyyy-MM-dd strings for SQLite storage.
 */
public final class DateUtils {

    private static final String ISO_PATTERN = "yyyy-MM-dd";
    private static final String DISPLAY_PATTERN = "dd MMM yyyy";

    private DateUtils() {}

    public static String todayIso() {
        return formatIso(new Date());
    }

    public static String formatIso(Date date) {
        SimpleDateFormat sdf = new SimpleDateFormat(ISO_PATTERN, Locale.US);
        return sdf.format(date);
    }

    public static String formatIso(int year, int monthZeroBased, int dayOfMonth) {
        Calendar cal = Calendar.getInstance();
        cal.set(year, monthZeroBased, dayOfMonth, 0, 0, 0);
        return formatIso(cal.getTime());
    }

    public static Date parseIso(String isoDate) {
        SimpleDateFormat sdf = new SimpleDateFormat(ISO_PATTERN, Locale.US);
        try {
            return sdf.parse(isoDate);
        } catch (ParseException e) {
            return new Date();
        }
    }

    public static String shiftDays(String isoDate, int deltaDays) {
        Calendar cal = Calendar.getInstance();
        cal.setTime(parseIso(isoDate));
        cal.add(Calendar.DAY_OF_MONTH, deltaDays);
        return formatIso(cal.getTime());
    }

    public static String formatDisplay(Context ctx, String isoDate) {
        String today = todayIso();
        String yesterday = shiftDays(today, -1);
        String pretty = formatShortDisplay(isoDate);
        if (isoDate.equals(today)) {
            return ctx.getString(R.string.today_prefix, pretty);
        }
        if (isoDate.equals(yesterday)) {
            return ctx.getString(R.string.yesterday_prefix, pretty);
        }
        return pretty;
    }

    public static String formatDisplay(String isoDate) {
        String today = todayIso();
        String yesterday = shiftDays(today, -1);
        String pretty = formatShortDisplay(isoDate);
        if (isoDate.equals(today)) {
            return "Today · " + pretty;
        }
        if (isoDate.equals(yesterday)) {
            return "Yesterday · " + pretty;
        }
        return pretty;
    }

    public static String formatShortDisplay(String isoDate) {
        SimpleDateFormat sdf = new SimpleDateFormat(DISPLAY_PATTERN, Locale.US);
        return sdf.format(parseIso(isoDate));
    }

    public static String startOfMonthIso() {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.DAY_OF_MONTH, 1);
        return formatIso(cal.getTime());
    }

    public static String daysAgoIso(int daysAgo) {
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_MONTH, -daysAgo);
        return formatIso(cal.getTime());
    }

    public static String formatChartAxisLabel(String isoDate) {
        SimpleDateFormat sdf = new SimpleDateFormat("dd/MM", Locale.US);
        return sdf.format(parseIso(isoDate));
    }

    public static String formatMonthYear(int year, int monthZeroBased) {
        Calendar cal = Calendar.getInstance();
        cal.set(year, monthZeroBased, 1, 0, 0, 0);
        SimpleDateFormat sdf = new SimpleDateFormat("MMMM yyyy", Locale.getDefault());
        return sdf.format(cal.getTime());
    }
}
