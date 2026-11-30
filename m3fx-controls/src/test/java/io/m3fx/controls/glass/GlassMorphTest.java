package io.m3fx.controls.glass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.m3fx.core.token.MotionTokens;
import javafx.application.Platform;
import javafx.geometry.BoundingBox;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.Pane;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** GlassMorph contract: ghost lifecycle, reduced-motion snap, cancel safety, scene guard. */
class GlassMorphTest {

    @BeforeAll
    static void initFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // Toolkit already initialized
        }
        Platform.setImplicitExit(false);
    }

    @AfterEach
    void restoreMotion() throws Throwable {
        runOnFx(() -> MotionTokens.setReducedMotion(false));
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

    private static long ghostCount(Pane host) {
        return host.getChildren().stream()
                .filter(n -> n.getStyleClass().contains("glass-morph-ghost")).count();
    }

    private static Pane host(M3GlassPane a, M3GlassPane b) {
        Pane host = new Pane(a, b);
        a.setManaged(false);
        b.setManaged(false);
        a.resize(100, 40);
        a.relocate(10, 10);
        b.resize(200, 80);
        b.relocate(150, 90);
        new Scene(host, 500, 300);
        host.applyCss();
        return host;
    }

    @Test
    void reducedMotionMorphSnapsAndLeavesNoGhostOrStuckOpacity() throws Throwable {
        runOnFx(() -> {
            MotionTokens.setReducedMotion(true);
            M3GlassPane from = new M3GlassPane();
            M3GlassPane to = new M3GlassPane();
            Pane host = host(from, to);
            GlassMorph.morph(from, to);
            assertEquals(0, ghostCount(host), "no ghost may linger under reduced motion");
            assertEquals(1.0, to.getOpacity(), 1e-9, "target must end fully visible");
            assertEquals(1.0, from.getOpacity(), 1e-9, "source opacity must be restored");
        });
    }

    @Test
    void normalMorphAddsOneUnmanagedMouseTransparentGhost() throws Throwable {
        runOnFx(() -> {
            M3GlassPane from = new M3GlassPane();
            M3GlassPane to = new M3GlassPane();
            Pane host = host(from, to);
            GlassMorph.morph(from, to);
            assertEquals(1, ghostCount(host));
            Node ghost = host.getChildren().get(host.getChildren().size() - 1);
            assertFalse(ghost.isManaged());
            assertTrue(ghost.isMouseTransparent());
            // A second morph for the same target cancels the first ghost.
            GlassMorph.morph(from, to);
            assertEquals(1, ghostCount(host), "repeated morph must not stack ghosts");
            GlassMorph.resetMorph(to);
            assertEquals(0, ghostCount(host), "resetMorph removes the ghost");
            assertEquals(1.0, to.getOpacity(), 1e-9);
        });
    }

    @Test
    void morphToBoundsReducedMotionLandsOnTargetAndResetRestoresIdentity() throws Throwable {
        runOnFx(() -> {
            MotionTokens.setReducedMotion(true);
            M3GlassPane a = new M3GlassPane();
            M3GlassPane b = new M3GlassPane();
            host(a, b);
            GlassMorph.morphToBounds(a, new BoundingBox(300, 100, 200, 80));
            assertEquals(2.0, a.getScaleX(), 1e-6);
            assertEquals(2.0, a.getScaleY(), 1e-6);
            GlassMorph.resetMorph(a);
            assertEquals(1.0, a.getScaleX(), 1e-9);
            assertEquals(0.0, a.getTranslateX(), 1e-9);
        });
    }

    @Test
    void leavingTheSceneMidMorphRemovesGhostAndRestoresIdentity() throws Throwable {
        Pane[] hostRef = new Pane[1];
        runOnFx(() -> {
            M3GlassPane from = new M3GlassPane();
            M3GlassPane to = new M3GlassPane();
            Pane host = host(from, to);
            hostRef[0] = host;
            GlassMorph.morph(from, to);
            host.getChildren().remove(to); // must not throw (reentrant children change)
            assertEquals(1.0, to.getOpacity(), 1e-9);
        });
        runOnFx(() -> { }); // flush the deferred ghost removal
        runOnFx(() -> assertEquals(0, ghostCount(hostRef[0]), "scene guard removes the ghost"));
    }

    @Test
    void detachedSourceMorphsFromTheStashedBounds() throws Throwable {
        runOnFx(() -> {
            M3GlassPane from = new M3GlassPane();
            M3GlassPane to = new M3GlassPane();
            Pane host = host(from, to);
            from.getProperties().put(GlassMorph.LAST_SCENE_BOUNDS_KEY,
                    from.localToScene(from.getLayoutBounds()));
            host.getChildren().remove(from);
            GlassMorph.morph(from, to);
            assertEquals(1, ghostCount(host), "a removed pane still acts as the morph source");
            GlassMorph.resetMorph(to);
        });
    }

    @Test
    void nullAndSelfMorphAreNoOps() throws Throwable {
        runOnFx(() -> {
            M3GlassPane a = new M3GlassPane();
            M3GlassPane b = new M3GlassPane();
            Pane host = host(a, b);
            GlassMorph.morph(null, a);
            GlassMorph.morph(a, null);
            GlassMorph.morph(a, a);
            GlassMorph.morphToBounds(null, new BoundingBox(0, 0, 1, 1));
            GlassMorph.morphToBounds(a, null);
            GlassMorph.morphToBounds(a, new BoundingBox(0, 0, 0, 0));
            assertEquals(0, ghostCount(host));
        });
    }

    @Test
    void offFxThreadCallsAreRejected() {
        assertThrows(IllegalStateException.class,
                () -> GlassMorph.morph(new M3GlassPane(), new M3GlassPane()));
        assertThrows(IllegalStateException.class, () -> GlassMorph.resetMorph(new M3GlassPane()));
    }
}
