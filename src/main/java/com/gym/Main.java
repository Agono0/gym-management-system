package com.gym;

/**
 * The application's single entry point. It starts the GUI shell.
 *
 * <p>Both {@code ./gradlew run} (the {@code application.mainClass} in {@code build.gradle}) and a
 * packaged jar begin here, and every path out of this class ends in {@link GymApp}, which owns the
 * JavaFX lifecycle, the theme, the window and the launch gates.
 *
 * <p>The terminal console is deliberately not reachable from here: it lives in its own package
 * ({@link com.gym.cli.GymCliApp}) and starts only from {@code ./gradlew runCli} or
 * {@code run-cli.bat}. The m3fx component gallery ({@link MainApp}) is a development showcase, not
 * the application, and starts from {@code ./gradlew runSamples}.
 */
public final class Main {

    private Main() {
    }

    /**
     * Starts the Gym Management System GUI shell.
     *
     * @param args command-line arguments, forwarded to {@link GymApp#main(String[])} unchanged
     */
    public static void main(String[] args) {
        GymApp.main(args);
    }
}
