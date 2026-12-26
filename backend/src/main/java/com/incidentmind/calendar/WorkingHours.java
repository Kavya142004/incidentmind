package com.incidentmind.calendar;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Set;

/** Calculates with the time in which people work: Monday to Friday, not at night, not on holidays. */
public record WorkingHours(ZoneId zone, LocalTime start, LocalTime end, Set<LocalDate> holidays) {

    private static final int MOST_DAYS = 3660; // stops the loops, also with a strange list of holidays

    private boolean isWorkday(LocalDate day) {
        return day.getDayOfWeek() != DayOfWeek.SATURDAY && day.getDayOfWeek() != DayOfWeek.SUNDAY
                && !holidays.contains(day);
    }

    /** Friday 17:00 plus two hours is Monday 10:00, when people work from 9 to 18. */
    public Instant add(Instant from, Duration time) {
        ZonedDateTime now = from.atZone(zone);
        Duration left = time;
        for (int i = 0; i < MOST_DAYS; i++) {
            LocalDate day = now.toLocalDate();
            if (isWorkday(day)) {
                ZonedDateTime begin = later(now, day.atTime(start).atZone(zone));
                Duration today = Duration.between(begin, day.atTime(end).atZone(zone));
                if (today.compareTo(left) >= 0) {
                    return begin.plus(left).toInstant();
                }
                left = today.isNegative() ? left : left.minus(today);
            }
            now = day.plusDays(1).atStartOfDay(zone);
        }
        throw new IllegalStateException("No working day found");
    }

    /** How much working time is between two moments? */
    public Duration between(Instant from, Instant to) {
        Duration sum = Duration.ZERO;
        ZonedDateTime last = to.atZone(zone);
        LocalDate day = from.atZone(zone).toLocalDate();
        for (int i = 0; i < MOST_DAYS && !day.isAfter(last.toLocalDate()); i++, day = day.plusDays(1)) {
            if (isWorkday(day)) {
                ZonedDateTime begin = later(from.atZone(zone), day.atTime(start).atZone(zone));
                ZonedDateTime finish = day.atTime(end).atZone(zone);
                Duration today = Duration.between(begin, finish.isBefore(last) ? finish : last);
                sum = today.isNegative() ? sum : sum.plus(today);
            }
        }
        return sum;
    }

    private static ZonedDateTime later(ZonedDateTime a, ZonedDateTime b) {
        return a.isAfter(b) ? a : b;
    }
}
