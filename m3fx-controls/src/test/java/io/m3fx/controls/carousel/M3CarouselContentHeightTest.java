package io.m3fx.controls.carousel;

import static org.junit.jupiter.api.Assertions.assertTrue;

import io.m3fx.controls.card.M3Card;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The carousel must be at least as tall as its tallest card.
 *
 * <p>Regression: the minimum was a fixed 180 and the track is resized to exactly the control's
 * height, so a card whose content needs more lost its top rows instead of scrolling. The Arabic
 * membership tier cards wrap a line taller than the English ones and clipped their title row.
 */
class M3CarouselContentHeightTest {

    private static final double TALL_CARD = 285;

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
        Throwable[] err = new Throwable[1];
        Platform.runLater(() -> {
            try {
                r.run();
            } catch (Throwable t) {
                err[0] = t;
            } finally {
                l.countDown();
            }
        });
        assertTrue(l.await(10, TimeUnit.SECONDS));
        if (err[0] != null) {
            throw err[0];
        }
    }

    @Test
    void minimumHeightFollowsTheTallestCard() throws Throwable {
        fx(() -> {
            M3Carousel carousel = new M3Carousel();
            M3Card tall = new M3Card();
            tall.setPrefHeight(TALL_CARD);
            tall.setPrefWidth(310);
            carousel.getItems().add(tall);
            StackPane root = new StackPane(carousel);
            Scene scene = new Scene(root, 900, 400);
            root.applyCss();
            root.layout();

            assertTrue(carousel.minHeight(-1) >= TALL_CARD,
                    "minimum height must cover the tallest card, was " + carousel.minHeight(-1));
            assertTrue(carousel.prefHeight(-1) >= TALL_CARD,
                    "preferred height must cover the tallest card, was " + carousel.prefHeight(-1));
            assertTrue(scene.getHeight() > 0);
        });
    }
}
