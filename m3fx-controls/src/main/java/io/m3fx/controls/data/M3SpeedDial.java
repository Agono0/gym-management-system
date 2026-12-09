package io.m3fx.controls.data;

import io.m3fx.controls.common.M3ControlText;
import io.m3fx.controls.fab.FabSize;
import io.m3fx.controls.fab.M3Fab;
import io.m3fx.controls.icon.M3Icon;
import io.m3fx.controls.iconbutton.IconButtonVariant;
import io.m3fx.controls.iconbutton.M3IconButton;
import io.m3fx.controls.internal.SpringAnimation;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.transform.Rotate;

import java.util.ArrayList;
import java.util.List;

@SuppressWarnings("this-escape")
public class M3SpeedDial extends StackPane {

    private static final double DIAL_PANE_SIZE = 48.0;

    private static final double FAB_SIZE = 56.0;

    private static final int STAGGER_MILLIS = io.m3fx.core.token.MotionTokens.DURATION_SHORT_1;

    public static class ActionItem {
        private final String label;
        private final Node icon;
        private final Runnable onAction;
        private boolean enabled = true;

        public ActionItem(String label, Node icon, Runnable onAction) {
            this.label = label;
            this.icon = icon;
            this.onAction = onAction;
        }

        public String getLabel() { return label; }

        public Node getIcon() { return icon; }

        public Runnable getOnAction() { return onAction; }

        public boolean isEnabled() { return enabled; }

        public void setEnabled(boolean enabled) { this.enabled = enabled; }
    }

    private final BooleanProperty expanded = new SimpleBooleanProperty(this, "expanded", false);
    private final DoubleProperty dialRadius = new SimpleDoubleProperty(this, "dialRadius", 80.0);

    private final List<ActionItem> actions = new ArrayList<>();
    private final List<javafx.animation.PauseTransition> pendingStaggers = new ArrayList<>();
    private final Pane dialPane = new Pane();
    private final M3Fab triggerButton;
    private final Rotate triggerRotate = new Rotate(0, FAB_SIZE / 2.0, FAB_SIZE / 2.0);

