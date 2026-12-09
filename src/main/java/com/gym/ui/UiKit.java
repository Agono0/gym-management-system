package com.gym.ui;

import io.m3fx.controls.M3Stylesheets;
import io.m3fx.controls.button.ButtonVariant;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.dialog.M3Dialog;
import io.m3fx.controls.icon.M3Icon;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.progress.M3CircularProgress;
import io.m3fx.core.theme.ColorRole;
import io.m3fx.core.theme.M3Theme;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.TextAlignment;

public final class UiKit {

    private UiKit() {
    }

    public static Node findById(Parent parent, String id) {
        if (id.equals(parent.getId())) {
            return parent;
        }
        for (Node child : parent.getChildrenUnmodifiable()) {
            if (id.equals(child.getId())) {
                return child;
            }
            if (child instanceof Parent childParent) {
                Node found = findById(childParent, id);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    public static M3Overlay installFeedback(Pane root) {
        M3Overlay overlay = new M3Overlay();
        root.getChildren().add(overlay);
        Dialogs.keepWheelOffThePage(overlay);
        return overlay;
    }

    public static void confirmDialog(M3Overlay overlay, String title, String body,
                                     String confirmLabel, String cancelLabel, Runnable onConfirm) {
        M3Button cancel = M3Button.text(cancelLabel);
        M3Button confirm = M3Button.text(confirmLabel);
        Label bodyLabel = new Label(body);
        bodyLabel.setWrapText(true);
        M3Dialog dialog = M3Dialog.basic(title, bodyLabel, cancel, confirm);
        dialog.setDefaultAction(confirm::activate);
        confirm.setOnAction(e -> {
            dialog.hide();
            onConfirm.run();
        });
        cancel.setOnAction(e -> dialog.hide());
        Dialogs.show(overlay, dialog, Dialogs.Dismiss.EXPLICIT);
    }

    public static VBox emptyState(String message, String actionLabel, Runnable action) {
        M3Button actionButton = actionLabel == null ? null : M3Button.text(actionLabel);
        if (actionButton != null) {
            actionButton.setOnAction(e -> action.run());
        }
        return statePane(M3Icon.symbol("group"), message, actionButton);
    }

    public static VBox errorState(String cause, Runnable retry) {
        M3Button retryButton = new M3Button(I18n.tr("ui.state.retry"), ButtonVariant.FILLED);
        retryButton.setGraphic(M3Icon.symbol("refresh"));
        retryButton.setOnAction(e -> retry.run());
        return statePane(M3Icon.symbol("info"),
                I18n.tr("ui.state.error", cause), retryButton);
    }

    public static VBox restrictedState(String title, String message) {
        Label headline = new Label(title);
        headline.getStyleClass().add("m3-list-headline");
        headline.setWrapText(true);
        headline.setTextAlignment(TextAlignment.CENTER);
        VBox pane = statePane(M3Icon.symbol("lock"), message, null);
        pane.getChildren().add(1, headline);
        return pane;
    }

    public static VBox loadingState() {
        M3CircularProgress spinner = new M3CircularProgress();
        Label caption = new Label(I18n.tr("ui.state.loading"));
        caption.getStyleClass().add("m3-list-supporting");
        VBox pane = new VBox(16, spinner, caption);
        pane.setAlignment(Pos.CENTER);
        return pane;
    }

    private static VBox statePane(Node icon, String message, M3Button action) {
        Label text = new Label(message);
        text.setWrapText(true);
        text.getStyleClass().add("m3-list-supporting");
        text.setTextAlignment(TextAlignment.CENTER);
        VBox pane = new VBox(12, icon, text);
        if (action != null) {
            pane.getChildren().add(action);
        }
        pane.setAlignment(Pos.CENTER);
        pane.setPadding(new Insets(24));
        VBox.setVgrow(pane, Priority.ALWAYS);
        pane.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        return pane;
    }

    public static HBox formRow(String labelText, Node field) {
        Label label = new Label(labelText);
        label.getStyleClass().add("m3-list-supporting");
        label.setMinWidth(120);
        label.setMaxWidth(120);
        if (field instanceof Region region) {
            HBox.setHgrow(region, Priority.ALWAYS);
        }
        HBox row = new HBox(12, label, field);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    public static Color lookedUpColor(Node context, String cssVariable) {
        if (context.getScene() == null
                || context.getScene().getRoot() == null
                || !(context.getScene().getRoot() instanceof Pane sceneRoot)
                || !Platform.isFxApplicationThread()) {
            return null;
        }
        Region probe = new Region();
        probe.setStyle("-fx-background-color: " + cssVariable + ";");
        try {
            sceneRoot.getChildren().add(probe);
            probe.applyCss();
            if (probe.getBackground() == null || probe.getBackground().getFills().isEmpty()
                    || !(probe.getBackground().getFills().get(0).getFill() instanceof Color color)) {
                return null;
            }
            return color;
        } finally {
            sceneRoot.getChildren().remove(probe);
        }
    }

    public static Color themeRole(ColorRole role) {
        M3Theme theme = M3Stylesheets.getLatestTheme();
        if (theme == null) {
            theme = M3Theme.baseline(true);
        }
        return theme.get(role);
    }
}
