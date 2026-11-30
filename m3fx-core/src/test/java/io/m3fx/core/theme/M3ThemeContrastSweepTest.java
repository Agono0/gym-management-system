package io.m3fx.core.theme;

import static org.junit.jupiter.api.Assertions.assertTrue;

import io.m3fx.core.color.contrast.Contrast;
import io.m3fx.core.color.hct.Hct;
import java.util.ArrayList;
import java.util.List;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;

/**
 * Broader contrast gate than {@link M3ThemeContrastGateTest}: every spec version x variant x
 * seed x light/dark x contrast level (standard, medium, high). On-* text roles must reach
 * WCAG 4.5:1 against the role they sit on, and the outline must reach 3:1 against surface
 * (WCAG 1.4.11 non-text contrast). Combinations the theme API rejects (CMF outside SPEC_2026)
 * are skipped. A failure lists every offending combination, worst first.
 */
class M3ThemeContrastSweepTest {

    private static final String[] SEEDS = {
        "#6750A4", "#0061A4", "#B3261E", "#006C51", "#FFD600", "#FFFFFF", "#000000", "#FF6F00",
    };
    private static final double[] CONTRASTS = {
        M3Theme.CONTRAST_STANDARD, M3Theme.CONTRAST_MEDIUM, M3Theme.CONTRAST_HIGH,
    };

    private record Pair(ColorRole fg, ColorRole bg, double min) {}

    private static final Pair[] PAIRS = {
        new Pair(ColorRole.ON_PRIMARY, ColorRole.PRIMARY, 4.5),
        new Pair(ColorRole.ON_PRIMARY_CONTAINER, ColorRole.PRIMARY_CONTAINER, 4.5),
        new Pair(ColorRole.ON_SECONDARY, ColorRole.SECONDARY, 4.5),
        new Pair(ColorRole.ON_SECONDARY_CONTAINER, ColorRole.SECONDARY_CONTAINER, 4.5),
        new Pair(ColorRole.ON_TERTIARY, ColorRole.TERTIARY, 4.5),
        new Pair(ColorRole.ON_TERTIARY_CONTAINER, ColorRole.TERTIARY_CONTAINER, 4.5),
        new Pair(ColorRole.ON_ERROR, ColorRole.ERROR, 4.5),
        new Pair(ColorRole.ON_ERROR_CONTAINER, ColorRole.ERROR_CONTAINER, 4.5),
        new Pair(ColorRole.ON_SURFACE, ColorRole.SURFACE, 4.5),
        new Pair(ColorRole.ON_SURFACE, ColorRole.SURFACE_CONTAINER_HIGHEST, 4.5),
        new Pair(ColorRole.ON_SURFACE_VARIANT, ColorRole.SURFACE_CONTAINER_HIGHEST, 4.5),
        new Pair(ColorRole.INVERSE_ON_SURFACE, ColorRole.INVERSE_SURFACE, 4.5),
        new Pair(ColorRole.OUTLINE, ColorRole.SURFACE, 3.0),
    };

    private static double tone(Color c) {
        return Hct.fromInt(M3Theme.toArgb(c)).getTone();
    }

    /** Returns one line per violated pair, for the given pairs. */
    static List<String> violations(Pair[] pairs) {
        List<String> out = new ArrayList<>();
        for (ColorSpecVersion spec : ColorSpecVersion.values()) {
            for (ThemeVariant variant : ThemeVariant.values()) {
                for (String seed : SEEDS) {
                    for (boolean dark : new boolean[] {false, true}) {
                        for (double contrast : CONTRASTS) {
                            M3Theme theme;
                            try {
                                theme = M3Theme.fromSeed(Color.web(seed), variant, dark, contrast, spec);
                            } catch (IllegalArgumentException unsupportedCombination) {
                                continue;
                            }
                            for (Pair p : pairs) {
                                double ratio = Contrast.ratioOfTones(
                                        tone(theme.get(p.fg)), tone(theme.get(p.bg)));
                                if (ratio < p.min - 1e-9) {
                                    out.add(String.format("%.2f < %.1f  %s on %s  %s %s seed=%s dark=%s contrast=%.1f",
                                            ratio, p.min, p.fg, p.bg, spec, variant, seed, dark, contrast));
                                }
                            }
                        }
                    }
                }
            }
        }
        out.sort(null);
        return out;
    }

    @Test
    void textAndOutlineRolesMeetWcagAcrossTheWholeThemeMatrix() {
        List<String> bad = violations(PAIRS);
        assertTrue(bad.isEmpty(), bad.size() + " contrast violations, worst first:\n"
                + String.join("\n", bad.subList(0, Math.min(25, bad.size()))));
    }

    @Test
    void theSweepActuallyDetectsABrokenPairing() {
        // Guard against a vacuous gate: an unreachable requirement must be reported.
        List<String> bad = violations(new Pair[] {
            new Pair(ColorRole.ON_SURFACE, ColorRole.SURFACE_CONTAINER_HIGHEST, 22.0),
        });
        assertTrue(!bad.isEmpty(), "an unreachable 22:1 requirement must be flagged");
    }
}
