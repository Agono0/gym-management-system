package io.m3fx.controls.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.m3fx.controls.carousel.M3Carousel;
import io.m3fx.controls.data.M3DataTable;
import io.m3fx.controls.iconbutton.M3IconButton;
import io.m3fx.controls.progress.M3LoadingIndicator;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The copy the controls derive themselves must go through {@link M3ControlText}, so an Arabic
 * screen reader hears Arabic instead of the built-in English sentence. Every one of these strings
 * used to be a literal passed straight to {@code setAccessibleText}.
 */
class M3ControlTextRoutingTest {

    @BeforeAll
    static void startToolkit() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException alreadyRunning) {
            latch.countDown();
        }
        assertTrue(latch.await(10, TimeUnit.SECONDS), "JavaFX toolkit must start");
    }

    @AfterEach
    void removeTranslator() {
        M3ControlText.setTranslator(null);
    }

    private static void onFx(Runnable body) throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> error = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                body.run();
            } catch (Throwable t) {
                error.set(t);
            } finally {
                latch.countDown();
            }
        });
        assertTrue(latch.await(30, TimeUnit.SECONDS), "FX body must finish");
        if (error.get() != null) {
            throw new AssertionError(error.get());
        }
    }

    /** A translator that marks every key it is asked for. */
    private static void installMarkingTranslator() {
        M3ControlText.setTranslator((key, args) -> "AR(" + key + ")");
    }

    @Test
    void carouselPositionAnnouncementUsesTheTranslator() throws Exception {
        onFx(() -> {
            installMarkingTranslator();
            M3Carousel carousel = new M3Carousel(M3Carousel.CarouselLayout.HERO);
            carousel.getItems().addAll(new javafx.scene.control.Label("a"), new javafx.scene.control.Label("b"));
            assertEquals("AR(control.carousel.slideOf)", carousel.getAccessibleText());

            M3ControlText.setTranslator(null);
            carousel.setActiveIndex(1);
            assertEquals("Slide 2 of 2", carousel.getAccessibleText(),
                    "without a translator the English fallback is unchanged");
        });
    }

    @Test
    void loadingIndicatorAndPaginationArrowsUseTheTranslator() throws Exception {
        onFx(() -> {
            installMarkingTranslator();
            assertEquals("AR(control.loadingIndicator.loading)", new M3LoadingIndicator().getAccessibleText());

            M3DataTable<String> table = new M3DataTable<>();
            table.getColumns().add(new M3DataTable.Column<String>("Name", s -> s));
            table.getItems().addAll("Ada", "Grace", "Alan");
            table.setPageSize(2);
            Parent bar = (Parent) table.getChildren().get(table.getChildren().size() - 1);
            int arrows = 0;
            for (Node child : bar.getChildrenUnmodifiable()) {
                if (child instanceof M3IconButton button) {
                    arrows++;
                    assertTrue(button.getAccessibleText().startsWith("AR(control.dataTable."),
                            "pagination arrows must ask the translator: " + button.getAccessibleText());
                }
            }
            assertEquals(2, arrows, "the pagination bar carries the previous and next arrows");
        });
    }
}
