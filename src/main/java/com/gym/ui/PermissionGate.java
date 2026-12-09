package com.gym.ui;

import com.gym.exception.PermissionDeniedException;
import com.gym.model.Permission;
import com.gym.model.StaffRole;
import com.gym.security.Permissions;
import javafx.scene.Node;
import javafx.scene.control.Control;
import javafx.scene.control.Tooltip;

/**
 * Disables a control the signed-in operator may not use, and says why on hover.
 *
 * <p>A hidden control reads as a missing feature at a desk, and the person on shift phones someone
 * instead of reading the screen; a disabled one with the reason attached tells them who to ask. The
 * DAO refuses the write anyway, so this is the courtesy, not the rule.
 */
public final class PermissionGate {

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
     * tooltip on a disabled button and the message after a refusal say the same thing.
     *
     * @param permission the action that is not allowed
     * @param needed the role that would be allowed
     * @param operator the role the operator has, or null when nobody is signed in
     * @return the line to show
     */
    public static String line(Permission permission, StaffRole needed, StaffRole operator) {
        String action = I18n.tr("permission.action." + permission.name());
        String required = I18n.tr("permission.role." + needed.name());
        String who = operator == null ? I18n.tr("permission.nobody")
                : I18n.tr("permission.role." + operator.name());
        return I18n.tr("permission.denied", required, action, who);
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
            if (control instanceof Control asControl) {
                asControl.setTooltip(new Tooltip(
                        line(permission, permission.minimumRole(), SessionContext.role())));
            }
        }
        return allowed;
    }
}
