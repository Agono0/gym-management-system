package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The FXML-loaded attendance and customer-profile screens keep their width-class reflow (wide grid, compact stack). */
class AttendanceProfileFxmlReflowTest {

    @BeforeAll
    static void startToolkit() throws Exception {
        CompletableFuture<Void> started = new CompletableFuture<>();
        try {
            Platform.setImplicitExit(false);
            Platform.startup(() -> started.complete(null));
        } catch (IllegalStateException alreadyRunning) {
            started.complete(null);
        }
        started.get(30, TimeUnit.SECONDS);
    }

    private static <T> T fx(Supplier<T> action) throws Exception {
        CompletableFuture<T> r = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                r.complete(action.get());
            } catch (Throwable t) {
                r.completeExceptionally(t);
            }
        });
        return r.get(30, TimeUnit.SECONDS);
    }

    private static void await(Supplier<Boolean> condition, String message) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (System.nanoTime() < deadline) {
            if (fx(condition)) {
                return;
            }
            Thread.sleep(100);
        }
        org.junit.jupiter.api.Assertions.assertTrue(fx(condition), message);
    }

    private static Object field(Object owner, String name) throws Exception {
        java.lang.reflect.Field f = owner.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(owner);
    }

    /** The screen is sized by a host pane, so the width class never depends on the window manager. */
    private static final class Sized extends javafx.scene.layout.Pane {
        private final javafx.scene.Node content;
        private double width;

        Sized(javafx.scene.Node content, double width) {
            this.content = content;
            this.width = width;
            getChildren().add(content);
        }

        void setWidthTo(double w) {
            width = w;
            requestLayout();
        }

        @Override
        protected void layoutChildren() {
            content.resizeRelocate(0, 0, width, 900);
        }
    }

    private static Sized show(ScreenController controller, double width) throws Exception {
        Sized[] host = new Sized[1];
        fx(() -> {
            host[0] = new Sized(controller.getRoot(), width);
            Stage stage = new Stage();
            stage.setScene(new Scene(host[0], 1000, 900));
            stage.show();
            return null;
        });
        Thread.sleep(600);
        return host[0];
    }

    private static void resize(Sized host, double width) throws Exception {
        fx(() -> {
            host.setWidthTo(width);
            return null;
        });
    }

    private static void close(Sized host) throws Exception {
        fx(() -> {
            host.getScene().getWindow().hide();
            return null;
        });
    }

    @Test
    void attendanceSwapsBentoGridAndCompactStack() throws Exception {
        AttendanceController[] c = new AttendanceController[1];
        fx(() -> c[0] = new AttendanceController());
        Sized stage = show(c[0], 1500);
        javafx.scene.layout.StackPane host = (javafx.scene.layout.StackPane) field(c[0], "contentHost");
        javafx.scene.Node streamCard = (javafx.scene.Node) field(c[0], "streamCard");
        await(() -> host.getChildren().get(0) instanceof javafx.scene.layout.GridPane,
                "expanded starts on the bento grid once the snapshot loads");
        resize(stage, 620);
        await(() -> host.getChildren().get(0) instanceof javafx.scene.layout.VBox v
                && v.getChildren().contains(streamCard),
                "compact stacks the four sections");
        resize(stage, 1500);
        await(() -> host.getChildren().get(0) instanceof javafx.scene.layout.GridPane,
                "expanded returns to the bento grid");
        close(stage);
    }

    @Test
    void customerProfileSwapsCockpitGridAndCompactStack() throws Exception {
        CustomerProfileController[] c = new CustomerProfileController[1];
        fx(() -> c[0] = new CustomerProfileController());
        Sized stage = show(c[0], 1500);
        javafx.scene.control.ScrollPane scroll = (javafx.scene.control.ScrollPane) field(c[0], "cockpitDossier");
        assertNotNull(scroll);
        assertEquals("GridPane", fx(() -> scroll.getContent().getClass().getSimpleName()));
        resize(stage, 500);
        await(() -> scroll.getContent() instanceof javafx.scene.layout.VBox,
                "compact stacks the three zones");
        resize(stage, 1500);
        await(() -> scroll.getContent() instanceof javafx.scene.layout.GridPane,
                "wide returns to the percent-column grid");
        close(stage);
    }
}
