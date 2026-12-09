package io.m3fx.controls.sheet;

import io.m3fx.controls.overlay.OverlayLayer;
import io.m3fx.core.token.MotionTokens;
import javafx.animation.FadeTransition;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

@SuppressWarnings("this-escape")
public class M3SideSheet extends VBox {

    private final BooleanProperty modal = new SimpleBooleanProperty(this, "modal", false);
    private final VBox contentBox = new VBox(12);

    private OverlayLayer host;
    private Node previousFocus;
    private FadeTransition exitTransition;

    public M3SideSheet() {
        getStyleClass().add("m3-side-sheet");
        contentBox.getStyleClass().add("m3-side-sheet-content");
        setPadding(new Insets(16));
        setSpacing(12);
        setMinWidth(256);
        setPrefWidth(320);
        getChildren().add(contentBox);
        modalProperty().addListener((obs, oldV, isModal) ->
                pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("modal"), isModal));
        addEventHandler(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE && host != null) {
                e.consume();
                hide();
            }
        });
        sceneProperty().addListener((obs, oldV, scene) -> {
            if (scene == null && host != null) {
                host = null;
                restoreFocus();
            }
        });
    }

    public BooleanProperty modalProperty() {
        return modal;
    }

    public boolean isModal() {
        return modal.get();
    }

    public void setModal(boolean modal) {
        this.modal.set(modal);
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

    public void showIn(io.m3fx.controls.overlay.OverlayLayer layer) {
        if (exitTransition != null) {
            exitTransition.stop();
            exitTransition = null;
        }
        setOpacity(1);
        Scene scene = layer.getScene();
        previousFocus = scene != null ? scene.getFocusOwner() : null;
        this.host = layer;
        setModal(true);
        layer.showModal(this);
        javafx.scene.layout.StackPane.setAlignment(this, javafx.geometry.Pos.CENTER_RIGHT);
    }

    public void hide() {
        if (host == null) {
            return;
        }
        OverlayLayer layer = host;
        host = null;
        if (getScene() == null) {
            layer.hideModal();
            restoreFocus();
            return;
        }
        exitTransition =
                new FadeTransition(Duration.millis(MotionTokens.DURATION_SHORT_4), this);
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
}
