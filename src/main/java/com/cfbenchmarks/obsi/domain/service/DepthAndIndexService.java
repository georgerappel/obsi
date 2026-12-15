package com.cfbenchmarks.obsi.domain.service;

import com.cfbenchmarks.obsi.domain.model.CalculationFailureException;
import com.cfbenchmarks.obsi.domain.model.ConsolidatedBook;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

public final class DepthAndIndexService {
    private static final BigDecimal SPACING = BigDecimal.ONE;
    private static final BigDecimal ONE_PLUS_CUTOFF = new BigDecimal("1.005");
    private static final BigDecimal TWO = BigDecimal.valueOf(2);
    private static final BigDecimal DECAY_SCALE = new BigDecimal("0.3");
    private static final BigDecimal TINY_ONE_MINUS_R = new BigDecimal("1e-24");

    public record IndexComputation(BigDecimal indexValue, BigDecimal utilizedDepth) {
    }

    private record Plateau(
            BigInteger startIdx,
            BigInteger endIdx,
            BigDecimal midPrice,
            boolean withinCutoff
    ) {
    }

    public IndexComputation calculate(String calculationTime, ConsolidatedBook book) {
        List<Plateau> plateaus = buildPlateaus(book);
        int crossingIdx = findMaxCrossingPlateauIndex(plateaus);
        if (crossingIdx < 0) {
            throw new CalculationFailureException(
                    calculationTime,
                    "No utilized depth satisfies the mid-spread cutoff crossing condition"
            );
        }

        BigInteger vTCount = plateaus.get(crossingIdx).endIdx();
        BigDecimal utilizedDepth = new BigDecimal(vTCount).multiply(SPACING);
        MathContext mc = MathContext.DECIMAL128;

        // lambda = 1 / (0.3 * v_T); step = lambda * s (s = 1).
        BigDecimal lambda = BigDecimal.ONE.divide(DECAY_SCALE.multiply(utilizedDepth), mc);
        BigDecimal step = lambda.multiply(SPACING, BigDecimalMath.WORK_MC);
        BigDecimal r = BigDecimalMath.exp(step.negate(), BigDecimalMath.WORK_MC);
        BigDecimal oneMinusR = BigDecimal.ONE.subtract(r, BigDecimalMath.WORK_MC);

        BigDecimal totalWeight = BigDecimal.ZERO;
        BigDecimal weightedMidSum = BigDecimal.ZERO;

        for (int i = 0; i <= crossingIdx; i++) {
            Plateau p = plateaus.get(i);
            BigDecimal segmentWeight = geometricWeightSum(p.startIdx(), p.endIdx(), r, oneMinusR, step);
            totalWeight = totalWeight.add(segmentWeight, BigDecimalMath.WORK_MC);
            weightedMidSum = weightedMidSum.add(p.midPrice().multiply(segmentWeight, BigDecimalMath.WORK_MC), BigDecimalMath.WORK_MC);
        }

        BigDecimal rawIndex = weightedMidSum.divide(totalWeight, mc);
        BigDecimal roundedIndex = rawIndex.setScale(2, RoundingMode.HALF_UP);
        return new IndexComputation(roundedIndex, utilizedDepth);
    }

    private static List<Plateau> buildPlateaus(ConsolidatedBook book) {
        BigDecimal[] bidPrices = book.bidPrices();
        BigDecimal[] bidSizes = book.bidSizes();
        BigDecimal[] askPrices = book.askPrices();
        BigDecimal[] askSizes = book.askSizes();

        List<Plateau> plateaus = new ArrayList<>();
        int ai = 0;
        int bi = 0;
        BigDecimal nextAskCum = askSizes[0];
        BigDecimal nextBidCum = bidSizes[0];
        BigInteger lastEndIdx = BigInteger.ZERO;

        while (ai < askPrices.length && bi < bidPrices.length) {
            BigDecimal ap = askPrices[ai];
            BigDecimal bp = bidPrices[bi];
            BigDecimal upper = nextAskCum.min(nextBidCum);

            BigInteger endIdx = upper.divideToIntegralValue(SPACING).toBigInteger();
            BigInteger startIdx = lastEndIdx.add(BigInteger.ONE);
            if (endIdx.compareTo(startIdx) >= 0) {
                BigDecimal midPrice = ap.add(bp).divide(TWO);
                // askPV / midPV - 1 <= 0.005  <=>  2 * askPV <= 1.005 * (askPV + bidPV)
                boolean withinCutoff = TWO.multiply(ap).compareTo(ONE_PLUS_CUTOFF.multiply(ap.add(bp))) <= 0;
                plateaus.add(new Plateau(startIdx, endIdx, midPrice, withinCutoff));
                lastEndIdx = endIdx;
            }

            boolean advanceAsk = nextAskCum.compareTo(upper) == 0;
            boolean advanceBid = nextBidCum.compareTo(upper) == 0;
            if (advanceAsk) {
                ai++;
                if (ai < askPrices.length) {
                    nextAskCum = nextAskCum.add(askSizes[ai]);
                }
            }
            if (advanceBid) {
                bi++;
                if (bi < bidPrices.length) {
                    nextBidCum = nextBidCum.add(bidSizes[bi]);
                }
            }
        }
        return plateaus;
    }

    private static int findMaxCrossingPlateauIndex(List<Plateau> plateaus) {
        int lastMatch = -1;
        for (int i = 0; i < plateaus.size() - 1; i++) {
            if (plateaus.get(i).withinCutoff() && !plateaus.get(i + 1).withinCutoff()) {
                lastMatch = i;
            }
        }
        return lastMatch;
    }

    private static BigDecimal geometricWeightSum(
            BigInteger startIdx,
            BigInteger endIdx,
            BigDecimal r,
            BigDecimal oneMinusR,
            BigDecimal step
    ) {
        BigInteger count = endIdx.subtract(startIdx).add(BigInteger.ONE);
        BigDecimal rStart = BigDecimalMath.pow(r, startIdx, BigDecimalMath.WORK_MC);
        if (count.equals(BigInteger.ONE)) {
            return rStart;
        }
        if (oneMinusR.compareTo(TINY_ONE_MINUS_R) < 0) {
            BigDecimal countDec = new BigDecimal(count);
            BigDecimal linearCorrection = BigDecimal.ONE.subtract(
                    countDec.subtract(BigDecimal.ONE).multiply(step, BigDecimalMath.WORK_MC)
                            .divide(TWO, BigDecimalMath.WORK_MC),
                    BigDecimalMath.WORK_MC
            );
            return rStart.multiply(countDec, BigDecimalMath.WORK_MC).multiply(linearCorrection, BigDecimalMath.WORK_MC);
        }
        BigDecimal rCount = BigDecimalMath.pow(r, count, BigDecimalMath.WORK_MC);
        BigDecimal numerator = BigDecimal.ONE.subtract(rCount, BigDecimalMath.WORK_MC);
        return rStart.multiply(numerator, BigDecimalMath.WORK_MC).divide(oneMinusR, BigDecimalMath.WORK_MC);
    }
}
