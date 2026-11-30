package io.m3fx.controls.common;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Fallback and translator contract of the shared control-copy hook. */
class M3ControlTextTest {

    @AfterEach
    void clearTranslator() {
        M3ControlText.setTranslator(null);
    }

    @Test
    void fallsBackToEnglishPatternWithoutTranslator() {
        assertEquals("Step 2: Payment, error",
                M3ControlText.text("control.stepper.step.error",
                        "Step {0}: {1}, error", "2", "Payment"));
        assertEquals("plain", M3ControlText.text("some.key", "plain"));
    }

    @Test
    void translatorWinsAndReceivesPreformattedArgs() {
        String[] seenKey = new String[1];
        Object[][] seenArgs = new Object[1][];
        M3ControlText.setTranslator((key, args) -> {
            seenKey[0] = key;
            seenArgs[0] = args;
            return "translated";
        });
        assertEquals("translated",
                M3ControlText.text("control.stepper.step.error",
                        "Step {0}: {1}, error", "2", "Payment"));
        assertEquals("control.stepper.step.error", seenKey[0]);
        assertEquals("2", seenArgs[0][0]);
        assertEquals("Payment", seenArgs[0][1]);
    }

    @Test
    void nullFromTranslatorFallsBack() {
        M3ControlText.setTranslator((key, args) -> null);
        assertEquals("Step 1: Home",
                M3ControlText.text("control.stepper.step", "Step {0}: {1}", "1", "Home"));
    }
}
