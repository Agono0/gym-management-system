package io.m3fx.controls.fab;

import io.m3fx.controls.icon.M3Icon;
import io.m3fx.core.token.MotionTokens;
import javafx.animation.FadeTransition;
import javafx.animation.RotateTransition;
import javafx.animation.TranslateTransition;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import java.util.ArrayList;
import java.util.List;

@SuppressWarnings("this-escape")
public class M3FabMenu extends StackPane {

    private static final String ROTATE_KEY = "m3fx.fab-rotate";

    private final M3Fab mainFab;
    private final VBox actionsBox = new VBox(12);
    private final List<M3Fab> actionFabs = new ArrayList<>();
    private final BooleanProperty expanded = new SimpleBooleanProperty(this, "expanded", false);

    public M3FabMenu() {
        this(M3Icon.symbol("add"));
    }

    public M3FabMenu(Node mainIcon) {
        mainFab = new M3Fab(mainIcon, FabSize.MEDIUM);
        mainFab.getStyleClass().add("m3-fab-menu-main");
        actionsBox.getStyleClass().add("m3-fab-menu-actions");
        actionsBox.setAlignment(Pos.BOTTOM_RIGHT);
        actionsBox.setSpacing(12);
        actionsBox.setVisible(false);
        getStyleClass().add("m3-fab-menu");
        StackPane.setAlignment(mainFab, Pos.BOTTOM_RIGHT);
        StackPane.setAlignment(actionsBox, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(actionsBox, new Insets(0, 0, 68, 0));
        getChildren().addAll(actionsBox, mainFab);
        mainFab.setOnAction(e -> toggle());
        expandedProperty().addListener((obs, oldV, isOpen) -> animate(isOpen));
        disableProperty().addListener((obs, was, now) -> propagateDisabled());
        mainFab.disableProperty().addListener((obs, was, now) -> propagateDisabled());
        propagateDisabled();
        setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE && isExpanded()) {
                collapse();
                e.consume();
            }
        });
    }

    public M3FabMenu addAction(String label, Node icon, Runnable handler) {
        M3Fab actionFab = new M3Fab(icon == null ? M3Icon.symbol("add") : icon, FabSize.SMALL);
        actionFab.getStyleClass().add("m3-fab-menu-action");
        actionFab.setAccessibleText(label);
        Label text = new Label(label == null ? "" : label);
        text.getStyleClass().add("m3-fab-menu-label");
        HBox row = new HBox(8, text, actionFab);
        row.setAlignment(Pos.CENTER_RIGHT);
        row.getStyleClass().add("m3-fab-menu-row");
        row.setCursor(javafx.scene.Cursor.HAND);
        row.addEventHandler(MouseEvent.MOUSE_CLICKED, e -> {
            if (!isInside(actionFab, e.getTarget()) && !actionFab.isDisabled()) {
                actionFab.fire();
                e.consume();
            }
        });
        actionFab.setOnAction(e -> {
            if (handler != null) {
                handler.run();
            }
            collapse();
        });
        actionFabs.add(actionFab);
        actionsBox.getChildren().add(row);
        actionFab.setDisable(isDisable() || mainFab.isDisable());
        return this;
    }

    private static boolean isInside(Node container, javafx.event.EventTarget target) {
        for (Node node = target instanceof Node n ? n : null; node != null; node = node.getParent()) {
            if (node == container) {
                return true;
            }
        }
        return false;
    }

    public M3FabMenu addAction(String label, String iconName, Runnable handler) {
        return addAction(label, iconName == null ? null : M3Icon.symbol(iconName), handler);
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

    public void toggle() {
        setExpanded(!isExpanded());
    }

    public void expand() {
        setExpanded(true);
    }

    public void collapse() {
        setExpanded(false);
    }

    private void propagateDisabled() {
        boolean off = isDisable() || mainFab.isDisable();
        for (M3Fab action : actionFabs) {
            action.setDisable(off);
        }
    }

    private void animate(boolean open) {
        Node graphic = mainFab.getGraphic();
        if (graphic != null) {
            Object oldRotate = graphic.getProperties().get(ROTATE_KEY);
            if (oldRotate instanceof RotateTransition running) {
                running.stop();
            }
            RotateTransition rotate =
                    new RotateTransition(Duration.millis(MotionTokens.DURATION_SHORT_3), graphic);
            rotate.setToAngle(open ? 45 : 0);
            rotate.setInterpolator(MotionTokens.emphasized());
            graphic.getProperties().put(ROTATE_KEY, rotate);
            rotate.play();
        }
        int count = actionsBox.getChildren().size();
        if (open) {
            actionsBox.setVisible(true);
        }
        for (int i = 0; i < count; i++) {
            Node row = actionsBox.getChildren().get(i);
            Object oldF = row.getProperties().get("m3fx.fab-fade");
            if (oldF instanceof FadeTransition running) running.stop();
            Object oldS = row.getProperties().get("m3fx.fab-slide");
            if (oldS instanceof TranslateTransition running) running.stop();

            int delay = open ? (count - 1 - i) * 45 : i * 20;
            int millis = open ? MotionTokens.DURATION_SHORT_4 : MotionTokens.DURATION_SHORT_2;
            FadeTransition fade = new FadeTransition(Duration.millis(millis), row);
            fade.setDelay(Duration.millis(delay));
            fade.setFromValue(open ? 0 : row.getOpacity());
            fade.setToValue(open ? 1 : 0);
            fade.setInterpolator(MotionTokens.emphasizedDecelerate());
            row.getProperties().put("m3fx.fab-fade", fade);

            TranslateTransition slide = new TranslateTransition(Duration.millis(millis), row);
            slide.setDelay(Duration.millis(delay));
            slide.setInterpolator(MotionTokens.emphasizedDecelerate());
            if (open) {
                slide.setFromY(20);
                slide.setToY(0);
            } else {
                slide.setFromY(row.getTranslateY());
                slide.setToY(12);
            }
            row.getProperties().put("m3fx.fab-slide", slide);

            if (!open && i == count - 1) {
                fade.setOnFinished(e -> actionsBox.setVisible(false));
            }
            fade.play();
            slide.play();
        }
        if (!open && count == 0) {
            actionsBox.setVisible(false);
        }
        if (open) {
            for (M3Fab action : actionFabs) {
                if (!action.isDisabled()) {
                    action.requestFocus();
                    break;
                }
            }
        } else {
            mainFab.requestFocus();
        }
    }
}
