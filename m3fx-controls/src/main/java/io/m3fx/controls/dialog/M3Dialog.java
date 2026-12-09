package io.m3fx.controls.dialog;

import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.overlay.OverlayHost;
import io.m3fx.core.token.MotionTokens;
import javafx.animation.FadeTransition;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

@SuppressWarnings("this-escape")
public class M3Dialog extends VBox {

    private final Label iconLabel = new Label();
    private final Label titleLabel = new Label();
    private final VBox contentBox = new VBox();
    private final HBox actionsBox = new HBox(8);

    private OverlayHost host;
    private Node previousFocus;
    private FadeTransition exitTransition;
    private final ObjectProperty<Runnable> defaultAction =
            new SimpleObjectProperty<>(this, "defaultAction");

    public M3Dialog() {
        getStyleClass().add("m3-dialog");
        iconLabel.getStyleClass().add("m3-dialog-icon");
        iconLabel.setVisible(false);
        iconLabel.setManaged(false);
        titleLabel.getStyleClass().add("m3-dialog-title");
        contentBox.getStyleClass().add("m3-dialog-content");
        actionsBox.getStyleClass().add("m3-dialog-actions");
        setPadding(new Insets(24));
        setSpacing(16);
        setMinWidth(280);
        setMaxWidth(560);
        setMaxHeight(USE_PREF_SIZE);
        getChildren().addAll(iconLabel, titleLabel, contentBox, actionsBox);
        actionsBox.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
        addEventHandler(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE && host != null) {
                e.consume();
                hide();
            }
        });
        addEventHandler(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ENTER && !e.isConsumed()) {
                Scene scene = getScene();
                Node focusOwner = scene != null ? scene.getFocusOwner() : null;
                if (focusOwner instanceof TextInputControl) {
                    return;
                }
                Runnable action = defaultAction.get();
                if (action != null) {
                    e.consume();
                    action.run();
                }
            }
        });
        sceneProperty().addListener((obs, oldV, scene) -> {
            if (scene == null && host != null) {
                host = null;
                restoreFocus();
            }
        });
    }

    public static M3Dialog basic(String title, Node content, M3Button... actions) {
        M3Dialog dialog = new M3Dialog();
        dialog.setTitle(title);
        if (content != null) {
            dialog.setContent(content);
        }
        if (actions != null) {
            dialog.getActionsBox().getChildren().addAll(actions);
        }
        return dialog;
    }

    public void setTitle(String title) {
        titleLabel.setText(title == null ? "" : title);
        setAccessibleText(title);
    }

    public void setIcon(Node icon) {
        iconLabel.setGraphic(icon);
        iconLabel.setVisible(icon != null);
        iconLabel.setManaged(icon != null);
    }

    private final ObjectProperty<Node> content = new SimpleObjectProperty<>(this, "content");

    public ObjectProperty<Node> contentProperty() {
        return content;
    }

    public Node getContent() {
        return content.get();
    }

    public void setContent(Node content) {
        this.content.set(content);
        contentBox.getChildren().setAll(content);
    }

    public HBox getActionsBox() {
        return actionsBox;
    }

    public void setFullscreen(boolean fullscreen) {
        pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("fullscreen"), fullscreen);
        if (fullscreen) {
            setMaxWidth(Double.MAX_VALUE);
            setMaxHeight(Double.MAX_VALUE);
        } else {
            setMaxWidth(560);
            setMaxHeight(USE_PREF_SIZE);
        }
    }

    public void showIn(OverlayHost layer) {
        if (exitTransition != null) {
            exitTransition.stop();
            exitTransition = null;
        }
        setOpacity(1);
        Scene scene = layer.getScene();
        previousFocus = scene != null ? scene.getFocusOwner() : null;
        this.host = layer;
        layer.showModal(this);
        focusFirstControl();
    }

    public void hide() {
        if (host == null) {
            return;
        }
        OverlayHost layer = host;
        host = null;
        if (getScene() == null) {
            layer.hideModal();
            restoreFocus();
            return;
        }
        exitTransition = new FadeTransition(Duration.millis(MotionTokens.DURATION_SHORT_4), this);
        exitTransition.setToValue(0);
        exitTransition.setInterpolator(MotionTokens.emphasizedAccelerate());
        exitTransition.setOnFinished(e -> {
            exitTransition = null;
            layer.hideModal();
            setOpacity(1);
            restoreFocus();
        });
        exitTransition.play();
    }

    private void restoreFocus() {
        Node owner = previousFocus;
        previousFocus = null;
        if (owner != null && owner.getScene() != null) {
            owner.requestFocus();
        }
    }

    private void focusFirstControl() {
        Node target = firstFocusable(contentBox);
        if (target == null) {
            target = firstFocusable(actionsBox);
        }
        if (target != null) {
            target.requestFocus();
        }
    }

    private static Node firstFocusable(Node node) {
        if (node == null || !node.isVisible() || !node.isManaged()) {
            return null;
        }
        if (node instanceof Pane pane) {
            for (Node child : pane.getChildren()) {
                Node found = firstFocusable(child);
                if (found != null) {
                    return found;
                }
            }
            return null;
        }
        return !node.isDisabled() && node.isFocusTraversable() ? node : null;
    }

    public ObjectProperty<Runnable> defaultActionProperty() {
        return defaultAction;
    }

    public Runnable getDefaultAction() {
        return defaultAction.get();
    }

    public void setDefaultAction(Runnable action) {
        defaultAction.set(action);
    }
}
