/*
 * Copyright (c) 2026 Hans Bakker
 *
 * Licensed under the MIT License. See the LICENSE file in the project root
 * for the full licence text.
 */

package paint.shared.utils;

/**
 * Reads a number typed by the user, whatever the regional settings of the computer: a decimal
 * point ({@code 0.5}) and a decimal comma ({@code 0,5}) both work. Text that is not unambiguously
 * one number, such as {@code 1,000.5} or {@code abc}, gives nothing, so that the caller can say
 * so instead of quietly using another value.
 */
public final class NumberInput {

    private NumberInput() {
    }

    /**
     * Reads a number from a CSV file: as {@link Double#parseDouble}, so {@code NaN} (a Tau that
     * could not be fitted) and {@code 1E-3} as before, and a decimal comma ({@code 0,5}, as Excel
     * with Dutch regional settings saves it) as a decimal point.
     *
     * @param text the value in the file
     * @return the number
     * @throws NumberFormatException if the value is not one number ({@code 1,000.5} is refused)
     */
    public static double parseCsvDouble(String text) {
        return Double.parseDouble(toPointDecimal(text, true));
    }

    /**
     * A number written with a decimal comma, with a decimal point instead ({@code 0,5} becomes
     * {@code 0.5}); any other text unchanged. For copying a value from a file in Dutch format into
     * a file in the applications' own format.
     */
    public static String toPointDecimal(String text) {
        try {
            return toPointDecimal(text, true);
        } catch (NumberFormatException e) {
            return text;
        }
    }

    private static String toPointDecimal(String text, boolean strict) {
        if (text == null) {
            throw new NumberFormatException("null");
        }
        final String value = text.trim();
        if (value.indexOf(',') < 0) {
            return value;
        }
        if (value.indexOf('.') >= 0 || value.indexOf(',') != value.lastIndexOf(',')) {
            throw new NumberFormatException("not one number: " + text);
        }
        final String point = value.replace(',', '.');
        Double.parseDouble(point);      // only a number gets its comma replaced
        return point;
    }

    /**
     * @param text what the user typed
     * @return the number, or {@code null} if the text is not one number
     */
    public static Double parse(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String value = text.trim();
        final boolean comma = value.indexOf(',') >= 0;
        if (comma) {
            // One decimal comma and no point; anything else (1,000.5 or 0,5,1) is ambiguous.
            if (value.indexOf('.') >= 0 || value.indexOf(',') != value.lastIndexOf(',')) {
                return null;
            }
            value = value.replace(',', '.');
        }
        try {
            final double number = Double.parseDouble(value);
            return Double.isFinite(number) ? number : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
