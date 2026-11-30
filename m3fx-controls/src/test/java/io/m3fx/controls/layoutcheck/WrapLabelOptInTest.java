package io.m3fx.controls.layoutcheck;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.chip.M3Chip;
import io.m3fx.controls.chip.ChipVariant;
import io.m3fx.controls.segmented.M3SegmentedButton;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** wrapLabel is opt-in: off keeps the min-width contract, on lets the control shrink and wrap. */
class WrapLabelOptInTest {

    private static final String LONG = "A rather long label that cannot fit in a narrow host";

    @BeforeAll
    static void initFx() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException e) {
            latch.countDown();
        }
        assertTrue(latch.await(5, TimeUnit.SECONDS));
        Platform.setImplicitExit(false);
    }

    private static void fx(Runnable r) throws Throwable {
        CountDownLatch l = new CountDownLatch(1);
        AtomicReference<Throwable> err = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                r.run();
            } catch (Throwable t) {
                err.set(t);
            } finally {
                l.countDown();
            }
        });
        assertTrue(l.await(20, TimeUnit.SECONDS));
        if (err.get() != null) {
            throw err.get();
        }
    }

    private static void layout(Region c, double w) {
        StackPane host = new StackPane(c);
        host.setMaxWidth(w);
        StackPane.setAlignment(c, javafx.geometry.Pos.TOP_LEFT);
        new Scene(host, w, 300);
        host.applyCss();
        host.resize(w, 300);
        host.layout();
    }

    @Test
    void defaultsAreOff() throws Throwable {
        fx(() -> {
            assertFalse(new M3Button("x", null).isWrapLabel());
            assertFalse(new M3Chip("x", ChipVariant.ASSIST).isWrapLabel());
            assertFalse(new M3SegmentedButton(List.of("a", "b")).isWrapLabel());
        });
    }

    @Test
    void buttonOffKeepsPrefMinOnShrinks() throws Throwable {
        fx(() -> {
            M3Button b = M3Button.filled(LONG);
            layout(b, 150);
            double pref = b.prefWidth(-1);
            assertEquals(pref, b.minWidth(-1), 0.5, "off: min == pref");
            assertTrue(b.getWidth() >= pref - 0.5, "off: does not shrink, width " + b.getWidth());
            M3Button w = M3Button.filled(LONG);
            w.setWrapLabel(true);
            layout(w, 150);
            assertTrue(w.minWidth(-1) < 100, "on: min " + w.minWidth(-1));
            assertTrue(w.getWidth() <= 150.5, "on: width " + w.getWidth());
            assertTrue(w.getHeight() > 40, "on: wraps to more than one line, h " + w.getHeight());
            w.setWrapLabel(false);
            assertEquals(Region.USE_PREF_SIZE, w.getMinWidth());
        });
    }

    @Test
    void chipOffKeepsPrefMinOnShrinks() throws Throwable {
        fx(() -> {
            M3Chip c = new M3Chip(LONG, ChipVariant.ASSIST);
            layout(c, 150);
            assertEquals(c.prefWidth(-1), c.minWidth(-1), 0.5);
            assertTrue(c.getWidth() >= c.prefWidth(-1) - 0.5);
            M3Chip w = new M3Chip(LONG, ChipVariant.ASSIST);
            w.setWrapLabel(true);
            layout(w, 150);
            assertTrue(w.minWidth(-1) < 100, "on: min " + w.minWidth(-1));
            assertTrue(w.getWidth() <= 150.5, "on: width " + w.getWidth());
            assertTrue(w.getHeight() > 32, "on: wraps, h " + w.getHeight());
        });
    }

    @Test
    void segmentedOffKeepsPrefMinOnShrinks() throws Throwable {
        fx(() -> {
            M3SegmentedButton s = new M3SegmentedButton(List.of(LONG, LONG, LONG));
            layout(s, 200);
            assertEquals(s.prefWidth(-1), s.minWidth(-1), 0.5);
            assertTrue(s.getWidth() >= s.prefWidth(-1) - 0.5);
            M3SegmentedButton w = new M3SegmentedButton(List.of(LONG, LONG, LONG));
            w.setWrapLabel(true);
            layout(w, 200);
            assertTrue(w.minWidth(-1) < 200, "on: min " + w.minWidth(-1));
            assertTrue(w.getWidth() <= 200.5, "on: width " + w.getWidth());
        });
    }
}
