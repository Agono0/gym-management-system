package io.m3fx.controls.workout;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Rep/set bookkeeping and the cadence reset rules. */
class M3RepCounterTest {

    @Test
    void countRepIncrementsAndNextSetResetsRepsAndCadence() throws Throwable {
        onFx(() -> {
            M3RepCounter c = new M3RepCounter(10, 3);
            c.countRep();
            Thread.sleep(1100);
            c.countRep();
            assertEquals(2, c.getReps());
            assertTrue(c.getCadence() > 0.0, "two reps over 1s apart produce a cadence");
            c.nextSet();
            assertEquals(2, c.getCurrentSet());
            assertEquals(0, c.getReps());
            assertEquals(0.0, c.getCadence());
        });
    }

    @Test
    void nextSetStopsAtTheLastSet() throws Throwable {
        onFx(() -> {
            M3RepCounter c = new M3RepCounter(10, 2);
            c.nextSet();
            c.countRep();
            c.nextSet();
            assertEquals(2, c.getCurrentSet());
            assertEquals(1, c.getReps(), "no-op on the last set keeps the reps");
        });
    }

    @Test
    void resetReturnsToFirstSetAndClearsCadence() throws Throwable {
        onFx(() -> {
            M3RepCounter c = new M3RepCounter(10, 3);
            c.nextSet();
            c.countRep();
            c.reset();
            assertEquals(1, c.getCurrentSet());
            assertEquals(0, c.getReps());
            assertEquals(0.0, c.getCadence());
        });
    }

    @Test
    void cadenceStaysZeroForRepsLessThanASecondApart() throws Throwable {
        onFx(() -> {
            M3RepCounter c = new M3RepCounter(10, 1);
            c.countRep();
            c.countRep();
            assertEquals(0.0, c.getCadence(), "needs more than 1s between first and latest rep");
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
