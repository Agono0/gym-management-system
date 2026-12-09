package com.gym.exception;

import com.gym.model.Permission;
import com.gym.model.StaffRole;

/**
 * A write the signed-in operator may not perform.
 *
 * <p>Carries the action and the role that would be allowed, so a caller can say the same thing in
 * its own language instead of parsing this sentence, and so a test can assert on the decision
 * rather than on the wording. The message itself stays plain English for logs, the console and the
 * tests, which is the language every other DAO refusal in this app speaks.
 */
public class PermissionDeniedException extends ValidationException {

    private static final long serialVersionUID = 1L;

    private final transient Permission permission;
    private final transient StaffRole requiredRole;
    private final transient StaffRole operatorRole;

    /**
     * @param message the English sentence for logs and the console
     * @param permission the action that was refused
     * @param requiredRole the lowest role that would be allowed
     * @param operatorRole the role asking, or null when nobody is signed in
     */
    public PermissionDeniedException(String message, Permission permission,
                                     StaffRole requiredRole, StaffRole operatorRole) {
        super(message);
        this.permission = permission;
        this.requiredRole = requiredRole;
        this.operatorRole = operatorRole;
    }

    /** The action that was refused. */
    public Permission permission() {
        return permission;
    }

    /** The lowest role that would have been allowed. */
    public StaffRole requiredRole() {
        return requiredRole;
    }

    /** The role asking, or null when no operator is signed in. */
    public StaffRole operatorRole() {
        return operatorRole;
    }
}
