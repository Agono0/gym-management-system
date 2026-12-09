package io.m3fx.controls.internal;

import io.m3fx.controls.common.SpringParams;
import io.m3fx.core.token.MotionTokens;
import io.m3fx.core.token.MotionTokens.MotionScheme;
import io.m3fx.core.token.MotionTokens.SpringToken;
import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.beans.property.DoubleProperty;
import javafx.scene.Node;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

public final class SpringAnimation {

    public static final SpringParams DEFAULT =
            new SpringParams(MotionTokens.SPATIAL_EXPRESSIVE_DEFAULT.stiffness(),
                    MotionTokens.SPATIAL_EXPRESSIVE_DEFAULT.dampingRatio());

    public static final SpringParams GENTLE =
            new SpringParams(MotionTokens.EFFECTS_DEFAULT.stiffness(),
                    MotionTokens.EFFECTS_DEFAULT.dampingRatio());

    public static final SpringParams BOUNCY =
            new SpringParams(MotionTokens.SPATIAL_EXPRESSIVE_BOUNCY.stiffness(),
                    MotionTokens.SPATIAL_EXPRESSIVE_BOUNCY.dampingRatio());

    public static final SpringParams FAST =
            new SpringParams(MotionTokens.SPATIAL_EXPRESSIVE_FAST.stiffness(),
                    MotionTokens.SPATIAL_EXPRESSIVE_FAST.dampingRatio());

    public static final SpringParams SLOW =
            new SpringParams(MotionTokens.SPATIAL_EXPRESSIVE_SLOW.stiffness(),
                    MotionTokens.SPATIAL_EXPRESSIVE_SLOW.dampingRatio());

    static final SpringParams STANDARD_DEFAULT =
            SpringParams.fromToken(MotionTokens.SPATIAL_STANDARD_DEFAULT);
    static final SpringParams STANDARD_FAST =
            SpringParams.fromToken(MotionTokens.SPATIAL_STANDARD_FAST);
    static final SpringParams STANDARD_SLOW =
            SpringParams.fromToken(MotionTokens.SPATIAL_STANDARD_SLOW);

    @Deprecated
    @SuppressWarnings("deprecation")
    public static final SpringParams APPLE_SETTLE = SpringParams.fromToken(MotionTokens.APPLE_SETTLE);

    @Deprecated
    @SuppressWarnings("deprecation")
    public static final SpringParams APPLE_PLAYFUL = SpringParams.fromToken(MotionTokens.APPLE_PLAYFUL);

    private record ActiveSpring(AnimationTimer timer, double target, Runnable onFinished) {}

    private static final Map<DoubleProperty, ActiveSpring> ACTIVE = new WeakHashMap<>();
    private static final Map<DoubleProperty, Double> VELOCITIES = new WeakHashMap<>();

    static {
        MotionTokens.reducedMotionProperty().addListener((obs, was, reduced) -> {
            if (reduced) {
                for (Map.Entry<DoubleProperty, ActiveSpring> entry :
                        List.copyOf(ACTIVE.entrySet())) {
                    ActiveSpring active = entry.getValue();
                    ACTIVE.remove(entry.getKey());
                    VELOCITIES.remove(entry.getKey());
                    active.timer().stop();
                    entry.getKey().set(active.target());
                    if (active.onFinished() != null) {
                        active.onFinished().run();
                    }
                }
            }
        });
    }

    private SpringAnimation() {}

    public static double[] step(
            double x, double v, double target, double stiffness, double dampingRatio, double dt) {
        double damping = 2 * dampingRatio * Math.sqrt(stiffness);
        double accel = -stiffness * (x - target) - damping * v;
        double newV = v + accel * dt;
        double newX = x + newV * dt;
        return new double[] {newX, newV};
    }

    static final double MAX_SUBSTEP = 1.0 / 240.0;

    public static double[] advance(
            double x, double v, double target, double stiffness, double dampingRatio, double dt) {
        int n = Math.max(1, (int) Math.ceil(dt / MAX_SUBSTEP));
        double h = dt / n;
        double[] s = {x, v};
        for (int i = 0; i < n; i++) {
            s = step(s[0], s[1], target, stiffness, dampingRatio, h);
        }
        return s;
    }

