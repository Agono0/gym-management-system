package io.m3fx.controls.overlay;

import javafx.scene.Node;
import javafx.scene.Scene;

public interface OverlayHost {

    void showModal(Node node);

    void hideModal();

    void showTransient(Node node);

    void hideTransient();

    void showAnchored(Node anchor, Node panel, Runnable onDismiss);

    void hideAnchored();

    void hide();

    boolean isShowing();

    Scene getScene();
}
