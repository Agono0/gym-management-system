package com.gym.ui;

import com.gym.model.StaffRole;

public final class SessionContext {

    private static volatile String name;
    private static volatile StaffRole role;
    private static volatile Integer administratorId;

    private SessionContext() {
    }

    public static void signedIn(String fullName, StaffRole signedInRole) {
        signedIn(null, fullName, signedInRole);
    }

    public static void signedIn(Integer id, String fullName, StaffRole signedInRole) {
        administratorId = id;
        name = fullName;
        role = signedInRole;
    }

    public static void signedOut() {
        administratorId = null;
        name = null;
        role = null;
    }

    public static String name() {
        return name;
    }

    public static StaffRole role() {
        return role;
    }

    public static Integer administratorId() {
        return administratorId;
    }
}
