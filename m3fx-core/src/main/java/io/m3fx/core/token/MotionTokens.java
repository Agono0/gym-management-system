package io.m3fx.core.token;

import javafx.animation.Interpolator;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;

public final class MotionTokens {

    private MotionTokens() {}

    public static final int DURATION_SHORT_1 = 50;
    public static final int DURATION_SHORT_2 = 100;
    public static final int DURATION_SHORT_3 = 150;
    public static final int DURATION_SHORT_4 = 200;
    public static final int DURATION_MEDIUM_1 = 250;
    public static final int DURATION_MEDIUM_2 = 300;
    public static final int DURATION_MEDIUM_3 = 350;
    public static final int DURATION_MEDIUM_4 = 400;
    public static final int DURATION_LONG_1 = 450;
    public static final int DURATION_LONG_2 = 500;
    public static final int DURATION_LONG_3 = 550;
    public static final int DURATION_LONG_4 = 600;
    public static final int DURATION_EXTRA_LONG_1 = 700;
    public static final int DURATION_EXTRA_LONG_2 = 800;
    public static final int DURATION_EXTRA_LONG_3 = 900;
    public static final int DURATION_EXTRA_LONG_4 = 1000;

    public static Interpolator standard() {
        return Interpolator.SPLINE(0.2, 0, 0, 1);
    }

    public static Interpolator standardAccelerate() {
        return Interpolator.SPLINE(0.3, 0, 1, 1);
    }

    public static Interpolator standardDecelerate() {
        return Interpolator.SPLINE(0, 0, 0, 1);
    }

    public static Interpolator emphasized() {
        return Interpolator.SPLINE(0.2, 0, 0, 1);
    }

    public static Interpolator emphasizedAccelerate() {
        return Interpolator.SPLINE(0.3, 0, 0.8, 0.15);
    }

    public static Interpolator emphasizedDecelerate() {
        return Interpolator.SPLINE(0.05, 0.7, 0.1, 1);
    }

    @Deprecated
    public static Interpolator spring() {
        return SpringInterpolator.DEFAULT;
    }

    @Deprecated
    public static Interpolator bouncySpring() {
        return SpringInterpolator.BOUNCY;
    }

    @Deprecated
    public static Interpolator gentleSpring() {
        return SpringInterpolator.GENTLE;
    }

    public static Interpolator fluidSpring() {
        return SpringInterpolator.FLUID;
    }

    public record SpringToken(double stiffness, double dampingRatio) {

        public SpringInterpolator toInterpolator() {
            if (stiffness <= 0) {
                throw new IllegalArgumentException("Spring stiffness constant must be positive.");
            }
            return new SpringInterpolator(dampingRatio, Math.sqrt(stiffness));
        }
    }

    public static final SpringToken SPATIAL_EXPRESSIVE_DEFAULT = new SpringToken(380, 0.8);
    public static final SpringToken SPATIAL_EXPRESSIVE_BOUNCY = new SpringToken(500, 0.45);
    public static final SpringToken SPATIAL_EXPRESSIVE_FAST = new SpringToken(800, 0.6);
    public static final SpringToken SPATIAL_EXPRESSIVE_SLOW = new SpringToken(200, 0.8);

    public static final SpringToken SPATIAL_STANDARD_DEFAULT = new SpringToken(700, 0.9);
    public static final SpringToken SPATIAL_STANDARD_FAST = new SpringToken(1400, 0.9);
    public static final SpringToken SPATIAL_STANDARD_SLOW = new SpringToken(300, 0.9);

    public static final SpringToken EFFECTS_DEFAULT = new SpringToken(1600, 1.00);
    public static final SpringToken EFFECTS_FAST = new SpringToken(3800, 1.00);
    public static final SpringToken EFFECTS_SLOW = new SpringToken(800, 1.00);


    public static final int APPLE_SHEET_DURATION = 450;
    public static final int APPLE_TRANSITION_DURATION = 400;
    public static final int APPLE_GENTLE_DURATION = 350;
    public static final int APPLE_FADE_DURATION = 150;
    public static final int APPLE_SPLASH_DURATION = 600;

    @Deprecated
    public static Interpolator appleSheetEase() {
        return Interpolator.SPLINE(0.32, 0.72, 0, 1);
    }

    public static Interpolator appleGentleEase() {
        return Interpolator.SPLINE(0.25, 0.1, 0.25, 1);
    }

    public static Interpolator appleFadeEase() {
        return Interpolator.SPLINE(0.42, 0, 0.58, 1);
    }

    @Deprecated
    public static final SpringToken APPLE_SETTLE = new SpringToken(320, 0.88);
    @Deprecated
    public static final SpringToken APPLE_PLAYFUL = new SpringToken(380, 0.65);


    public static SpringToken chromeSettle() {
        return getMotionScheme() == MotionScheme.STANDARD
                ? SPATIAL_STANDARD_DEFAULT : SPATIAL_EXPRESSIVE_DEFAULT;
    }

    public static SpringToken chromePlayful() {
        return getMotionScheme() == MotionScheme.STANDARD
                ? SPATIAL_STANDARD_DEFAULT : SPATIAL_EXPRESSIVE_BOUNCY;
    }

    public static Interpolator containerEase() {
        return getMotionScheme() == MotionScheme.STANDARD
                ? standardDecelerate() : emphasizedDecelerate();
    }


    public static final int DURATION_REDUCED_FADE = 150;

    private static final ReadOnlyBooleanWrapper REDUCED_MOTION =
            new ReadOnlyBooleanWrapper(null, "reducedMotion", fromSystemProperty());

    public static ReadOnlyBooleanProperty reducedMotionProperty() {
        return REDUCED_MOTION.getReadOnlyProperty();
    }

    public static boolean isReducedMotion() {
        return REDUCED_MOTION.get();
    }

    public static void setReducedMotion(boolean reducedMotion) {
        REDUCED_MOTION.set(reducedMotion);
    }

    static boolean fromSystemProperty() {
        return Boolean.getBoolean("m3fx.reducedMotion");
    }


    private static final ReadOnlyObjectWrapper<MotionScheme> MOTION_SCHEME =
            new ReadOnlyObjectWrapper<>(null, "motionScheme", motionSchemeFromSystemProperty());

    public static MotionScheme getMotionScheme() {
        return MOTION_SCHEME.get();
    }

    public static ReadOnlyObjectProperty<MotionScheme> motionSchemeProperty() {
        return MOTION_SCHEME.getReadOnlyProperty();
    }

    public static void setMotionScheme(MotionScheme scheme) {
        if (scheme != null) {
            MOTION_SCHEME.set(scheme);
        }
    }

    static MotionScheme motionSchemeFromSystemProperty() {
        String value = System.getProperty("m3fx.motionScheme");
        return "standard".equalsIgnoreCase(value) ? MotionScheme.STANDARD : MotionScheme.EXPRESSIVE;
    }

    public enum MotionScheme {
        EXPRESSIVE,
        STANDARD
    }
}

