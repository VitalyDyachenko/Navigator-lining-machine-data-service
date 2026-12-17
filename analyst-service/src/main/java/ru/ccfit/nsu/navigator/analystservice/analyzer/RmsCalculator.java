package ru.ccfit.nsu.navigator.analystservice.analyzer;


public final class RmsCalculator {

    private RmsCalculator() {
    }

    public static double calculate(double[] expected, double[] actual) {
        if (expected == null || actual == null
                || expected.length == 0 || expected.length != actual.length) {
            throw new IllegalArgumentException("Vectors must have equal non-zero lengths");
        }

        double sumSquaredErrors = 0.0;

        for (int i = 0; i < expected.length; i++) {
            double error = actual[i] - expected[i];

            if (!Double.isFinite(error)) {
                throw new IllegalArgumentException("Invalid value at index " + i);
            }

            sumSquaredErrors += error * error;
        }

        double rms = Math.sqrt(sumSquaredErrors / expected.length);

        if (!Double.isFinite(rms)) {
            throw new IllegalArgumentException("RMS is not finite");
        }

        return rms;
    }
}