package com.gym.model;

/**
 * One guarded action and the lowest role that may perform it.
 *
 * <p>The matrix is the user's answer to the desk's three questions, recorded once so the screens,
 * the console and the DAOs cannot drift apart: a manager runs staff accounts exactly as an admin
 * does; a staff member takes bookings, sells plans, records payments and writes medical notes, but
 * may not void, re-price or otherwise correct a payment, change a plan or its price, edit coach
 * data, or delete a coach; deleting medical data is an admin's call.
 *
 * <p>Expressed as a floor rather than a list per role, because every decision the user gave is a
 * floor: whoever may do the manager's work may also do the staff's. If that ever stops being true,
 * this enum grows an explicit set instead.
 */
public enum Permission {

    /** Records a payment at the desk. */
    PAYMENT_WRITE(StaffRole.STAFF, "record a payment"),
    /** Reverses a payment. Rule 19 keeps the row; this decides who may do it. */
    PAYMENT_VOID(StaffRole.MANAGER, "void a payment"),
    /** Changes what a recorded payment says. */
    PAYMENT_REPRICE(StaffRole.MANAGER, "change a payment amount"),
    /**
     * Corrects how a settled payment was taken - its method, its receipt number or its date -
     * without touching the money. A cash payment turning into a card payment after the fact is a
     * correction, not a sale, so it sits on the manager's line with void and re-price rather than
     * with the desk's own writes.
     */
    PAYMENT_CORRECT(StaffRole.MANAGER, "correct a settled payment"),

    /** Sells a plan to a member. */
    MEMBERSHIP_SELL(StaffRole.STAFF, "sell a plan"),
    /** Freezes, unfreezes, renews or cancels an agreement without touching its plan or price. */
    MEMBERSHIP_WRITE(StaffRole.STAFF, "change a membership"),
    /** Moves an agreement to another plan, or to another price. */
    MEMBERSHIP_PLAN_CHANGE(StaffRole.MANAGER, "change a plan or its price"),

    /** Adds a coach. */
    TRAINER_CREATE(StaffRole.ADMIN, "add a coach"),
    /** Edits a coach's own data, the hourly rate included. */
    TRAINER_EDIT(StaffRole.MANAGER, "edit coach data"),
    /** Removes a coach. */
    TRAINER_DELETE(StaffRole.ADMIN, "delete a coach"),

    /** Creates, moves or removes an availability slot. */
    AVAILABILITY_WRITE(StaffRole.STAFF, "change availability"),
    /** Books, reschedules or cancels a session, including on another coach's behalf. */
    BOOKING_WRITE(StaffRole.STAFF, "book or change a session"),
    /** Overrides a booking rule: capacity, the free-cancellation window, a confirmed slot. */
    BOOKING_OVERRIDE(StaffRole.ADMIN, "override a booking rule"),

    /** Member records. */
    CUSTOMER_WRITE(StaffRole.STAFF, "change a member"),

    CUSTOMER_DELETE(StaffRole.ADMIN, "delete a member"),
    /** Check-ins and attendance rows. */
    ATTENDANCE_WRITE(StaffRole.STAFF, "record attendance"),
    /** Equipment records. */
    EQUIPMENT_WRITE(StaffRole.STAFF, "change equipment"),
    /** Progress records. */
    PROGRESS_WRITE(StaffRole.STAFF, "record progress"),
    /** Workout programmes. */
    WORKOUT_WRITE(StaffRole.STAFF, "change a programme"),
    /** A member's coach subscription. */
    SUBSCRIPTION_WRITE(StaffRole.STAFF, "change a coach subscription"),

    /**
     * Medical notes. Rule 15 is the user's decision that a manager writes them: the matrix row used
     * to say STAFF, which made the rule and the gate disagree about the same record.
     */
    MEDICAL_WRITE(StaffRole.MANAGER, "write a medical note"),
    /** Deleting a medical record is an admin's call. */
    MEDICAL_DELETE(StaffRole.ADMIN, "delete a medical record"),

    /** Staff accounts. A manager runs them exactly as an admin does. */
    STAFF_ACCOUNT_WRITE(StaffRole.MANAGER, "change a staff account"),

    /** Admin-editable settings. */
    SETTINGS_WRITE(StaffRole.ADMIN, "change settings");

    private final StaffRole minimumRole;
    private final String actionLabel;

    Permission(StaffRole minimumRole, String actionLabel) {
        this.minimumRole = minimumRole;
        this.actionLabel = actionLabel;
    }

    /** The lowest role that may perform this action. */
    public StaffRole minimumRole() {
        return minimumRole;
    }

    /** The action in words, for a refusal that tells the reader what was attempted. */
    public String actionLabel() {
        return actionLabel;
    }
}
