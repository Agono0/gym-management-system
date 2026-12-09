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

public final class PermissionGate {

    private static final String REASON = "gym.permission.reason";

    private PermissionGate() {
    }

    public static String message(Throwable error) {
        if (error instanceof PermissionDeniedException denied && denied.permission() != null) {
            return line(denied.permission(), denied.requiredRole(), denied.operatorRole());
        }
        return error.getMessage() == null ? error.toString() : error.getMessage();
    }

    public static String line(Permission permission, StaffRole needed, StaffRole operator) {
        String action = I18n.tr("permission.action." + permission.name());
        String required = I18n.tr("permission.role." + needed.name());
        if (operator == null) {
            return I18n.tr("permission.denied.nobody", required, action);
        }
        return I18n.tr("permission.denied", required, action,
                I18n.tr("permission.role." + operator.name()));
    }

    public static void setDisabled(Node control, Permission permission, boolean narrowed) {
        if (control == null) {
            return;
        }
        control.setDisable(narrowed || !Permissions.allows(permission));
    }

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

    static Tooltip reasonFor(Node control) {
        Object reason = control == null ? null : control.getProperties().get(REASON);
        return reason instanceof Tooltip tooltip ? tooltip : null;
    }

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
