package io.m3fx.controls.chart;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.m3fx.core.token.TypeScale;
import javafx.application.Platform;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Q7: the stats/legend footer is measured — below ~600px card width the two segments
 * no longer fit side by side, so the calendar stacks them (stats line, legend line) and
 * ellipsizes the stats copy; the full string stays on accessibleText. Verified at the
 * 420px card minimum via measured text bounds.
 */
class M3ActivityCalendarFooterTest {

    @BeforeAll
    static void initFx() {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException ignored) {
            // Toolkit already initialized
        }
        Platform.setImplicitExit(false);
    }

    private static void runOnFx(Runnable action) throws Throwable {
        CountDownLatch latch = new CountDownLatch(1);
        Throwable[] error = new Throwable[1];
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable t) {
                error[0] = t;
            } finally {
                latch.countDown();
            }
        });
        assertTrue(latch.await(30, TimeUnit.SECONDS), "FX task timed out");
        if (error[0] != null) {
            throw error[0];
        }
    }

    private static M3ActivityCalendar seededCalendar() {
        M3ActivityCalendar cal = new M3ActivityCalendar();
        for (int day = 3; day <= 14; day++) {
            cal.setActivity(LocalDate.of(cal.getYear(), 1, day), 1 + (day % 4));
        }
        return cal;
    }

    private static Font footerFont() {
        return Font.font(TypeScale.DEFAULT_FAMILY, FontWeight.NORMAL,
                TypeScale.LABEL_SMALL.size());
    }

    @Test
    void footerWrapsAt420CardWidthWithoutClipping() throws Throwable {
        runOnFx(() -> {
            M3ActivityCalendar cal = seededCalendar();
            cal.resize(420, 300);
            assertTrue(cal.footerStacked,
                    "420px card width must stack the stats line and the legend line");
            // The full stats string survives on accessibleText.
            String accessible = cal.getAccessibleText();
            assertNotNull(accessible, "accessibleText must be populated");
            assertTrue(accessible.contains("total workouts") && accessible.contains("streak"),
                    "accessibleText must carry the full stats string");
            // The drawn copy wraps onto several lines, each fitting the measured grid width,
            // and no stat is truncated away (the narrow-card "Longest streak" clipping).
            double gridWidth = 420 - 32 - 12;
            java.util.List<String> lines = M3ActivityCalendar.footerLines(footerFont(), accessible, gridWidth);
            assertTrue(lines.size() > 1, "the stats copy must wrap instead of staying on one cut line");
            for (String line : lines) {
                assertTrue(M3ActivityCalendar.textWidth(footerFont(), line) <= gridWidth,
                        "wrapped stats line must fit the measured grid width: " + line);
            }
            String joined = String.join("  •  ", lines);
            assertFalse(joined.contains("…"), "wrapping must keep every stat, not truncate one");
            assertTrue(joined.contains("Longest streak"), "the last stat must survive the wrap");
        });
    }

    @Test
    void footerLinesKeepShortCopyOnOneLine() throws Throwable {
        runOnFx(() -> {
            String stats = "Year 2026: 3 total workouts  •  Current streak: 1 days  •  Longest streak: 2 days";
            Font font = footerFont();
            java.util.List<String> lines = M3ActivityCalendar.footerLines(font, stats,
                    M3ActivityCalendar.textWidth(font, stats) + 4);
            assertEquals(java.util.List.of(stats), lines, "copy that fits must not be wrapped");
        });
    }

    @Test
    void footerStaysOnOneLineWhenWide() throws Throwable {
        runOnFx(() -> {
            M3ActivityCalendar cal = seededCalendar();
            cal.resize(1280, 400);
            assertFalse(cal.footerStacked,
                    "wide cards keep the single-line stats + legend footer");
        });
    }

    @Test
    void ellipsizeKeepsEllipsisAndFits() throws Throwable {
        runOnFx(() -> {
            Font font = footerFont();
            String stats = "Year 2026: 123 total workouts  •  Current streak: 45 days  •  Longest streak: 67 days";
            String cut = M3ActivityCalendar.ellipsize(font, stats, 300);
            assertTrue(cut.endsWith("…"), "ellipsized copy must end with the ellipsis");
            assertTrue(M3ActivityCalendar.textWidth(font, cut) <= 300,
                    "ellipsized copy must fit the max width");
            assertEquals(stats, M3ActivityCalendar.ellipsize(font, stats,
                            M3ActivityCalendar.textWidth(font, stats) + 1),
                    "copy that already fits must come back unchanged");
        });
    }

    @Test
    void rtlStatsSegmentsAnchorRightAndStayInLogicalOrder() throws Throwable {
        // One mixed-direction fillText lets digit runs hop across the neutral bullets and
        // pairs numbers with the wrong labels in RTL; segments must be drawn separately,
        // first logical segment anchored at the right edge, slots marching left, no overlap.
        runOnFx(() -> {
            Font font = footerFont();
            String ar = "عام 2026  •  60 تمرين إجمالاً  •  السلسلة الحالية 0 يوم  •  أطول سلسلة 3 يوم";
            double[][] rtl = M3ActivityCalendar.statsSegmentLayout(font, ar, true, 12, 548);
            assertEquals(7, rtl.length, "4 segments + 3 separators");
            assertEquals(548, rtl[0][0] + rtl[0][1], 0.5,
                    "first logical segment's right edge anchors at the right edge");
            for (int i = 1; i < rtl.length; i++) {
                assertTrue(rtl[i][0] + rtl[i][1] <= rtl[i - 1][0] + 0.5,
                        "RTL slots must march left without overlap: " + java.util.Arrays.deepToString(rtl));
            }
            double[][] ltr = M3ActivityCalendar.statsSegmentLayout(font, ar, false, 12, 548);
            assertEquals(12, ltr[0][0], 0.5, "LTR starts at the left edge");
            for (int i = 1; i < ltr.length; i++) {
                assertTrue(ltr[i][0] >= ltr[i - 1][0] + ltr[i - 1][1] - 0.5,
                        "LTR slots must march right without overlap");
            }
            // Same logical line, same total span either direction.
            double rtlSpan = rtl[0][0] + rtl[0][1] - rtl[rtl.length - 1][0];
            double ltrSpan = ltr[ltr.length - 1][0] + ltr[ltr.length - 1][1] - ltr[0][0];
            assertEquals(rtlSpan, ltrSpan, 0.5, "RTL and LTR spans match");
        });
    }
}
