package com.gym.exception;

import com.gym.model.Permission;
import com.gym.model.StaffRole;

public class PermissionDeniedException extends ValidationException {

    private static final long serialVersionUID = 1L;

    private final transient Permission permission;
    private final transient StaffRole requiredRole;
    private final transient StaffRole operatorRole;

    public PermissionDeniedException(String message, Permission permission,
                                     StaffRole requiredRole, StaffRole operatorRole) {
        super(message);
        this.permission = permission;
        this.requiredRole = requiredRole;
        this.operatorRole = operatorRole;
    }

    public Permission permission() {
        return permission;
    }

    public StaffRole requiredRole() {
        return requiredRole;
    }

    public StaffRole operatorRole() {
        return operatorRole;
    }
}
