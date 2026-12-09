package io.m3fx.controls.glass;

import io.m3fx.controls.common.SpringParams;
import io.m3fx.controls.internal.SpringAnimation;
import io.m3fx.controls.internal.ThemeColors;
import io.m3fx.core.theme.ColorRole;
import io.m3fx.core.token.MotionTokens;
import io.m3fx.core.token.ShapeTokens;
import io.m3fx.core.token.SpringInterpolator;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.Border;
import javafx.scene.layout.BorderStroke;
import javafx.scene.layout.BorderStrokeStyle;
import javafx.scene.layout.BorderWidths;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;

public final class GlassMorph {

    public static final String LAST_SCENE_BOUNDS_KEY = "m3fx.glass.last-scene-bounds";

    public static final SpringParams FLUID = fluidParams();

    private static final String GHOST_KEY = "m3fx.glass.morph-ghost";
    private static final String SCENE_GUARD_KEY = "m3fx.glass.morph-scene-guard";

    private static final double GHOST_FILL_ALPHA = 0.55;
    private static final double GHOST_RIM_ALPHA = 0.45;
    private static final double GHOST_SHADOW_OPACITY = 0.30;
    private static final double GHOST_SHADOW_RADIUS = 10.0;
    private static final double GHOST_SHADOW_OFFSET_Y = 1.0;

    private GlassMorph() {}

    private static SpringParams fluidParams() {
        SpringInterpolator fluid = (SpringInterpolator) MotionTokens.fluidSpring();
        double omega = fluid.getNaturalFrequency();
        return new SpringParams(omega * omega, fluid.getDampingRatio());
    }


    public static void morph(M3GlassPane from, M3GlassPane to) {
        requireFxThread("morph");
        if (from == null || to == null || from == to) {
            return;
        }
        if (to.getScene() == null) {
            return;
        }
        Pane host = hostOf(to);
        if (host == null) {
            return;
        }
        cancelGhost(to);

        Bounds startScene = usableStartBounds(from);
        Bounds targetScene = to.localToScene(to.getLayoutBounds());
        if (startScene == null || !usable(targetScene)) {
            return;
        }
        Bounds start = host.sceneToLocal(startScene);
        Bounds target = host.sceneToLocal(targetScene);
        if (start == null || target == null || !usable(start) || !usable(target)) {
            return;
        }

        Region ghost = buildGhost(from);
        ghost.setManaged(false);
        ghost.resize(start.getWidth(), start.getHeight());
        ghost.relocate(start.getMinX(), start.getMinY());
        host.getChildren().add(ghost);
        to.getProperties().put(GHOST_KEY, ghost);
        installSceneGuard(to);

        double sx = target.getWidth() / start.getWidth();
        double sy = target.getHeight() / start.getHeight();
        double tx = centerX(target) - centerX(start);
        double ty = centerY(target) - centerY(start);

        to.setOpacity(0.0);
        SpringAnimation.animate(to.opacityProperty(), 1.0, FLUID, null);
        boolean fromAttached = from.getScene() != null;
        if (fromAttached) {
            SpringAnimation.animate(from.opacityProperty(), 0.0, FLUID, null);
        }

        boolean[] done = {false};
        Runnable finish = () -> {
            if (done[0]) {
                return;
            }
            done[0] = true;
            SpringAnimation.animate(ghost.opacityProperty(), 0.0, SpringAnimation.GENTLE, () -> {
                SpringAnimation.stopTransforms(ghost);
                SpringAnimation.stop(ghost.opacityProperty());
                Pane ghostHost = ghost.getParent() instanceof Pane p ? p : null;
                if (ghostHost != null) {
                    ghostHost.getChildren().remove(ghost);
                }
                to.getProperties().remove(GHOST_KEY);
            });
            SpringAnimation.animate(to.opacityProperty(), 1.0, SpringAnimation.GENTLE, null);
            if (fromAttached) {
                SpringAnimation.animate(from.opacityProperty(), 1.0, SpringAnimation.GENTLE, null);
            }
        };
        SpringAnimation.animate(ghost.translateXProperty(), tx, FLUID, finish);
        SpringAnimation.animate(ghost.translateYProperty(), ty, FLUID, null);
        SpringAnimation.animate(ghost.scaleXProperty(), sx, FLUID, null);
        SpringAnimation.animate(ghost.scaleYProperty(), sy, FLUID, null);
    }


    public static void morphToBounds(Node glass, Bounds target) {
        requireFxThread("morphToBounds");
        if (glass == null || target == null || glass.getScene() == null || !usable(target)) {
            return;
        }
        Bounds current = glass.localToScene(glass.getLayoutBounds());
        if (!usable(current)) {
            return;
        }
        installSceneGuard(glass);
        SpringAnimation.animate(glass.translateXProperty(),
                centerX(target) - centerX(current), FLUID, null);
        SpringAnimation.animate(glass.translateYProperty(),
                centerY(target) - centerY(current), FLUID, null);
        SpringAnimation.animate(glass.scaleXProperty(),
                target.getWidth() / current.getWidth(), FLUID, null);
        SpringAnimation.animate(glass.scaleYProperty(),
                target.getHeight() / current.getHeight(), FLUID, null);
    }

