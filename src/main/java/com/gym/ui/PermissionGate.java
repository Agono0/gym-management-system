package com.gym.ui;

import com.gym.exception.PermissionDeniedException;
import com.gym.model.Permission;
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
            String action = I18n.tr("permission.action." + denied.permission().name());
            String needed = I18n.tr("permission.role." + denied.requiredRole().name());
            String who = denied.operatorRole() == null ? I18n.tr("permission.nobody")
                    : I18n.tr("permission.role." + denied.operatorRole().name());
            return I18n.tr("permission.denied", needed, action, who);
        }
        return error.getMessage() == null ? error.toString() : error.getMessage();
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
                        Permissions.denial(permission, SessionContext.role())));
            }
        }
        return allowed;
    }
}
