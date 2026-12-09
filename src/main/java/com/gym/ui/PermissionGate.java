package com.gym.ui;

import com.gym.exception.PermissionDeniedException;
import com.gym.model.Permission;
import com.gym.model.StaffRole;
import com.gym.security.Permissions;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Control;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseEvent;

/**
 * Disables a control the signed-in operator may not use, and says why on hover.
 *
 * <p>A hidden control reads as a missing feature at a desk, and the person on shift phones someone
 * instead of reading the screen; a disabled one that explains itself tells them who to ask. The DAO
 * refuses the write anyway, so this is the courtesy, not the rule.
 *
 * <p>The reason cannot be an ordinary {@code Tooltip} on the control: a disabled node in JavaFX
 * takes no pointer events, so a tooltip attached to it never shows and the courtesy is invisible in
 * the running app while reading perfectly in a test that only asks whether a tooltip is attached.
 * The reason therefore lives on a tooltip of its own that the gate shows from the parent's pointer
 * events, only while the pointer is inside the disabled control's own bounds, so nothing is covered
 * and no clicks are taken from a control the matrix allows.
 */
public final class PermissionGate {

    /** Where the reason for a gated control is kept, so a second call does not install a second. */
    private static final String REASON = "gym.permission.reason";

    private PermissionGate() {
    }

    /**
     * The operator's own language for a refusal, built from the action and the role the exception
     * carries rather than from its English sentence. Anything else is shown as it is.
     *
     * @param error the failure a screen is about to report
     * @return the line to show
     */
    public static String message(Throwable error) {
        if (error instanceof PermissionDeniedException denied && denied.permission() != null) {
            return line(denied.permission(), denied.requiredRole(), denied.operatorRole());
        }
        return error.getMessage() == null ? error.toString() : error.getMessage();
    }

    /**
     * The operator's own language for one refusal, built from the action and the role, so the
     * reason on a disabled button and the message after a refusal say the same thing.
     *
     * @param permission the action that is not allowed
     * @param needed the role that would be allowed
     * @param operator the role the operator has, or null when nobody is signed in
     * @return the line to show
     */
    public static String line(Permission permission, StaffRole needed, StaffRole operator) {
        String action = I18n.tr("permission.action." + permission.name());
        String required = I18n.tr("permission.role." + needed.name());
        if (operator == null) {
            return I18n.tr("permission.denied.nobody", required, action);
        }
        return I18n.tr("permission.denied", required, action,
                I18n.tr("permission.role." + operator.name()));
    }

    /**
     * Sets a control's disabled state from two reasons instead of one: the screen's own condition,
     * which may narrow what is offered, and the matrix, which is the floor. The matrix can only
     * take an action away and never give one back, so a line of screen code that runs later cannot
     * hand an operator something the matrix forbids.
     *
     * @param control the control that performs the action
     * @param permission the action it performs
     * @param narrowed the screen's own reason to disable it, if it has one
     */
    public static void setDisabled(Node control, Permission permission, boolean narrowed) {
        if (control == null) {
            return;
        }
        control.setDisable(narrowed || !Permissions.allows(permission));
    }

    /**
     * Applies the gate to one control.
     *
     * @param control the control that performs the action
     * @param permission the action it performs
     * @return whether the operator may use it
     */
    public static boolean apply(Node control, Permission permission) {
        if (control == null) {
            return true;
        }
        boolean allowed = Permissions.allows(permission);
        if (!allowed) {
            control.setDisable(true);
            installReason(control,
                    line(permission, permission.minimumRole(), SessionContext.role()));
        }
        return allowed;
    }

    /**
     * The reason a gated control shows on hover, or null when the matrix allows it. Exposed for the
     * test that hovers the control and asks whether the popup is really on screen.
     *
     * @param control the control the gate was applied to
     * @return the tooltip the gate shows, or null
     */
    static Tooltip reasonFor(Node control) {
        Object reason = control == null ? null : control.getProperties().get(REASON);
        return reason instanceof Tooltip tooltip ? tooltip : null;
    }

    /** Installs one hover reason per control, however many times the gate is applied. */
    private static void installReason(Node control, String reason) {
        if (!(control instanceof Control)) {
            return;
        }
        Tooltip existing = reasonFor(control);
        if (existing != null) {
            existing.setText(reason);
            return;
        }
        Tooltip tooltip = new Tooltip(reason);
        tooltip.setAutoHide(true);
        control.getProperties().put(REASON, tooltip);
        Runnable attach = () -> attachToParent(control, tooltip);
        if (control.getParent() != null) {
            attach.run();
        } else {
            // A control built before it is added to a screen has no parent yet; the gate waits for
            // one rather than leaving the reason unreachable.
            control.parentProperty().addListener((obs, old, parent) -> {
                if (parent != null) {
                    attach.run();
                }
            });
        }
    }

    private static void attachToParent(Node control, Tooltip tooltip) {
        Parent parent = control.getParent();
        if (parent == null || parent.getProperties().containsKey(REASON + ".attached." + control.hashCode())) {
            return;
        }
        parent.getProperties().put(REASON + ".attached." + control.hashCode(), Boolean.TRUE);
        parent.addEventHandler(MouseEvent.MOUSE_MOVED, event -> showWhileOver(control, tooltip, event));
        parent.addEventHandler(MouseEvent.MOUSE_EXITED, event -> tooltip.hide());
    }

    /**
     * Shows the reason only while the pointer is inside the control itself, so a sibling control is
     * never covered by another control's reason, and hides it the moment the control is usable.
     */
    private static void showWhileOver(Node control, Tooltip tooltip, MouseEvent event) {
        if (!control.isDisabled() || !control.isVisible()) {
            tooltip.hide();
            return;
        }
        Bounds bounds = control.localToScene(control.getBoundsInLocal());
        if (bounds.contains(event.getSceneX(), event.getSceneY())) {
            if (!tooltip.isShowing()) {
                tooltip.show(control, event.getScreenX() + 12, event.getScreenY() + 12);
            }
        } else if (tooltip.isShowing()) {
            tooltip.hide();
        }
    }
}
