package io.m3fx.controls.list;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import javafx.css.PseudoClass;
import javafx.scene.layout.Region;

/** List item line count, text properties and slots. */
class M3ListItemTest {

    @Test
    void linesAreClampedAndDriveTheirPseudoClasses() throws Throwable {
        onFx(() -> {
            PseudoClass two = PseudoClass.getPseudoClass("two-lines");
            PseudoClass three = PseudoClass.getPseudoClass("three-lines");
            M3ListItem i = new M3ListItem("h", "s", M3ListItem.ONE_LINE);
            assertFalse(i.getPseudoClassStates().contains(two));
            i.setLines(2);
            assertTrue(i.getPseudoClassStates().contains(two));
            assertFalse(i.getPseudoClassStates().contains(three));
            i.setLines(99);
            assertTrue(i.getPseudoClassStates().contains(three));
            i.setLines(-5);
            assertFalse(i.getPseudoClassStates().contains(two));
        });
    }

    @Test
    void textPropertiesFireAndRoundTrip() throws Throwable {
        onFx(() -> {
            M3ListItem i = new M3ListItem();
            int[] n = {0};
            i.headlineProperty().addListener((o, a, b) -> n[0]++);
            i.setHeadline("Title");
            i.setSupporting("Sub");
            i.setOverline("Over");
            assertEquals("Title", i.getHeadline());
            assertEquals("Sub", i.getSupporting());
            assertEquals("Over", i.getOverline());
            assertEquals(1, n[0]);
        });
    }

    @Test
    void leadingAndTrailingSlotsAreSettableAndClearable() throws Throwable {
        onFx(() -> {
            M3ListItem i = new M3ListItem("h", null, M3ListItem.ONE_LINE);
            Region lead = new Region();
            Region trail = new Region();
            i.setLeading(lead);
            i.setTrailing(trail);
            assertSame(lead, i.getLeading());
            assertSame(trail, i.getTrailing());
            i.setLeading(null);
            assertNull(i.getLeading());
        });
    }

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
}
