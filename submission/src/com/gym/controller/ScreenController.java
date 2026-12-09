package com.gym.controller;

import javafx.scene.Parent;

/**
 * Contract for Gym-OS screen controllers whose node tree is loaded from an FXML resource.
 *
 * <p>Every screen is a pair: an {@code .fxml} markup file under {@code /fxml/} describing the
 * node tree plus a controller whose {@code @FXML} fields are injected by {@code FXMLLoader}.
 * The controller's constructor loads that markup through
 * {@link FxmlSupport#load(Object, String)} and hands the loader {@code this}, so the constructor
 * stays the single entry point ({@link Screen} keeps creating controllers with
 * {@code Controller::new}) and the same node tree opens in Scene Builder. This interface exposes
 * the loaded root so the shell ({@link AppShellController}) and the samples gallery can mount a
 * screen.
 */
public interface ScreenController {

    /**
     * The root node this screen loaded from its FXML resource.
     * Available immediately after the constructor returns; never {@code null}.
     */
    Parent getRoot();
}