    public static void animate(
            DoubleProperty property, double toValue, SpringParams params, Runnable onFinished) {
        animate(property, toValue, params, Double.NaN, onFinished);
    }

    public static void animate(
            DoubleProperty property,
            double toValue,
            SpringParams params,
            double initialVelocity,
            Runnable onFinished) {
        requireFxThread("animate");
        SpringParams p = resolveForScheme(params == null ? DEFAULT : params);
        if (MotionTokens.isReducedMotion()
                || p.stiffness() <= 0
                || !Double.isFinite(p.stiffness())
                || !Double.isFinite(p.dampingRatio())
                || !Double.isFinite(toValue)
                || !Double.isFinite(property.get())) {
            stop(property);
            if (Double.isFinite(toValue)) {
                property.set(toValue);
            }
            if (onFinished != null) {
                onFinished.run();
            }
            return;
        }
        ActiveSpring previous = ACTIVE.remove(property);
        if (previous != null) {
            previous.timer().stop();
        }

        double startV = Double.isFinite(initialVelocity)
                ? initialVelocity
                : VELOCITIES.getOrDefault(property, 0.0);
        double epsilon = Math.max(1e-4, Math.abs(toValue) * 5e-4);

        AnimationTimer timer =
                new AnimationTimer() {
                    private long last = -1;
                    private double x = property.get();
                    private double v = startV;

                    @Override
                    public void handle(long now) {
                        if (last < 0) {
                            last = now;
                            return;
                        }
                        double dt = Math.min((now - last) / 1_000_000_000.0, 1 / 30.0);
                        last = now;
                        double[] state = advance(x, v, toValue, p.stiffness(), p.dampingRatio(), dt);
                        x = state[0];
                        v = state[1];
                        VELOCITIES.put(property, v);

                        if (Math.abs(x - toValue) < epsilon && Math.abs(v) < epsilon * 60) {
                            property.set(toValue);
                            stop();
                            ACTIVE.remove(property);
                            VELOCITIES.remove(property);
                            if (onFinished != null) {
                                onFinished.run();
                            }
                            return;
                        }
                        property.set(x);
                    }
                };
        ACTIVE.put(property, new ActiveSpring(timer, toValue, onFinished));
        timer.start();
    }

    static SpringParams resolveForScheme(SpringParams params) {
        if (MotionTokens.getMotionScheme() == MotionScheme.STANDARD) {
            if (params == DEFAULT || params == BOUNCY) {
                return STANDARD_DEFAULT;
            }
            if (params == FAST) {
                return STANDARD_FAST;
            }
            if (params == SLOW) {
                return STANDARD_SLOW;
            }
        }
        return params;
    }

    static boolean isAnimating(DoubleProperty property) {
        return ACTIVE.containsKey(property);
    }

    public static void animate(
            DoubleProperty property, double toValue, SpringToken token, Runnable onFinished) {
        animate(property, toValue, SpringParams.fromToken(token), onFinished);
    }

    public static void animate(DoubleProperty property, double toValue) {
        animate(property, toValue, DEFAULT, null);
    }

    public static void animateScale(Node node, double targetScale, SpringParams params) {
        animate(node.scaleXProperty(), targetScale, params, null);
        animate(node.scaleYProperty(), targetScale, params, null);
    }

    public static void animateTranslation(Node node, double targetX, double targetY, SpringParams params) {
        animate(node.translateXProperty(), targetX, params, null);
        animate(node.translateYProperty(), targetY, params, null);
    }

    public static void stopTransforms(Node node) {
        stop(node.translateXProperty());
        stop(node.translateYProperty());
        stop(node.scaleXProperty());
        stop(node.scaleYProperty());
    }

    public static void stop(DoubleProperty property) {
        requireFxThread("stop");
        ActiveSpring active = ACTIVE.remove(property);
        if (active != null) {
            active.timer().stop();
        }
        VELOCITIES.remove(property);
    }

    private static void requireFxThread(String operation) {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException(
                    "SpringAnimation." + operation
                    + " must be called on the JavaFX Application Thread");
        }
    }
}
