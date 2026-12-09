package com.gym.model;

public enum Permission {

    PAYMENT_WRITE(StaffRole.STAFF, "record a payment"),
    PAYMENT_VOID(StaffRole.MANAGER, "void a payment"),
    PAYMENT_REPRICE(StaffRole.MANAGER, "change a payment amount"),
    PAYMENT_CORRECT(StaffRole.MANAGER, "correct a settled payment"),

    MEMBERSHIP_SELL(StaffRole.STAFF, "sell a plan"),
    MEMBERSHIP_WRITE(StaffRole.STAFF, "change a membership"),
    MEMBERSHIP_PLAN_CHANGE(StaffRole.MANAGER, "change a plan or its price"),

    TRAINER_CREATE(StaffRole.ADMIN, "add a coach"),
    TRAINER_EDIT(StaffRole.MANAGER, "edit coach data"),
    TRAINER_DELETE(StaffRole.ADMIN, "delete a coach"),

    AVAILABILITY_WRITE(StaffRole.STAFF, "change availability"),
    BOOKING_WRITE(StaffRole.STAFF, "book or change a session"),
    BOOKING_OVERRIDE(StaffRole.ADMIN, "override a booking rule"),

    CUSTOMER_WRITE(StaffRole.STAFF, "change a member"),

    CUSTOMER_DELETE(StaffRole.ADMIN, "delete a member"),
    ATTENDANCE_WRITE(StaffRole.STAFF, "record attendance"),
    EQUIPMENT_WRITE(StaffRole.STAFF, "change equipment"),
    PROGRESS_WRITE(StaffRole.STAFF, "record progress"),
    WORKOUT_WRITE(StaffRole.STAFF, "change a programme"),
    SUBSCRIPTION_WRITE(StaffRole.STAFF, "change a coach subscription"),

    MEDICAL_WRITE(StaffRole.MANAGER, "write a medical note"),
    MEDICAL_DELETE(StaffRole.ADMIN, "delete a medical record"),

    STAFF_ACCOUNT_WRITE(StaffRole.MANAGER, "change a staff account"),

    SETTINGS_WRITE(StaffRole.ADMIN, "change settings");

    private final StaffRole minimumRole;
    private final String actionLabel;

    Permission(StaffRole minimumRole, String actionLabel) {
        this.minimumRole = minimumRole;
        this.actionLabel = actionLabel;
    }

    public StaffRole minimumRole() {
        return minimumRole;
    }

    public String actionLabel() {
        return actionLabel;
    }
}
