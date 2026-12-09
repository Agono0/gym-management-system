package com.gym.security;

import com.gym.exception.PermissionDeniedException;
import com.gym.model.Permission;
import com.gym.model.StaffRole;
import com.gym.ui.SessionContext;

public final class Permissions {

    private Permissions() {
    }

    private static int rank(StaffRole role) {
        return switch (role) {
            case STAFF -> 1;
            case MANAGER -> 2;
            case ADMIN -> 3;
        };
    }

    public static boolean allows(StaffRole role, Permission permission) {
        return role != null && rank(role) >= rank(permission.minimumRole());
    }

    public static boolean allows(Permission permission) {
        return allows(SessionContext.role(), permission);
    }

    public static void require(Permission permission) throws PermissionDeniedException {
        require(permission, SessionContext.role());
    }

    public static void require(Permission permission, StaffRole role) throws PermissionDeniedException {
        if (allows(role, permission)) {
            return;
        }
        throw new PermissionDeniedException(denial(permission, role), permission,
                permission.minimumRole(), role);
    }

    public static String denial(Permission permission, StaffRole role) {
        String allowed = switch (permission.minimumRole()) {
            case ADMIN -> "an admin";
            case MANAGER -> "a manager or an admin";
            case STAFF -> "any signed-in staff member";
        };
        String who = role == null ? "no operator is signed in"
                : "this operator is signed in as " + role;
        return "Only " + allowed + " may " + permission.actionLabel() + "; " + who;
    }
}
