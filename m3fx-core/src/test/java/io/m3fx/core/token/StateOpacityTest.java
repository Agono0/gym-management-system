package io.m3fx.core.token;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class StateOpacityTest {

    @Test
    void stateLayerOpacitiesMatchTheVTokens() {
        assertEquals(0.08, StateOpacity.HOVER);
        assertEquals(0.10, StateOpacity.FOCUS);
        assertEquals(0.10, StateOpacity.PRESSED);
        assertEquals(0.16, StateOpacity.DRAGGED);
    }

    @Test
    void disabledOpacitiesMatchTheComponentTokens() {
        assertEquals(0.12, StateOpacity.DISABLED_CONTAINER);
        assertEquals(0.38, StateOpacity.DISABLED_CONTENT);
    }

    @Test
    void scrimMatchesTheM3ScrimToken() {
        assertEquals(0.32, StateOpacity.SCRIM);
    }

    @Test
    void opacitiesAreValidAlphas() {
        double[] values = {
            StateOpacity.HOVER, StateOpacity.FOCUS, StateOpacity.PRESSED, StateOpacity.DRAGGED,
            StateOpacity.DISABLED_CONTAINER, StateOpacity.DISABLED_CONTENT, StateOpacity.SCRIM
        };
        for (double value : values) {
            assertTrue(value > 0 && value <= 1.0, "opacity " + value + " outside (0, 1]");
        }
    }
}
