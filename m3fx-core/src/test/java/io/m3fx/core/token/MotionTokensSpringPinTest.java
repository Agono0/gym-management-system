package io.m3fx.core.token;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.m3fx.core.token.MotionTokens.SpringToken;
import org.junit.jupiter.api.Test;

/**
 * Pins every spring token to the value in the Material 3 token source, so a tuning change cannot
 * drift silently away from the spec.
 *
 * <p>Source: {@code androidx.compose.material3.tokens.StandardMotionTokens} and
 * {@code ExpressiveMotionTokens}, generated token files at VERSION 41.1.19 (androidx-main,
 * {@code compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/}).
 * Each constant there is a {@code Spring*Spatial|Effects}{@code Stiffness|Damping} pair; the
 * assertions below restate those numbers in the same order the tokens file lists them.
 */
class MotionTokensSpringPinTest {

    private static void assertToken(SpringToken token, double stiffness, double dampingRatio, String name) {
        assertEquals(stiffness, token.stiffness(), 0.0001, name + " stiffness");
        assertEquals(dampingRatio, token.dampingRatio(), 0.0001, name + " damping ratio");
    }

    @Test
    void expressiveSpatialTokensMatchTheSource() {
        // ExpressiveMotionTokens: SpringDefaultSpatial 380/0.8, Fast 800/0.6, Slow 200/0.8
        assertToken(MotionTokens.SPATIAL_EXPRESSIVE_DEFAULT, 380, 0.8, "expressive default spatial");
        assertToken(MotionTokens.SPATIAL_EXPRESSIVE_FAST, 800, 0.6, "expressive fast spatial");
        assertToken(MotionTokens.SPATIAL_EXPRESSIVE_SLOW, 200, 0.8, "expressive slow spatial");
    }

    @Test
    void standardSpatialTokensMatchTheSource() {
        // StandardMotionTokens: SpringDefaultSpatial 700/0.9, Fast 1400/0.9, Slow 300/0.9
        assertToken(MotionTokens.SPATIAL_STANDARD_DEFAULT, 700, 0.9, "standard default spatial");
        assertToken(MotionTokens.SPATIAL_STANDARD_FAST, 1400, 0.9, "standard fast spatial");
        assertToken(MotionTokens.SPATIAL_STANDARD_SLOW, 300, 0.9, "standard slow spatial");
    }

    @Test
    void effectsTokensMatchTheSourceInBothSchemes() {
        // Both token files: SpringDefaultEffects 1600/1.0, Fast 3800/1.0, Slow 800/1.0
        assertToken(MotionTokens.EFFECTS_DEFAULT, 1600, 1.0, "default effects");
        assertToken(MotionTokens.EFFECTS_FAST, 3800, 1.0, "fast effects");
        assertToken(MotionTokens.EFFECTS_SLOW, 800, 1.0, "slow effects");
    }

    @Test
    void durationTokensMatchTheSource() {
        // MotionTokens.kt: DurationShort1..4 50/100/150/200, Medium1..4 250/300/350/400,
        // Long1..4 450/500/550/600, ExtraLong1..4 700/800/900/1000.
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
    void bouncyPresetIsAnExtensionNotAToken() {
        // SPATIAL_EXPRESSIVE_BOUNCY has no counterpart in the token files: it is this library's
        // extra, more playful preset. Pinned here so it stays a deliberate extension.
        assertToken(MotionTokens.SPATIAL_EXPRESSIVE_BOUNCY, 500, 0.45, "bouncy extension");
    }
}
