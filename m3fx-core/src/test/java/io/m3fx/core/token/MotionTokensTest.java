package io.m3fx.core.token;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.m3fx.core.token.MotionTokens.MotionScheme;
import javafx.animation.Interpolator;
import org.junit.jupiter.api.Test;

class MotionTokensTest {

    @Test
    void durationTokensMatchSpecSteps() {
        assertEquals(50, MotionTokens.DURATION_SHORT_1);
        assertEquals(100, MotionTokens.DURATION_SHORT_2);
        assertEquals(150, MotionTokens.DURATION_SHORT_3);
        assertEquals(200, MotionTokens.DURATION_SHORT_4);
        assertEquals(250, MotionTokens.DURATION_MEDIUM_1);
        assertEquals(300, MotionTokens.DURATION_MEDIUM_2);
        assertEquals(350, MotionTokens.DURATION_MEDIUM_3);
        assertEquals(400, MotionTokens.DURATION_MEDIUM_4);
        assertEquals(450, MotionTokens.DURATION_LONG_1);
        assertEquals(500, MotionTokens.DURATION_LONG_2);
        assertEquals(550, MotionTokens.DURATION_LONG_3);
        assertEquals(600, MotionTokens.DURATION_LONG_4);
        assertEquals(700, MotionTokens.DURATION_EXTRA_LONG_1);
        assertEquals(800, MotionTokens.DURATION_EXTRA_LONG_2);
        assertEquals(900, MotionTokens.DURATION_EXTRA_LONG_3);
        assertEquals(1000, MotionTokens.DURATION_EXTRA_LONG_4);
    }

    @Test
    void appleSplashDurationTokenValue() {
        assertEquals(600, MotionTokens.APPLE_SPLASH_DURATION);
    }

    @Test
    void motionSchemeSystemPropertyAndDefaults() {
        try {
            System.clearProperty("m3fx.motionScheme");
            assertEquals(MotionScheme.EXPRESSIVE, MotionTokens.motionSchemeFromSystemProperty());
            System.setProperty("m3fx.motionScheme", "standard");
            assertEquals(MotionScheme.STANDARD, MotionTokens.motionSchemeFromSystemProperty());
            System.setProperty("m3fx.motionScheme", "STANDARD");
            assertEquals(MotionScheme.STANDARD, MotionTokens.motionSchemeFromSystemProperty(),
                    "case-insensitive");
            System.setProperty("m3fx.motionScheme", "garbage");
            assertEquals(MotionScheme.EXPRESSIVE, MotionTokens.motionSchemeFromSystemProperty(),
                    "invalid values keep the expressive default");
            MotionTokens.setMotionScheme(null);
            assertEquals(MotionScheme.EXPRESSIVE, MotionTokens.getMotionScheme());
        } finally {
            System.clearProperty("m3fx.motionScheme");
            MotionTokens.setMotionScheme(MotionScheme.EXPRESSIVE);
        }
    }

    @Test
    void standardAndEmphasizedUseCubicBezier02001() {
        assertEquals(0.5, MotionTokens.standard().interpolate(0.0, 1.0, 0.2), 0.02);
        assertEquals(
                MotionTokens.standard().interpolate(0.0, 1.0, 0.2),
                MotionTokens.emphasized().interpolate(0.0, 1.0, 0.2),
                0.001,
                "the token pipeline defines emphasized as the same curve as standard");
    }

    @Test
    void accelerateAndDecelerateDifferFromStandard() {
        assertTrue(
                MotionTokens.standardAccelerate().interpolate(0.0, 1.0, 0.2) < 0.3,
                "standard-accelerate should lag well behind standard at 0.2");
        assertTrue(
                MotionTokens.standardDecelerate().interpolate(0.0, 1.0, 0.2) > 0.55,
                "standard-decelerate should run well ahead of standard at 0.2");
        assertTrue(
                MotionTokens.emphasizedAccelerate().interpolate(0.0, 1.0, 0.2) < 0.3,
                "emphasized-accelerate should lag well behind standard at 0.2");
        assertTrue(
                MotionTokens.emphasizedDecelerate().interpolate(0.0, 1.0, 0.2) > 0.55,
                "emphasized-decelerate should run well ahead of standard at 0.2");
    }
}
