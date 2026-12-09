package com.gym.security;

import com.gym.exception.PermissionDeniedException;
import com.gym.model.Permission;
import com.gym.model.StaffRole;
import com.gym.ui.SessionContext;

/**
 * The one place that answers "may this role do this", and the refusal that comes with the answer.
 *
 * <p>Every DAO write asks this before it touches a row, so the desk, the console and any future
 * screen are held to the same matrix. The role is read from {@link SessionContext}, which means a
 * process with no signed-in operator — a test that forgot to establish one, a background job, a
 * half-built preview — is refused rather than allowed. That is deliberate: least privilege for
 * whoever forgot, with an explicit role set in one line at startup by the three entry points that
 * legitimately have no sign-in (the console, the seeders, the capture harness).
 */
public final class Permissions {

    private Permissions() {
    }

    /** Rank of a role, compared against a permission's floor. */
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
        if (selfId == null) {
            return allows(operator, Permission.STAFF_ACCOUNT_WRITE);
        }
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
        if (SessionContext.administratorId() == null) {
            return allows(operator, Permission.STAFF_ACCOUNT_WRITE);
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

    /** Whether the given role may perform the action; a null role never may. */
    public static boolean allows(StaffRole role, Permission permission) {
        return role != null && rank(role) >= rank(permission.minimumRole());
    }

    /** Whether the operator signed in right now may perform the action. */
    public static boolean allows(Permission permission) {
        return allows(SessionContext.role(), permission);
    }

    /**
     * Refuses unless the signed-in operator may perform the action.
     *
     * @param permission the action being attempted
     * @throws PermissionDeniedException naming the action and the role that would be allowed
     */
    public static void require(Permission permission) throws PermissionDeniedException {
        require(permission, SessionContext.role());
    }

    /**
     * Refuses unless the given role may perform the action, for the callers that carry the role as
     * an argument of their own rather than reading it from the session.
     *
     * <p>The decision and the sentence are the same as {@link #require(Permission)}, so a service
     * that takes a role cannot end up with a rule of its own that the matrix never sees.
     *
     * @param permission the action being attempted
     * @param role the role asking, or null when nobody is signed in
     * @throws PermissionDeniedException naming the action and the role that would be allowed
     */
    public static void require(Permission permission, StaffRole role) throws PermissionDeniedException {
        if (allows(role, permission)) {
            return;
        }
        throw new PermissionDeniedException(denial(permission, role), permission,
                permission.minimumRole(), role);
    }

    /** The refusal text: what was attempted, who may do it, and who is asking. */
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
