package com.cfbenchmarks.obsi.domain.model;

public class CalculationFailureException extends RuntimeException {
    private final String calculationTime;

    public CalculationFailureException(String calculationTime, String reason) {
        super(reason);
        this.calculationTime = calculationTime;
    }

    public String calculationTime() {
        return calculationTime;
    }
}
