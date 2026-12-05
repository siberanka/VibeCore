package com.siberanka.vibecore.shop;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Optional;

/**
 * When a quota counter starts again. A period divides time into numbered windows in a time zone; a counter
 * belongs to one window and counts as zero in every later one.
 *
 * <ul>
 *   <li>{@code day}: from local midnight to the next local midnight</li>
 *   <li>{@code week}: from Monday 00:00 to the next Monday 00:00, local time</li>
 *   <li>{@code forever}: never ends</li>
 *   <li>an interval such as {@code 6h}: windows of that length counted from local midnight of 1970-01-01,
 *       so 6 hours resets at 00:00, 06:00, 12:00 and 18:00 local time</li>
 * </ul>
 * A change of the zone's UTC offset (daylight saving) shortens or lengthens at most one window.
 */
public record QuotaPeriod(Kind kind, long seconds) {

    public enum Kind { DAY, WEEK, FOREVER, INTERVAL }

    public static final QuotaPeriod DAY = new QuotaPeriod(Kind.DAY, 0);
    public static final QuotaPeriod WEEK = new QuotaPeriod(Kind.WEEK, 0);
    public static final QuotaPeriod FOREVER = new QuotaPeriod(Kind.FOREVER, 0);

    /** Shortest and longest restock interval. */
    public static final Duration MIN_INTERVAL = Duration.ofMinutes(1);
    public static final Duration MAX_INTERVAL = Duration.ofDays(366);

    public QuotaPeriod {
        if (kind == Kind.INTERVAL && (seconds < MIN_INTERVAL.toSeconds() || seconds > MAX_INTERVAL.toSeconds())) {
            throw new IllegalArgumentException("interval out of range");
        }
    }

    public static QuotaPeriod interval(Duration duration) {
        return new QuotaPeriod(Kind.INTERVAL, duration.toSeconds());
    }

    /** Parses {@code day}, {@code week} or {@code forever}. */
    public static Optional<QuotaPeriod> named(String text) {
        return switch (text.toLowerCase(Locale.ROOT)) {
            case "day" -> Optional.of(DAY);
            case "week" -> Optional.of(WEEK);
            case "forever" -> Optional.of(FOREVER);
            default -> Optional.empty();
        };
    }

    /**
     * Parses a duration of whole numbers with the units {@code s}, {@code m}, {@code h}, {@code d} and
     * {@code w}, such as {@code 6h}, {@code 90m} or {@code 1d12h}. Returns empty when the text is not one,
     * or is outside {@link #MIN_INTERVAL} to {@link #MAX_INTERVAL}.
     */
    public static Optional<Duration> parseDuration(String text) {
        if (text == null || !text.matches("([0-9]{1,6}[smhdw]){1,6}")) {
            return Optional.empty();
        }
        long seconds = 0;
        var matcher = java.util.regex.Pattern.compile("([0-9]{1,6})([smhdw])").matcher(text);
        while (matcher.find()) {
            long value = Long.parseLong(matcher.group(1));
            seconds += value * switch (matcher.group(2).charAt(0)) {
                case 's' -> 1L;
                case 'm' -> 60L;
                case 'h' -> 3600L;
                case 'd' -> 86400L;
                default -> 604800L;
            };
        }
        Duration duration = Duration.ofSeconds(seconds);
        return duration.compareTo(MIN_INTERVAL) < 0 || duration.compareTo(MAX_INTERVAL) > 0
                ? Optional.empty() : Optional.of(duration);
    }

    /** Number of the window that contains {@code now}; windows are numbered upward from some origin. */
    public long window(Instant now, ZoneId zone) {
        return switch (kind) {
            case FOREVER -> 0;
            case DAY -> LocalDate.ofInstant(now, zone).toEpochDay();
            // 1970-01-01 was a Thursday, so Monday-based weeks start 4 days before the epoch day 0
            case WEEK -> Math.floorDiv(LocalDate.ofInstant(now, zone).toEpochDay() + 3, 7);
            case INTERVAL -> Math.floorDiv(localSeconds(now, zone), seconds);
        };
    }

    /** The instant the window that contains {@code now} ends, or empty when it never ends. */
    public Optional<Instant> resetAt(Instant now, ZoneId zone) {
        return switch (kind) {
            case FOREVER -> Optional.empty();
            case DAY -> Optional.of(LocalDate.ofInstant(now, zone).plusDays(1).atStartOfDay(zone).toInstant());
            case WEEK -> {
                LocalDate date = LocalDate.ofInstant(now, zone);
                LocalDate monday = date.minusDays(date.getDayOfWeek().getValue() - 1L);
                yield Optional.of(monday.plusWeeks(1).atStartOfDay(zone).toInstant());
            }
            case INTERVAL -> {
                long end = (Math.floorDiv(localSeconds(now, zone), seconds) + 1) * seconds;
                Instant reset = LocalDateTime.ofEpochSecond(end, 0, ZoneOffset.UTC).atZone(zone).toInstant();
                // around a daylight saving change the local boundary can map to an earlier instant
                yield Optional.of(reset.isAfter(now) ? reset : now.plus(1, ChronoUnit.SECONDS));
            }
        };
    }

    private static long localSeconds(Instant now, ZoneId zone) {
        return now.getEpochSecond() + zone.getRules().getOffset(now).getTotalSeconds();
    }
}
