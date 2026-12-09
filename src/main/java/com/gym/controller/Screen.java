package com.gym.controller;

import java.util.function.Supplier;

public enum Screen {

    LOGIN("login", LoginController::new),
    APP_SHELL("app-shell", AppShellController::new),
    DASHBOARD("dashboard", DashboardController::new),
    CUSTOMER_LIST("customer-list", CustomerListController::new),
    CUSTOMER_PROFILE("customer-profile", CustomerProfileController::new),
    MEDICAL_PROFILE("medical-profile", MedicalProfileController::new),
    PROGRESS("progress", ProgressController::new),
    TRAINER_LIST("trainer-list", TrainerListController::new),
    TRAINER_PROFILE("trainer-profile", TrainerProfileController::new),
    AVAILABILITY("availability", AvailabilityController::new),
    WORKOUT("workout", WorkoutController::new),
    SCHEDULE("schedule", ScheduleController::new),
    EQUIPMENT("equipment", EquipmentController::new),
    GYM_FLOOR_MAP("gym-floor-map", GymFloorMapController::new),
    ATTENDANCE("attendance", AttendanceController::new),
    MEMBERSHIP("membership", MembershipController::new),
    PAYMENT("payment", PaymentController::new),
    STAFF("staff", StaffController::new),
    SETTINGS("settings", SettingsController::new);

    private String key;
    private Supplier<? extends ScreenController> factory;

    Screen(String key, Supplier<? extends ScreenController> factory) {
        this.key = key;
        this.factory = factory;
    }

    public String key() {
        return key;
    }

    public ScreenController create() {
        return factory.get();
    }

    public static Screen byKey(String key) {
        for (Screen screen : values()) {
            if (screen.key.equals(key)) {
                return screen;
            }
        }
        throw new IllegalArgumentException("Unknown screen key: " + key);
    }
}
