package com.cfbenchmarks.obsi.domain.service;

import com.cfbenchmarks.obsi.domain.model.CalculationFailureException;
import com.cfbenchmarks.obsi.domain.model.SnapshotInput;
import com.cfbenchmarks.obsi.domain.model.ValidBook;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

public final class RegimeBasisPedPolicy implements PedPolicy {
    private static final BigDecimal UNLOCK_LIMIT_PCT = new BigDecimal("1.5");
    private static final BigDecimal WEEKDAY_LIMIT_PCT = new BigDecimal("3.0");
    private static final BigDecimal OFF_PEAK_LIMIT_PCT = new BigDecimal("5.0");
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final BigDecimal MIN_PREMIUM_EXCLUSIVE = BigDecimal.valueOf(-100);
    private static final ZoneId NEW_YORK = ZoneId.of("America/New_York");

    @Override
    public PedEvaluation evaluate(SnapshotInput snapshot, List<ValidBook> validBooks) {
        BigDecimal thresholdPct = resolveThresholdPct(snapshot);
        List<BigDecimal> effectiveMids = new ArrayList<>(validBooks.size());
        for (ValidBook book : validBooks) {
            BigDecimal premiumPct = book.structuralPremiumPct();
            if (premiumPct.compareTo(MIN_PREMIUM_EXCLUSIVE) <= 0) {
                throw new CalculationFailureException(
                        snapshot.rawCalculationTime(),
                        "Invalid structuralPremiumPct for exchange " + book.exchange() + ": must be > -100"
                );
            }
            if (premiumPct.signum() == 0) {
                effectiveMids.add(book.midPrice());
            } else {
                BigDecimal factor = BigDecimal.ONE.add(
                        premiumPct.divide(HUNDRED, BigDecimalMath.WORK_MC),
                        BigDecimalMath.WORK_MC
                );
                effectiveMids.add(book.midPrice().divide(factor, BigDecimalMath.WORK_MC));
            }
        }
        return BaselinePedPolicy.evaluateWithThreshold(validBooks, effectiveMids, thresholdPct);
    }

    public static BigDecimal resolveThresholdPct(SnapshotInput snapshot) {
        Instant calcTime = snapshot.calculationTime();
        for (Instant unlockStart : snapshot.unlockEvents()) {
            Instant unlockEnd = unlockStart.plus(48, ChronoUnit.HOURS);
            if (!calcTime.isBefore(unlockStart) && !calcTime.isAfter(unlockEnd)) {
                return UNLOCK_LIMIT_PCT;
            }
        }

        DayOfWeek utcDay = calcTime.atZone(ZoneOffset.UTC).getDayOfWeek();
        if (utcDay == DayOfWeek.SATURDAY || utcDay == DayOfWeek.SUNDAY) {
            return OFF_PEAK_LIMIT_PCT;
        }
        LocalDate nyDate = calcTime.atZone(NEW_YORK).toLocalDate();
        if (UsMarketHolidayCalendar.isUsMarketHoliday(nyDate)) {
            return OFF_PEAK_LIMIT_PCT;
        }
        return WEEKDAY_LIMIT_PCT;
    }
}
