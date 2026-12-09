package com.gym.ui;

import com.gym.model.StaffRole;

public final class SessionContext {

    private static volatile String name;
    private static volatile StaffRole role;

    private SessionContext() {
    }

    public static void signedIn(String fullName, StaffRole signedInRole) {
        name = fullName;
        role = signedInRole;
    }

    public static void signedOut() {
        name = null;
        role = null;
    }

    public static String name() {
        return name;
    }

    public static StaffRole role() {
        return role;
    }
}