    public M3SpeedDial() {
        getStyleClass().add("m3-speed-dial");
        setAlignment(Pos.CENTER);
        setMaxSize(USE_PREF_SIZE, USE_PREF_SIZE);
        setPickOnBounds(false);

        dialPane.setPickOnBounds(false);
        dialPane.setPrefSize(DIAL_PANE_SIZE, DIAL_PANE_SIZE);
        dialPane.setMaxSize(USE_PREF_SIZE, USE_PREF_SIZE);

        triggerButton = new M3Fab(M3Icon.symbol("add"), FabSize.MEDIUM);
        triggerButton.setAccessibleText(
                M3ControlText.text("control.speedDial.expand", "Expand Speed Dial"));
        triggerButton.getTransforms().add(triggerRotate);
        triggerButton.setOnAction(e -> setExpanded(!isExpanded()));

        getChildren().addAll(dialPane, triggerButton);

        expandedProperty().addListener((obs, o, exp) -> animateDial(exp));

        addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.ESCAPE && isExpanded()) {
                setExpanded(false);
                e.consume();
            }
        });

        sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene == null) {
                cancelDialMotion();
                snapDialToRest();
            }
        });
    }

    private void cancelDialMotion() {
        for (javafx.animation.PauseTransition pending : pendingStaggers) {
            pending.stop();
        }
        pendingStaggers.clear();
        SpringAnimation.stop(triggerRotate.angleProperty());
        for (Node btn : dialPane.getChildren()) {
            SpringAnimation.stopTransforms(btn);
            SpringAnimation.stop(btn.opacityProperty());
        }
    }

    private void snapDialToRest() {
        boolean open = isExpanded();
        int n = actions.size();
        double radius = getDialRadius();
        double startAngle = Math.PI;
        double endAngle = 2 * Math.PI;
        double step = n > 1 ? (endAngle - startAngle) / (n - 1) : 0;
        for (int i = 0; i < n && i < dialPane.getChildren().size(); i++) {
            Node btn = dialPane.getChildren().get(i);
            double angle = n == 1 ? (3 * Math.PI / 2) : (startAngle + i * step);
            btn.setTranslateX(open ? radius * Math.cos(angle) : 0);
            btn.setTranslateY(open ? radius * Math.sin(angle) : 0);
            btn.setScaleX(open ? 1.0 : 0.0);
            btn.setScaleY(open ? 1.0 : 0.0);
            btn.setOpacity(open ? 1.0 : 0.0);
            btn.setVisible(open);
        }
        triggerRotate.setAngle(open ? 45.0 : 0.0);
        triggerButton.setAccessibleText(open
                ? M3ControlText.text("control.speedDial.collapse", "Collapse Speed Dial")
                : M3ControlText.text("control.speedDial.expand", "Expand Speed Dial"));
    }

    public BooleanProperty expandedProperty() {
        return expanded;
    }

    public boolean isExpanded() {
        return expanded.get();
    }

    public void setExpanded(boolean expanded) {
        this.expanded.set(expanded);
    }

    public DoubleProperty dialRadiusProperty() {
        return dialRadius;
    }

    public double getDialRadius() {
        return dialRadius.get();
    }

    public void setDialRadius(double radius) {
        this.dialRadius.set(radius);
    }

    public void addAction(String label, Node icon, Runnable onAction) {
        actions.add(new ActionItem(label, icon, onAction));
        rebuildActionButtons();
    }

    public void setActionEnabled(int index, boolean enabled) {
        if (index < 0 || index >= actions.size()) {
            return;
        }
        actions.get(index).setEnabled(enabled);
        if (index < dialPane.getChildren().size()) {
            dialPane.getChildren().get(index).setDisable(!enabled);
        }
    }

    private void rebuildActionButtons() {
        dialPane.getChildren().clear();
        int n = actions.size();
        if (n == 0) return;

        for (ActionItem item : actions) {
            M3IconButton btn = new M3IconButton(item.getIcon(), IconButtonVariant.TONAL);
            btn.setAccessibleText(item.getLabel());
            btn.setDisable(!item.isEnabled());
            btn.setOnAction(e -> {
                if (item.getOnAction() != null) {
                    item.getOnAction().run();
                }
                setExpanded(false);
            });

            btn.setTranslateX(0);
            btn.setTranslateY(0);
            btn.setScaleX(0.0);
            btn.setScaleY(0.0);
            btn.setOpacity(0.0);
            btn.setVisible(false);

            dialPane.getChildren().add(btn);
        }
    }

    private void animateDial(boolean open) {
        double targetAngle = open ? 45.0 : 0.0;
        triggerButton.setAccessibleText(open
                ? M3ControlText.text("control.speedDial.collapse", "Collapse Speed Dial")
                : M3ControlText.text("control.speedDial.expand", "Expand Speed Dial"));
        SpringAnimation.animate(triggerRotate.angleProperty(), targetAngle, SpringAnimation.BOUNCY, null);

        int n = actions.size();
        if (n == 0) return;

        for (javafx.animation.PauseTransition pending : pendingStaggers) {
            pending.stop();
        }
        pendingStaggers.clear();

        double radius = getDialRadius();

        double startAngle = Math.PI;
        double endAngle = 2 * Math.PI;
        double step = n > 1 ? (endAngle - startAngle) / (n - 1) : 0;

        for (int i = 0; i < n && i < dialPane.getChildren().size(); i++) {
            Node btn = dialPane.getChildren().get(i);
            double angle = n == 1 ? (3 * Math.PI / 2) : (startAngle + i * step);

            double targetX = open ? radius * Math.cos(angle) : 0;
            double targetY = open ? radius * Math.sin(angle) : 0;

            btn.setVisible(true);

            int order = open ? i : (n - 1 - i);
            if (order == 0) {
                animateItem(btn, targetX, targetY, open);
            } else {
                javafx.animation.PauseTransition stagger =
                        new javafx.animation.PauseTransition(javafx.util.Duration.millis(order * STAGGER_MILLIS));
                stagger.setOnFinished(e -> animateItem(btn, targetX, targetY, open));
                pendingStaggers.add(stagger);
                stagger.play();
            }
        }
    }

    private static void animateItem(Node btn, double targetX, double targetY, boolean open) {
        SpringAnimation.animate(btn.translateXProperty(), targetX, SpringAnimation.BOUNCY, null);
        SpringAnimation.animate(btn.translateYProperty(), targetY, SpringAnimation.BOUNCY, null);
        SpringAnimation.animate(btn.scaleXProperty(), open ? 1.0 : 0.0, SpringAnimation.BOUNCY, null);
        SpringAnimation.animate(btn.scaleYProperty(), open ? 1.0 : 0.0, SpringAnimation.BOUNCY, null);
        SpringAnimation.animate(btn.opacityProperty(), open ? 1.0 : 0.0, SpringAnimation.FAST, () -> {
            if (!open) btn.setVisible(false);
        });
    }
}

