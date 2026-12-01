package io.m3fx.controls.slider;

import static org.junit.jupiter.api.Assertions.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Range slider keeps low <= high however either end is set. */
class M3RangeSliderTest {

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
    void lowCannotCrossHighAndHighCannotCrossLow() throws Throwable {
        onFx(() -> {
            M3RangeSlider r = new M3RangeSlider();
            r.setLowValue(90);
            assertEquals(75, r.getLowValue(), "low stops at high");
            r.setHighValue(10);
            assertEquals(75, r.getHighValue(), "high stops at low");
        });
    }

    @Test
    void propertyWritesAlsoStayOrdered() throws Throwable {
        onFx(() -> {
            M3RangeSlider r = new M3RangeSlider();
            r.lowValueProperty().set(95);
            assertTrue(r.getLowValue() <= r.getHighValue());
            r.highValueProperty().set(5);
            assertTrue(r.getLowValue() <= r.getHighValue());
        });
    }

    @Test
    void constructorAcceptsAnyOrderedPairInsideTheRange() throws Throwable {
        onFx(() -> {
            M3RangeSlider r = new M3RangeSlider(0, 100, 80, 90);
            assertEquals(80, r.getLowValue());
            assertEquals(90, r.getHighValue());
            M3RangeSlider swapped = new M3RangeSlider(0, 100, 30, 10);
            assertEquals(10, swapped.getLowValue());
            assertEquals(30, swapped.getHighValue());
            M3RangeSlider below = new M3RangeSlider(0, 100, 5, 10);
            assertEquals(5, below.getLowValue());
            assertEquals(10, below.getHighValue());
        });
    }

    @Test
    void minMaxReachBothThumbs() throws Throwable {
        onFx(() -> {
            M3RangeSlider r = new M3RangeSlider();
            r.setMin(10);
            r.setMax(50);
            M3Slider low = (M3Slider) r.getChildren().get(0);
            M3Slider high = (M3Slider) r.getChildren().get(1);
            assertEquals(10, low.getMin());
            assertEquals(50, high.getMax());
        });
    }
}
