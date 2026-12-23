package com.siberanka.vibecore.menu;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Formats amounts for a viewer's language: {@code 1,234.50} for English and
 * {@code 1.234,50} for Turkish. Whole amounts show no decimals, fractional
 * amounts always show two.
 */
public final class MoneyFormat {

    private MoneyFormat() {
    }

    public static String format(BigDecimal value, String locale) {
        BigDecimal rounded = value.setScale(2, RoundingMode.DOWN);
        return format(value, locale, rounded.stripTrailingZeros().scale() <= 0 ? 0 : 2);
    }

    public static String format(BigDecimal value, String locale, int decimals) {
        boolean comma = locale != null && locale.toLowerCase(java.util.Locale.ROOT).startsWith("tr");
        char group = comma ? '.' : ',';
        char decimal = comma ? ',' : '.';
        BigDecimal rounded = value.setScale(decimals, RoundingMode.DOWN);
        String plain = rounded.abs().toPlainString();
        int dot = plain.indexOf('.');
        String integer = dot < 0 ? plain : plain.substring(0, dot);
        StringBuilder text = new StringBuilder(rounded.signum() < 0 ? "-" : "");
        for (int index = 0; index < integer.length(); index++) {
            if (index > 0 && (integer.length() - index) % 3 == 0) {
                text.append(group);
            }
            text.append(integer.charAt(index));
        }
        if (dot >= 0) {
            text.append(decimal).append(plain.substring(dot + 1));
        }
        return text.toString();
    }
}
