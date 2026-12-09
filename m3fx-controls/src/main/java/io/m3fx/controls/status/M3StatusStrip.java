package io.m3fx.controls.status;

import io.m3fx.controls.common.M3ControlText;
import io.m3fx.controls.common.M3Tooltip;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

public class M3StatusStrip extends HBox {

    public enum Variant {
        INFO("m3-status-strip-info"),
        SUCCESS("m3-status-strip-success"),
        ERROR("m3-status-strip-error");

        private final String styleClass;

        Variant(String styleClass) {
            this.styleClass = styleClass;
        }

        public String styleClass() {
            return styleClass;
        }
    }

    private final Region indicator = new Region();
    private final Label message = new Label();
    private final Button action = new Button();
    private final Button close = new Button("\u2715");
    private Variant variant = Variant.INFO;
    private Runnable actionHandler;
    private Runnable dismissHandler;

    public M3StatusStrip() {
        getStyleClass().add("m3-status-strip");
        setAlignment(Pos.CENTER_LEFT);
        setFocusTraversable(false);
        indicator.getStyleClass().add("m3-status-strip-indicator");
        message.getStyleClass().add("m3-status-strip-text");
        message.setWrapText(true);
        HBox.setHgrow(message, Priority.ALWAYS);
        action.getStyleClass().add("m3-status-strip-action");
        action.setVisible(false);
        action.setManaged(false);
        action.setOnAction(e -> {
            Runnable handler = actionHandler;
            if (handler != null) {
                handler.run();
            }
            dismiss();
        });
        close.getStyleClass().add("m3-status-strip-close");
        String dismiss = M3ControlText.text("control.statusStrip.dismiss", "Dismiss");
        close.setAccessibleText(dismiss);
        M3Tooltip.installIfAbsent(close, dismiss);
        close.setOnAction(e -> dismiss());
        getChildren().addAll(indicator, message, action, close);
        setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                e.consume();
                dismiss();
            }
        });
        applyVariantClass();
    }

    public final void setMessage(String text) {
        message.setText(text == null ? "" : text);
        setAccessibleText(message.getText());
    }

    public final String getMessage() {
        return message.getText();
    }

    public final void setVariant(Variant variant) {
        this.variant = variant == null ? Variant.INFO : variant;
        applyVariantClass();
    }

    public final Variant getVariant() {
        return variant;
    }

    public final void setActionText(String text) {
        boolean hasAction = text != null && !text.isEmpty();
        action.setText(hasAction ? text : "");
        action.setVisible(hasAction);
        action.setManaged(hasAction);
    }

    public final String getActionText() {
        return action.isManaged() ? action.getText() : null;
    }

    public final void setOnAction(Runnable handler) {
        this.actionHandler = handler;
    }

    public final void setOnDismiss(Runnable handler) {
        this.dismissHandler = handler;
    }

    public final void dismiss() {
        Runnable handler = dismissHandler;
        if (handler != null) {
            handler.run();
        }
    }

    private void applyVariantClass() {
        for (Variant candidate : Variant.values()) {
            getStyleClass().remove(candidate.styleClass());
        }
        getStyleClass().add(variant.styleClass());
    }

    final Label messageLabelForTesting() {
        return message;
    }

    final Button actionButtonForTesting() {
        return action;
    }

    final Button dismissButtonForTesting() {
        return close;
    }

    final Region indicatorForTesting() {
        return indicator;
    }
}
