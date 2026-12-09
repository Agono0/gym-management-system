package com.gym.tools;

import javafx.application.Application;

import java.util.Arrays;

/**
 * Starts a JavaFX application from the plain classpath.
 *
 * <p>JavaFX refuses to start when the class named as {@code mainClass} is itself an
 * {@link Application} subclass and the JavaFX jars are on the classpath rather than the module
 * path ("JavaFX runtime components are missing"). The JavaFX Gradle plugin only wires the module
 * path into the {@code run} task, so every {@link JavaExec} task pointing straight at an
 * Application subclass fails that way. Pointing the task at this class instead puts the launch
 * inside a plain class, which is all JavaFX needs.
 *
 * <p>Usage from Gradle: {@code mainClass = 'com.gym.tools.AppLauncher'} with the target class name
 * as the first program argument, followed by that application's own arguments.
 */
public final class AppLauncher {

    private AppLauncher() {}

    /**
     * Launches the {@link Application} subclass named by the first argument.
     *
     * @param args the application class name, then the arguments it should receive
     * @throws Exception when the named class cannot be loaded or is not a JavaFX application
     */
    @SuppressWarnings("unchecked")
    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            throw new IllegalArgumentException(
                    "usage: AppLauncher <javafx.application.Application subclass> [args...]");
        }
        Class<?> type = Class.forName(args[0]);
        if (!Application.class.isAssignableFrom(type)) {
            throw new IllegalArgumentException(args[0] + " does not extend javafx.application.Application");
        }
        Application.launch((Class<? extends Application>) type, Arrays.copyOfRange(args, 1, args.length));
    }
}
