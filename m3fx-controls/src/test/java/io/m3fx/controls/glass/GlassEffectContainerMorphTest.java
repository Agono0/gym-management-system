package io.m3fx.controls.glass;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** The container hands GlassMorph a removed pane's bounds, so appear/disappear morphs run. */
class GlassEffectContainerMorphTest {

    @BeforeAll
    static void initFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // Toolkit already initialized
        }
        Platform.setImplicitExit(false);
    }

    private static void runOnFx(Runnable action) throws Throwable {
        CountDownLatch latch = new CountDownLatch(1);
        Throwable[] error = new Throwable[1];
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable t) {
                error[0] = t;
            } finally {
                latch.countDown();
            }
        });
        assertTrue(latch.await(30, TimeUnit.SECONDS), "FX task timed out");
        if (error[0] != null) {
            throw error[0];
        }
    }

    private static boolean hasGhost(M3GlassEffectContainer c) {
        return c.getChildren().stream()
                .anyMatch(n -> n.getStyleClass().contains("glass-morph-ghost"));
    }

    @Test
    void removedSourcePaneStillMorphsOntoTheTarget() throws Throwable {
        Stage[] stage = new Stage[1];
        M3GlassEffectContainer[] container = new M3GlassEffectContainer[1];
        M3GlassPane[] panes = new M3GlassPane[2];
        runOnFx(() -> {
            container[0] = new M3GlassEffectContainer();
            panes[0] = new M3GlassPane();
            panes[0].setManaged(false); // the container does not size children itself
            panes[0].resizeRelocate(20, 20, 120, 50);
            panes[1] = new M3GlassPane();
            panes[1].setManaged(false);
            panes[1].resizeRelocate(200, 120, 220, 90);
            container[0].getChildren().add(panes[0]);
            container[0].registerGlass(panes[0], "small");
            container[0].registerGlass(panes[1], "big");
            stage[0] = new Stage();
            stage[0].setScene(new Scene(container[0], 500, 300));
            stage[0].show();
        });
        try {
            // Let at least one layout pass cache the source pane's bounds.
            for (int i = 0; i < 10; i++) {
                runOnFx(() -> { });
            }
            runOnFx(() -> {
                container[0].morphTo("small", "big");
                container[0].getChildren().remove(panes[0]);
                container[0].getChildren().add(panes[1]);
            });
            boolean ghost = false;
            for (int i = 0; i < 20 && !ghost; i++) {
                boolean[] seen = new boolean[1];
                runOnFx(() -> seen[0] = hasGhost(container[0]));
                ghost = seen[0];
            }
            assertTrue(ghost, "a morph ghost appears even though the source pane was removed");
            assertNotNull(panes[0].getProperties().get(GlassMorph.LAST_SCENE_BOUNDS_KEY));
        } finally {
            runOnFx(() -> {
                stage[0].hide();
                stage[0].close();
            });
        }
    }
}
