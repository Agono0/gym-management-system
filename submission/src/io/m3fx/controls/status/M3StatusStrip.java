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

/**
 * One status message: a variant indicator, the message, an optional single action and a dismiss
 * button.
 *
 * <p>This is an ordinary node in the layout, not a layer over the window. Its host
 * {@link M3StatusBar} gives it a row of its own, so it covers nothing and cannot take a click, a
 * scroll or a key press away from the screen underneath. That is the whole point of the
 * component: the surface it replaces was an overlay, and an overlay that is stretched to the
 * scene and pick-on-bounds swallows every click in the window while it is on screen.
 *
 * <p>It keeps the M3 snackbar's message shape (one line of text plus at most one action, see
 * <a href="https://m3.material.io/components/snackbar/overview">M3 snackbar</a>) but reads as part
 * of the page rather than floating above it: surface-container roles instead of inverse-surface,
 * so the strip holds its contrast in both the light and the dark theme.
 *
 * <p>Scene Builder and FXML friendly: public no-arg constructor and a setter for every property.
 *
 * <p>Must be built and changed on the JavaFX Application Thread.
 */
public class M3StatusStrip extends HBox {

    /** Tone of the message; it picks the strip's colour roles and its indicator colour. */
    public enum Variant {
        /** Neutral information. The default: a routine confirmation is not an alarm. */
        INFO("m3-status-strip-info"),
        /** The action succeeded. */
        SUCCESS("m3-status-strip-success"),
        /** The action failed; the message says what failed and why. */
        ERROR("m3-status-strip-error");

        private final String styleClass;

        Variant(String styleClass) {
            this.styleClass = styleClass;
        }

        /**
         * The style class that carries this variant's colours.
         *
         * @return the variant's style class
         */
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

    /** Creates an empty info strip; {@link #setMessage(String)} fills it. */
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
        // Escape only arrives while a control inside the strip has focus (the strip never asks
        // for focus itself), so this cannot steal the key from the screen.
        setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                e.consume();
                dismiss();
            }
        });
        applyVariantClass();
    }

    /**
     * Sets the message text.
     *
     * @param text the message, may be {@code null} for an empty strip
     */
    public final void setMessage(String text) {
        message.setText(text == null ? "" : text);
        setAccessibleText(message.getText());
    }

    /**
     * Returns the message text.
     *
     * @return the message text, never {@code null}
     */
    public final String getMessage() {
        return message.getText();
    }

    /**
     * Sets the tone of the message.
     *
     * @param variant the variant, {@code null} means {@link Variant#INFO}
     */
    public final void setVariant(Variant variant) {
        this.variant = variant == null ? Variant.INFO : variant;
        applyVariantClass();
    }

    /**
     * Returns the tone of the message.
     *
     * @return the variant, never {@code null}
     */
    public final Variant getVariant() {
        return variant;
    }

    /**
     * Sets the optional action label; {@code null} or empty hides the action.
     *
     * @param text the action label
     */
    public final void setActionText(String text) {
        boolean hasAction = text != null && !text.isEmpty();
        action.setText(hasAction ? text : "");
        action.setVisible(hasAction);
        action.setManaged(hasAction);
    }

    /**
     * Returns the action label.
     *
     * @return the action label, or {@code null} when the strip has no action
     */
    public final String getActionText() {
        return action.isManaged() ? action.getText() : null;
    }

    /**
     * Sets the handler the action runs before the strip dismisses itself.
     *
     * @param handler the action handler, may be {@code null}
     */
    public final void setOnAction(Runnable handler) {
        this.actionHandler = handler;
    }

    /**
     * Sets the handler that dismisses the strip (the dismiss button, the action and Escape all
     * route through it, so the host owns the queue and the timers).
     *
     * @param handler the dismiss handler, may be {@code null}
     */
    public final void setOnDismiss(Runnable handler) {
        this.dismissHandler = handler;
    }

    /** Dismisses through the host that owns this strip. */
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

    /** The message label (test seam). */
    final Label messageLabelForTesting() {
        return message;
    }

    /** The action button (test seam). */
    final Button actionButtonForTesting() {
        return action;
    }

    /** The dismiss button (test seam). */
    final Button dismissButtonForTesting() {
        return close;
    }

    /** The variant indicator (test seam). */
    final Region indicatorForTesting() {
        return indicator;
    }
}
