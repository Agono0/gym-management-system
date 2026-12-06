package io.m3fx.controls.shape;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import io.m3fx.controls.shape.M3ShapeMorph.ShapeType;

/** Morph state transitions. */
class M3ShapeMorphTest {

    @Test
    void morphToNullIsIgnored() throws Throwable {
        onFx(() -> {
            M3ShapeMorph m = new M3ShapeMorph();
            ShapeType before = m.getShapeType();
            m.morphTo(null);
            assertEquals(before, m.getShapeType());
        });
    }

    @Test
    void morphToSetsTargetAndRestartsProgressFromZero() throws Throwable {
        onFx(() -> {
            M3ShapeMorph m = new M3ShapeMorph();
            ShapeType other = java.util.Arrays.stream(ShapeType.values())
                    .filter(t -> t != m.getShapeType()).findFirst().orElseThrow();
            m.morphTo(other);
            assertEquals(other, m.getShapeType());
            assertTrue(m.getMorphProgress() < 1.0, "progress restarts below 1 while the spring runs");
        });
    }

    @Test
    void shapeTypePropertyFiresOnChange() throws Throwable {
        onFx(() -> {
            M3ShapeMorph m = new M3ShapeMorph();
            ShapeType other = java.util.Arrays.stream(ShapeType.values())
                    .filter(t -> t != m.getShapeType()).findFirst().orElseThrow();
            int[] n = {0};
            m.shapeTypeProperty().addListener((o, a, b) -> n[0]++);
            m.setShapeType(other);
            m.setShapeType(other);
            assertEquals(1, n[0]);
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
