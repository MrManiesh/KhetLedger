package com.khetledger.app.util;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * Formatting helpers for Indian Rupee currency and day counts.
 */
public final class FormatUtils {

    private FormatUtils() {}

    /**
     * Formats an amount in Indian Rupees (₹), hiding ".00" for whole numbers
     * and using Indian comma grouping (e.g., ₹1,25,450 or ₹450.50).
     */
    public static String formatRupees(double amount) {
        boolean negative = amount < -0.005;
        double abs = Math.abs(amount);
        long whole = Math.round(abs);
        boolean isWhole = Math.abs(abs - whole) < 0.005;

        String formattedNumber;
        if (isWhole) {
            formattedNumber = formatIndianGrouping(whole);
        } else {
            double rounded = Math.round(abs * 100.0) / 100.0;
            long intPart = (long) rounded;
            int decPart = (int) Math.round((rounded - intPart) * 100.0);
            if (decPart == 100) {
                intPart += 1;
                decPart = 0;
            }
            String decStr = decPart == 0 ? "" : (decPart % 10 == 0 ? "." + (decPart / 10) : String.format(Locale.US, ".%02d", decPart));
            formattedNumber = formatIndianGrouping(intPart) + decStr;
        }
        return (negative ? "-₹" : "₹") + formattedNumber;
    }

    private static String formatIndianGrouping(long value) {
        String s = Long.toString(value);
        int len = s.length();
        if (len <= 3) return s;

        StringBuilder sb = new StringBuilder();
        String lastThree = s.substring(len - 3);
        String rest = s.substring(0, len - 3);
        int restLen = rest.length();
        for (int i = 0; i < restLen; i++) {
            sb.append(rest.charAt(i));
            int remaining = restLen - 1 - i;
            if (remaining > 0 && remaining % 2 == 0) {
                sb.append(',');
            }
        }
        sb.append(',').append(lastThree);
        return sb.toString();
    }

    public static String formatDays(double days) {
        long whole = Math.round(days);
        if (Math.abs(days - whole) < 0.01) {
            return Long.toString(whole);
        }
        DecimalFormat df = new DecimalFormat("0.#", new DecimalFormatSymbols(Locale.US));
        return df.format(days);
    }

    public static String formatPlainAmount(double amount) {
        long whole = Math.round(amount);
        if (Math.abs(amount - whole) < 0.005) {
            return Long.toString(whole);
        }
        return String.format(Locale.US, "%.2f", amount);
    }
}
