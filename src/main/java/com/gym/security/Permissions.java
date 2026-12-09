package com.gym.security;

import com.gym.exception.PermissionDeniedException;
import com.gym.model.Permission;
import com.gym.model.StaffRole;
import com.gym.ui.SessionContext;

public final class Permissions {

    private Permissions() {
    }

    private static int rank(StaffRole role) {
        if (role == null) {
            return 0;
        }
        return switch (role) {
            case STAFF -> 1;
            case MANAGER -> 2;
            case ADMIN -> 3;
        };
    }

    public static boolean outranks(StaffRole role, StaffRole other) {
        return rank(role) > rank(other);
    }

    public static boolean mayActOnAccount(Integer accountId, StaffRole targetRole) {
        StaffRole operator = SessionContext.role();
        if (operator == null || targetRole == null) {
            return false;
        }
        Integer selfId = SessionContext.administratorId();
        if (accountId != null && accountId.equals(selfId)) {
            return false;
        }
        if (operator == StaffRole.ADMIN && targetRole == StaffRole.ADMIN) {
            return true;
        }
        return outranks(operator, targetRole);
    }

    public static boolean mayCreateAccount(StaffRole role) {
        StaffRole operator = SessionContext.role();
        if (operator == null || role == null) {
            return false;
        }
        return rank(operator) >= rank(role);
    }

    public static String refusalForAccount(Integer accountId, StaffRole targetRole) {
        StaffRole operator = SessionContext.role();
        if (accountId != null && accountId.equals(SessionContext.administratorId())) {
            return "Refused: this is the account you are signed in with; another operator has to change it.";
        }
        if (targetRole == StaffRole.ADMIN) {
            return "Refused: only an admin may change an admin account, and this operator is signed in as "
                    + (operator == null ? "nobody" : operator.name()) + ".";
        }
        String who = operator == null ? "no operator is signed in"
                : "this operator is signed in as " + operator;
        return "Refused: an account held at " + targetRole
                + " may only be changed by someone above it; " + who + ".";
    }

    public static String refusalForNewAccount(StaffRole role) {
        return "Refused: an account at " + role
                + " outranks the operator signed in; only an admin may open an admin account.";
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
