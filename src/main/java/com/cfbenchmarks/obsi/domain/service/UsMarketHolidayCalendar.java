package com.cfbenchmarks.obsi.domain.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.temporal.TemporalAdjusters;

public final class UsMarketHolidayCalendar {
    private UsMarketHolidayCalendar() {
    }

    /**
     * Checks NYSE-observed US market holidays in America/New_York local calendar dates.
     */
    public static boolean isUsMarketHoliday(LocalDate date) {
        int year = date.getYear();
        // Per NYSE Rule 7.2, a Saturday Jan 1 is not observed on the prior year's Dec 31.
        LocalDate nyd = LocalDate.of(year, Month.JANUARY, 1);
        LocalDate observedNyd = nyd.getDayOfWeek() == DayOfWeek.SUNDAY ? nyd.plusDays(1) : nyd;
        if (date.equals(observedNyd)) {
            return true;
        }
        if (year >= 1998 && date.equals(nthWeekdayOfMonth(year, Month.JANUARY, DayOfWeek.MONDAY, 3))) {
            return true;
        }
        if (date.equals(nthWeekdayOfMonth(year, Month.FEBRUARY, DayOfWeek.MONDAY, 3))) {
            return true;
        }
        if (date.equals(easterSunday(year).minusDays(2))) {
            return true;
        }
        if (date.equals(LocalDate.of(year, Month.MAY, 1).with(TemporalAdjusters.lastInMonth(DayOfWeek.MONDAY)))) {
            return true;
        }
        if (year >= 2022 && date.equals(observedFixedHoliday(year, Month.JUNE, 19))) {
            return true;
        }
        if (date.equals(observedFixedHoliday(year, Month.JULY, 4))) {
            return true;
        }
        if (date.equals(nthWeekdayOfMonth(year, Month.SEPTEMBER, DayOfWeek.MONDAY, 1))) {
            return true;
        }
        if (date.equals(nthWeekdayOfMonth(year, Month.NOVEMBER, DayOfWeek.THURSDAY, 4))) {
            return true;
        }
        return date.equals(observedFixedHoliday(year, Month.DECEMBER, 25));
    }

    private static LocalDate observedFixedHoliday(int year, Month month, int day) {
        LocalDate d = LocalDate.of(year, month, day);
        return switch (d.getDayOfWeek()) {
            case SATURDAY -> d.minusDays(1);
            case SUNDAY -> d.plusDays(1);
            default -> d;
        };
    }

    private static LocalDate nthWeekdayOfMonth(int year, Month month, DayOfWeek dayOfWeek, int ordinal) {
        return LocalDate.of(year, month, 1).with(TemporalAdjusters.dayOfWeekInMonth(ordinal, dayOfWeek));
    }

    // Anonymous Gregorian (Butcher's) algorithm for Easter Sunday.
    private static LocalDate easterSunday(int year) {
        int a = year % 19;
        int b = year / 100;
        int c = year % 100;
        int d = b / 4;
        int e = b % 4;
        int f = (b + 8) / 25;
        int g = (b - f + 1) / 3;
        int h = (19 * a + b - d - g + 15) % 30;
        int i = c / 4;
        int k = c % 4;
        int l = (32 + 2 * e + 2 * i - h - k) % 7;
        int m = (a + 11 * h + 22 * l) / 451;
        int month = (h + l - 7 * m + 114) / 31;
        int day = ((h + l - 7 * m + 114) % 31) + 1;
        return LocalDate.of(year, month, day);
    }
}
