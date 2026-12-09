package io.m3fx.core.token;

import javafx.animation.Interpolator;

public class SpringInterpolator extends Interpolator {

    @Deprecated
    public static final SpringInterpolator DEFAULT = new SpringInterpolator(0.70, 7.5);

    @Deprecated
    public static final SpringInterpolator BOUNCY = new SpringInterpolator(0.50, 9.0);

    @Deprecated
    public static final SpringInterpolator GENTLE = new SpringInterpolator(1.00, 8.0);

    public static final SpringInterpolator FLUID = new SpringInterpolator(0.82, 6.0);

    private final double dampingRatio;
    private final double naturalFrequency;
    private final double rawZero;
    private final double rawOne;

    public SpringInterpolator(double dampingRatio, double naturalFrequency) {
        if (dampingRatio <= 0 || naturalFrequency <= 0) {
            throw new IllegalArgumentException("Damping ratio and frequency must be positive");
        }
        this.dampingRatio = dampingRatio;
        this.naturalFrequency = naturalFrequency;
        this.rawZero = calculateRaw(0.0);
        this.rawOne = calculateRaw(1.0);
    }

    private double calculateRaw(double t) {
        if (t <= 0.0) {
            return 0.0;
        }
        if (dampingRatio >= 1.0) {
            return 1.0 - (1.0 + naturalFrequency * t) * Math.exp(-naturalFrequency * t);
        } else {
            double dampedFreq = naturalFrequency * Math.sqrt(1.0 - dampingRatio * dampingRatio);
            double decay = Math.exp(-dampingRatio * naturalFrequency * t);
            double envelope = Math.cos(dampedFreq * t) + (dampingRatio * naturalFrequency / dampedFreq) * Math.sin(dampedFreq * t);
            return 1.0 - decay * envelope;
        }
    }

    @Override
    protected double curve(double t) {
        if (t <= 0.0) {
            return 0.0;
        }
        if (t >= 1.0) {
            return 1.0;
        }
        double raw = calculateRaw(t);
        return (raw - rawZero) / (rawOne - rawZero);
    }

    public double getDampingRatio() {
        return dampingRatio;
    }

    public double getNaturalFrequency() {
        return naturalFrequency;
    }
}