    public static void resetMorph(Node glass) {
        requireFxThread("resetMorph");
        if (glass == null) {
            return;
        }
        cancelGhost(glass);
        stopMorphTransforms(glass);
        glass.setTranslateX(0);
        glass.setTranslateY(0);
        glass.setScaleX(1.0);
        glass.setScaleY(1.0);
        glass.setOpacity(1.0);
    }



    private static Pane hostOf(Node node) {
        if (node.getParent() instanceof Pane parent) {
            return parent;
        }
        return node.getScene().getRoot() instanceof Pane root ? root : null;
    }

    private static Bounds usableStartBounds(Node from) {
        if (from.getScene() != null) {
            Bounds inScene = from.localToScene(from.getLayoutBounds());
            return usable(inScene) ? inScene : null;
        }
        Object stashed = from.getProperties().get(LAST_SCENE_BOUNDS_KEY);
        return stashed instanceof Bounds bounds && usable(bounds) ? bounds : null;
    }

    private static Region buildGhost(M3GlassPane source) {
        Region ghost = new Region();
        ghost.getStyleClass().add("glass-morph-ghost");
        Color surface = ThemeColors.resolve(source, ColorRole.SURFACE_CONTAINER_HIGHEST);
        Color rim = ThemeColors.resolve(source, ColorRole.OUTLINE_VARIANT);
        double radius = Math.max(0, Math.min(source.getCornerRadius(), ShapeTokens.FULL));
        CornerRadii radii = new CornerRadii(radius);
        ghost.setBackground(new Background(new BackgroundFill(
                Color.color(surface.getRed(), surface.getGreen(), surface.getBlue(),
                        GHOST_FILL_ALPHA),
                radii, null)));
        ghost.setBorder(new Border(new BorderStroke(
                Color.color(rim.getRed(), rim.getGreen(), rim.getBlue(), GHOST_RIM_ALPHA),
                BorderStrokeStyle.SOLID, radii, new BorderWidths(1))));
        DropShadow shadow = new DropShadow();
        shadow.setRadius(GHOST_SHADOW_RADIUS);
        shadow.setOffsetY(GHOST_SHADOW_OFFSET_Y);
        shadow.setColor(Color.color(0, 0, 0, GHOST_SHADOW_OPACITY));
        ghost.setEffect(shadow);
        ghost.setMouseTransparent(true);
        return ghost;
    }

    private static void cancelGhost(Node target) {
        cancelGhost(target, false);
    }

    private static void cancelGhost(Node target, boolean deferRemoval) {
        Object previous = target.getProperties().remove(GHOST_KEY);
        if (previous instanceof Region oldGhost) {
            SpringAnimation.stopTransforms(oldGhost);
            SpringAnimation.stop(oldGhost.opacityProperty());
            oldGhost.setVisible(false);
            Runnable remove = () -> {
                if (oldGhost.getParent() instanceof Pane host) {
                    host.getChildren().remove(oldGhost);
                }
            };
            if (deferRemoval) {
                Platform.runLater(remove);
            } else {
                remove.run();
            }
        }
    }

    private static void stopMorphTransforms(Node node) {
        SpringAnimation.stop(node.translateXProperty());
        SpringAnimation.stop(node.translateYProperty());
        SpringAnimation.stop(node.scaleXProperty());
        SpringAnimation.stop(node.scaleYProperty());
        SpringAnimation.stop(node.opacityProperty());
    }

    private static void installSceneGuard(Node node) {
        if (node.getProperties().containsKey(SCENE_GUARD_KEY)) {
            return;
        }
        @SuppressWarnings("unchecked")
        ChangeListener<javafx.scene.Scene>[] guard = new ChangeListener[1];
        guard[0] = (obs, oldScene, newScene) -> {
            if (newScene == null) {
                node.getProperties().remove(SCENE_GUARD_KEY);
                node.sceneProperty().removeListener(guard[0]);
                cancelGhost(node, true);
                stopMorphTransforms(node);
                node.setTranslateX(0);
                node.setTranslateY(0);
                node.setScaleX(1.0);
                node.setScaleY(1.0);
                node.setOpacity(1.0);
            }
        };
        node.sceneProperty().addListener(guard[0]);
        node.getProperties().put(SCENE_GUARD_KEY, guard[0]);
    }

    private static double centerX(Bounds b) {
        return b.getMinX() + b.getWidth() / 2;
    }

    private static double centerY(Bounds b) {
        return b.getMinY() + b.getHeight() / 2;
    }

    private static boolean usable(Bounds b) {
        return b != null && b.getWidth() > 0 && b.getHeight() > 0
                && Double.isFinite(b.getMinX()) && Double.isFinite(b.getMinY())
                && Double.isFinite(b.getWidth()) && Double.isFinite(b.getHeight());
    }

    private static void requireFxThread(String operation) {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException(
                    "GlassMorph." + operation + " must be called on the JavaFX Application Thread");
        }
    }
}
