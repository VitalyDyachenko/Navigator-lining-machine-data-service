package ru.ccfit.nsu.navigator.analystservice.analyzer;

import java.util.Arrays;

public final class ChannelAligner {

    private ChannelAligner() {
    }

    public static double[] align(
            double[] project,
            int projectStepSizeMm,
            int fragmentStepSizeMm,
            int startPosStepTenths,
            int fragmentStepCount
    ) {

        if (projectStepSizeMm <= 0 || projectStepSizeMm != fragmentStepSizeMm) {
            throw new IllegalArgumentException("Incompatible step sizes");
        }

        if (startPosStepTenths < 0 || fragmentStepCount <= 0) {
            throw new IllegalArgumentException("Invalid fragment position or length");
        }

        long startIndex = (startPosStepTenths + 5L) / 10;
        long endExclusive = startIndex + fragmentStepCount;

        if (endExclusive > project.length) {
            throw new IllegalArgumentException("Fragment is outside the project range");
        }

        return Arrays.copyOfRange(project, (int) startIndex, (int) endExclusive);
    }
}