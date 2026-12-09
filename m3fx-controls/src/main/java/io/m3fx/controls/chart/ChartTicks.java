package io.m3fx.controls.chart;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class ChartTicks {

    private static final int MAX_TICKS = 24;

    private static final int LABEL_SCALE = 10;

    private ChartTicks() {}

    public static double niceStep(double rawStep) {
        if (!Double.isFinite(rawStep) || rawStep <= 0) {
            return 1.0;
        }
        int exponent = (int) Math.floor(Math.log10(rawStep));
        double mantissa = rawStep / Math.pow(10.0, exponent);
        double[] candidates = {1.0, 2.0, 2.5, 5.0, 10.0};
        double best = candidates[0];
        double bestDistance = Double.MAX_VALUE;
        for (double candidate : candidates) {
            double distance = Math.abs(candidate - mantissa);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = candidate;
            }
        }
        return best * Math.pow(10.0, exponent);
    }

    public static double[] compute(double min, double max, int targetDivisions) {
        if (!Double.isFinite(min) || !Double.isFinite(max) || !(max > min)) {
            return new double[] {0.0, 1.0};
        }
        int divisions = Math.max(1, targetDivisions);
        double step = niceStep((max - min) / divisions);
        double first = Math.floor(min / step) * step;
        int count = (int) Math.round((Math.ceil(max / step) * step - first) / step);
        if (count < 1) {
            count = 1;
        } else if (count > MAX_TICKS - 1) {
            count = MAX_TICKS - 1;
        }
        double[] ticks = new double[count + 1];
        for (int i = 0; i <= count; i++) {
            ticks[i] = first + i * step;
        }
        if (ticks[count] < max) {
            ticks[count] = first + (count + 1) * step;
        }
        return ticks;
    }

    public static String label(double value) {
        if (Double.isFinite(value) && value == Math.rint(value) && Math.abs(value) < 1e15) {
            return String.valueOf((long) value);
        }
        return new BigDecimal(value)
                .setScale(LABEL_SCALE, RoundingMode.HALF_UP)
                .stripTrailingZeros()
                .toPlainString();
    }
}
