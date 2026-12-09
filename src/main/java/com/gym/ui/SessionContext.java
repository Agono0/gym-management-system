package com.gym.ui;

import com.gym.model.StaffRole;

/**
 * The operator signed in at the launch gate, published for the screens that must answer a rule
 * which depends on who is looking — rule 15's medical access is the first one.
 *
 * <p>The shell owns the session: {@code AppShellController.setSignedInUser} records the identity
 * the login gate authenticated (rule 16) and {@code AppShellController.onLogout} clears it, so a
 * screen built after sign-out can never inherit the previous operator's rights. Before any
 * sign-in — a gates-disabled run, a standalone screen preview, or a test that builds a controller
 * directly — there is no operator and {@link #role()} is {@code null}, which every rule check
 * treats as no access rather than as the last operator who signed in.
 */
public final class SessionContext {

    private static volatile String name;
    private static volatile StaffRole role;
    private static volatile Integer administratorId;

    private SessionContext() {
    }

    /** Records the operator the login gate authenticated; called by the shell on sign-in. */
    public static void signedIn(String fullName, StaffRole signedInRole) {
        signedIn(null, fullName, signedInRole);
    }

    public static void signedIn(Integer id, String fullName, StaffRole signedInRole) {
        administratorId = id;
        name = fullName;
        role = signedInRole;
    }

    /** Forgets the operator; called by the shell when the session ends. */
    public static void signedOut() {
        administratorId = null;
        name = null;
        role = null;
    }

    /** The signed-in operator's full name, or null before any sign-in. */
    public static String name() {
        return name;
    }

    /** The signed-in operator's role, or null before any sign-in. */
    public static StaffRole role() {
        return role;
    }

    public static Integer administratorId() {
        return administratorId;
    }
}
