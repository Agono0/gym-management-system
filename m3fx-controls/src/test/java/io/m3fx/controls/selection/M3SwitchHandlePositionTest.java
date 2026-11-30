package io.m3fx.controls.selection;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Handle rest centers are +-10 from the track center (Material Web switch _handle.scss). */
class M3SwitchHandlePositionTest {

    @BeforeAll
    static void initFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // already running
        }
    }

    private static double holderX(boolean selected) throws Exception {
        AtomicReference<Double> out = new AtomicReference<>();
        AtomicReference<Throwable> err = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                M3Switch sw = new M3Switch();
                sw.setSelected(selected);
                new Scene(new StackPane(sw), 200, 100);
                sw.applyCss();
                sw.layout();
                StackPane root = (StackPane) sw.getChildrenUnmodifiable().get(0);
                Node holder = root.getChildren().get(1);
                out.set(holder.getTranslateX());
            } catch (Throwable t) {
                err.set(t);
            } finally {
                done.countDown();
            }
        });
        if (!done.await(20, TimeUnit.SECONDS)) throw new AssertionError("fx timeout");
        if (err.get() != null) throw new AssertionError(err.get());
        return out.get();
    }

    @Test
    void selectedHandleSitsTenRightOfCenter() throws Exception {
        assertEquals(10.0, holderX(true), 1e-9);
    }

    @Test
    void unselectedHandleSitsTenLeftOfCenter() throws Exception {
        assertEquals(-10.0, holderX(false), 1e-9);
    }
}
