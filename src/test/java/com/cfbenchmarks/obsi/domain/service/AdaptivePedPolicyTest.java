package com.cfbenchmarks.obsi.domain.service;

import com.cfbenchmarks.obsi.domain.model.CalculationFailureException;
import com.cfbenchmarks.obsi.domain.model.PriceLevel;
import com.cfbenchmarks.obsi.domain.model.SnapshotInput;
import com.cfbenchmarks.obsi.domain.model.ValidBook;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AdaptivePedPolicyTest {
    private final RegimeBasisPedPolicy policy = new RegimeBasisPedPolicy();

    @Test
    void detectsObservedUsMarketHolidays() {
        assertTrue(UsMarketHolidayCalendar.isUsMarketHoliday(LocalDate.of(2026, 4, 3)));   // Good Friday
        assertTrue(UsMarketHolidayCalendar.isUsMarketHoliday(LocalDate.of(2026, 6, 19)));  // Juneteenth
        assertTrue(UsMarketHolidayCalendar.isUsMarketHoliday(LocalDate.of(2026, 7, 3)));   // July 4 observed Fri
        assertTrue(UsMarketHolidayCalendar.isUsMarketHoliday(LocalDate.of(2026, 11, 26))); // Thanksgiving
        assertTrue(UsMarketHolidayCalendar.isUsMarketHoliday(LocalDate.of(2023, 1, 2)));   // 2023 NYD observed Mon
        assertFalse(UsMarketHolidayCalendar.isUsMarketHoliday(LocalDate.of(2027, 12, 31))); // Saturday 2028 NYD not observed on Dec 31 (NYSE Rule 7.2)
        assertFalse(UsMarketHolidayCalendar.isUsMarketHoliday(LocalDate.of(2026, 10, 27)));
    }

    @Test
    void selectsThresholdByWeekdayWeekendHolidayAndUnlockWindow() {
        // Tuesday non-holiday -> 3.0%
        assertEquals(new BigDecimal("3.0"), RegimeBasisPedPolicy.resolveThresholdPct(
                snapshot("2026-10-27T12:00:00Z", List.of())));
        // Saturday UTC -> 5.0%
        assertEquals(new BigDecimal("5.0"), RegimeBasisPedPolicy.resolveThresholdPct(
                snapshot("2026-10-31T12:00:00Z", List.of())));
        // Thanksgiving Thursday -> 5.0%
        assertEquals(new BigDecimal("5.0"), RegimeBasisPedPolicy.resolveThresholdPct(
                snapshot("2026-11-26T15:00:00Z", List.of())));
        // Unlock at 0h and 48h boundaries -> 1.5%, overrides weekend/holiday
        Instant unlock = Instant.parse("2026-11-26T15:00:00Z");
        assertEquals(new BigDecimal("1.5"), RegimeBasisPedPolicy.resolveThresholdPct(
                snapshot("2026-11-26T15:00:00Z", List.of(unlock))));
        assertEquals(new BigDecimal("1.5"), RegimeBasisPedPolicy.resolveThresholdPct(
                snapshot("2026-11-28T15:00:00Z", List.of(unlock))));
        // 48h + 1s on Monday -> back to 3.0%
        assertEquals(new BigDecimal("3.0"), RegimeBasisPedPolicy.resolveThresholdPct(
                snapshot("2026-11-30T15:00:01Z", List.of(Instant.parse("2026-11-28T15:00:00Z")))));
    }

    @Test
    void excludesStructuralPremiumFromPedWhilePreservingRawBooks() {
        Instant t = Instant.parse("2026-10-27T12:00:00Z");
        Instant unlock = Instant.parse("2026-10-27T00:00:00Z");
        SnapshotInput snap = snapshot("2026-10-27T12:00:00Z", List.of(unlock)); // active 1.5% limit

        ValidBook exA = book("ExA", "99.5", "100.5", "0");      // mid 100.0
        ValidBook exB = book("ExB", "99.5", "100.5", "0");      // mid 100.0
        ValidBook exC = book("ExC", "102.0", "103.0", "2.5");   // raw mid 102.5, adjusted 100.0 -> passes
        ValidBook exD = book("ExD", "101.5", "102.5", "0");     // mid 102.0 -> 2.0% > 1.5% -> excluded

        PedPolicy.PedEvaluation eval = policy.evaluate(snap, List.of(exA, exB, exC, exD));
        assertEquals(Set.of("ExD"), eval.excludedExchanges());
        assertEquals(List.of("ExA", "ExB", "ExC"), eval.survivingBooks().stream().map(ValidBook::exchange).toList());
        assertEquals(new BigDecimal("102.5"), eval.survivingBooks().get(2).midPrice());
    }

    @Test
    void rejectsInvalidStructuralPremium() {
        SnapshotInput snap = snapshot("2026-10-27T12:00:00Z", List.of());
        ValidBook bad = book("Bad", "99.5", "100.5", "-100");
        assertThrows(CalculationFailureException.class, () -> policy.evaluate(snap, List.of(bad)));
    }

    private static SnapshotInput snapshot(String iso, List<Instant> unlocks) {
        return new SnapshotInput(iso, Instant.parse(iso), List.of(), unlocks);
    }

    private static ValidBook book(String name, String bid, String ask, String premiumPct) {
        BigDecimal b = new BigDecimal(bid);
        BigDecimal a = new BigDecimal(ask);
        return new ValidBook(name, b, a, b.add(a).divide(BigDecimal.valueOf(2)), new BigDecimal(premiumPct),
                List.of(new PriceLevel(b, BigDecimal.ONE)),
                List.of(new PriceLevel(a, BigDecimal.ONE)));
    }
}
