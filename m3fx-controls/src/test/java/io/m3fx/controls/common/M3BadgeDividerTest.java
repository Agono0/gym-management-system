package io.m3fx.controls.common;

import static org.junit.jupiter.api.Assertions.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.m3fx.controls.common.M3Badge;
import javafx.css.PseudoClass;
import javafx.geometry.Orientation;

/** Badge text/dot/accessibility state and divider orientation class. */
class M3BadgeDividerTest {

    @BeforeAll
    static void initFx() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException e) {
            latch.countDown();
        }
        assertTrue(latch.await(5, TimeUnit.SECONDS));
    }

    private interface Body {
        void run() throws Exception;
    }

    private static void onFx(Body b) throws Throwable {
        CountDownLatch l = new CountDownLatch(1);
        Throwable[] err = new Throwable[1];
        Platform.runLater(() -> {
            try {
                b.run();
            } catch (Throwable x) {
                err[0] = x;
            } finally {
                l.countDown();
            }
        });
        assertTrue(l.await(20, TimeUnit.SECONDS));
        if (err[0] != null) {
            throw err[0];
        }
    }

    @Test
    void badgeTextFollowsCountAndCapsAt999() throws Throwable {
        onFx(() -> {
            M3Badge b = new M3Badge(5);
            assertEquals("5", b.getText());
            b.setCount(1000);
            assertEquals("999+", b.getText());
            b.setCount(999);
            assertEquals("999", b.getText());
            b.setCount(-4);
            assertEquals(0, b.getCount(), "negative counts clamp to zero");
            assertEquals("", b.getText());
        });
    }

    @Test
    void badgeDotPseudoClassAndAccessibleTextTrackCount() throws Throwable {
        onFx(() -> {
            PseudoClass dot = PseudoClass.getPseudoClass("dot");
            M3Badge b = new M3Badge();
            assertTrue(b.getPseudoClassStates().contains(dot));
            assertEquals("New notification", b.getAccessibleText());
            b.setCount(3);
            assertFalse(b.getPseudoClassStates().contains(dot));
            assertEquals("3 new notifications", b.getAccessibleText());
            b.setCount(0);
            assertTrue(b.getPseudoClassStates().contains(dot));
        });
    }

    @Test
    void badgeCountPropertyFiresListeners() throws Throwable {
        onFx(() -> {
            M3Badge b = new M3Badge();
            int[] fired = {0};
            b.countProperty().addListener((o, a, c) -> fired[0]++);
            b.setCount(2);
            b.setCount(2);
            b.setCount(7);
            assertEquals(2, fired[0], "only real changes fire");
        });
    }

    @Test
    void badgeTextLabelRendersInsteadOfTheCount() throws Throwable {
        onFx(() -> {
            PseudoClass dot = PseudoClass.getPseudoClass("dot");
            PseudoClass text = PseudoClass.getPseudoClass("text");
            M3Badge b = new M3Badge("v3");
            assertEquals("v3", b.getText());
            assertTrue(b.getPseudoClassStates().contains(text));
            assertFalse(b.getPseudoClassStates().contains(dot), "a text badge is never a dot");
            assertEquals("v3", b.getAccessibleText());

            // A count change must not overwrite the label.
            b.setCount(4);
            assertEquals("v3", b.getText());

            // Clearing the label returns the badge to count mode.
            b.setLabel("");
            assertEquals("4", b.getText());
            assertFalse(b.getPseudoClassStates().contains(text));

            // A blank label on a zero count falls back to the dot.
            b.setCount(0);
            assertTrue(b.getPseudoClassStates().contains(dot));
        });
    }

    @Test
    void badgeLabelTrimsAndTreatsNullAsCleared() throws Throwable {
        onFx(() -> {
            M3Badge b = new M3Badge();
            b.setLabel("  v12  ");
            assertEquals("v12", b.getLabel());
            b.setLabel(null);
            assertEquals("", b.getLabel());
            assertTrue(b.getPseudoClassStates().contains(PseudoClass.getPseudoClass("dot")));
        });
    }

    @Test
    void dividerVerticalStyleClassFollowsOrientation() throws Throwable {
        onFx(() -> {
            M3Divider d = new M3Divider();
            assertFalse(d.getStyleClass().contains("vertical"));
            d.setOrientation(Orientation.VERTICAL);
            assertTrue(d.getStyleClass().contains("vertical"));
            d.setOrientation(Orientation.HORIZONTAL);
            assertFalse(d.getStyleClass().contains("vertical"));
            assertTrue(new M3Divider(Orientation.VERTICAL).getStyleClass().contains("vertical"));
        });
    }

    @Test
    void dividerInsetsAreAppliedAsPadding() throws Throwable {
        onFx(() -> {
            M3Divider d = M3Divider.withInsets(16, 4);
            assertTrue(d.getStyle().contains("16.0px"));
            assertTrue(d.getStyle().contains("4.0px"));
        });
    }
}
