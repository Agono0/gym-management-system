package com.gym;

import com.gym.controller.AppShellController;
import com.gym.ui.AppTheme;
import com.gym.ui.ThemeManager;
import com.gym.ui.ThemePreferences;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.paint.Color;
import javafx.stage.Stage;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.Arrays;

/**
 * Dedicated application launcher for the complete Gym Management System.
 * Provides the production 2026 Material Design 3 shell with live navigation across all 18 screens.
 * The shell's node tree is markup: {@link AppShellController} loads {@code /fxml/app-shell.fxml}
 * through {@link com.gym.controller.FxmlSupport} in its constructor, and every other screen loads
 * its own FXML the same way.
 */
public class GymApp extends Application {

    /**
     * The seed of the shipped default palette. It used to be a constant on {@code AppTheme};
     * the theme now derives every role from the palette in force, so the value lives with the
     * palettes and this name points at it rather than repeating the colour.
     */
    public static final Color SEED_PURPLE = com.gym.ui.ThemePalette.DEFAULT.seed();

    /**
     * The launch argument {@link #main(String[])} appends to a real launch: it asks for the
     * Apple-style launch experience (splash screen → login gate → fluid morph into the shell).
     * No static switch decides this any more. {@link #start(Stage)} reads the argument once and
     * hands the answer to the shell as an immutable field, so a test or the m3fx gallery that
     * calls {@code start} directly still gets the plain shell, and nothing can flip the
     * choreography on or off once the app is running.
     */
    private static final String LAUNCH_GATES_ARG = "--launch-gates";

    /**
     * Whether the launch gate prints the seeded demo credentials under the sign-in button.
     * Off by default, because those are working logins: the seeder writes
     * {@code admin/admin123}, {@code manager/mgr123} and {@code staff/staff123} into every
     * empty database, so a gate that prints them tells the first person who opens the app
     * the administrator's password. A demo run asks for the hint explicitly with
     * {@code -Dgym.demoCredentials=true}; a real {@code gradlew runGym} shows the launch gate
     * but not this. Read once at class load.
     */
    public static final boolean SHOW_DEMO_CREDENTIALS =
            Boolean.getBoolean("gym.demoCredentials");

    @Override
    public void start(Stage stage) throws Exception {
        // The stored theme, before any control exists: a control that resolves a colour in Java
        // reads the latest applied theme, so the user's pick has to be in force before the shell
        // builds its tree. A fresh install opens in AppTheme.DEFAULT, the light theme.
        ThemeManager.install(ThemePreferences.defaultStore());

        // Shell view: AppShellController loads app-shell.fxml in its constructor.
        // The launch mode is decided once, here, from the arguments the app was launched with.
        boolean launchGates = launchGatesRequested();
        AppShellController shellController = new AppShellController(launchGates);
        Parent root = shellController.getRoot();

        // Responsive desktop canvas (will cleanly fill the maximized work area without border clipping)
        Scene scene = new Scene(root, 1280, 800);
        ThemeManager.applyTo(scene);
        // I18n: mirror the whole shell for right-to-left locales (-Dgym.lang=ar) and switch the
        // inherited font family to the bundled Arabic face when the language is Arabic.
        root.setNodeOrientation(com.gym.ui.I18n.nodeOrientation());
        com.gym.ui.I18n.applyFontFamily(root);

        stage.setTitle("GYM // Enterprise Gym Management System (2026)");
        stage.setScene(scene);
        // 600 = the M3 compact width boundary, so the responsive shell's bottom-bar mode is
        // actually reachable on a real window (docs/SPEC_NOTES/app-ui-foundation.md §6.1).
        stage.setMinWidth(600);
        stage.setMinHeight(700);

        // Route window close through Platform.exit() so Application.stop() cleanup runs first;
        // stop() performs cleanup only — no System.exit, see stop().
        stage.setOnCloseRequest(e -> Platform.exit());

        // Maximize BEFORE show so Windows calculates decorations and work area properly
        stage.setMaximized(true);
        stage.show();
        startFreezeWatchdog();

        // Launch gates (splash + login) only for the real run: start() is already on the FX
        // thread, and the gate controller defers its first overlay to a later pulse so the
        // freshly shown scene lays out first.
        if (launchGates) {
            shellController.beginLaunchGates();
        }
    }

    /**
     * Whether this launch asked for the gate choreography. The real entry point appends
     * {@link #LAUNCH_GATES_ARG} to the launch arguments; anything that calls
     * {@link #start(Stage)} directly - the test suite, and the m3fx gallery's "Launch Full
     * Application Shell Window" action - was never launched with arguments, so there are none
     * and the answer is false.
     */
    private boolean launchGatesRequested() {
        Application.Parameters parameters = getParameters();
        return parameters != null && parameters.getRaw().contains(LAUNCH_GATES_ARG);
    }

    /**
     * Diagnostics only: samples the JavaFX Application Thread's CPU and, if it stays busy
     * (&gt;60% of a core) for four consecutive seconds, dumps the FX and QuantumRenderer stacks
     * to stderr so a UI freeze self-diagnoses in the console instead of hanging silently.
     * Read-only — never touches the scene graph.
     */
    private static void startFreezeWatchdog() {
        Thread watchdog = new Thread(() -> {
            ThreadMXBean mx = ManagementFactory.getThreadMXBean();
            Thread fxThread = null;
            long lastCpu = 0, lastSample = 0, lastDump = 0;
            int busySeconds = 0;
            while (true) {
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException e) {
                    return;
                }
                if (fxThread == null) {
                    for (Thread t : Thread.getAllStackTraces().keySet()) {
                        if ("JavaFX Application Thread".equals(t.getName())) {
                            fxThread = t;
                        }
                    }
                    if (fxThread == null) {
                        continue;
                    }
                }
                long now = System.nanoTime();
                long cpu = mx.getThreadCpuTime(fxThread.threadId());
                if (lastSample == 0) {
                    lastSample = now;
                    lastCpu = cpu;
                    continue;
                }
                double seconds = (now - lastSample) / 1e9;
                double coresUsed = seconds > 0 ? (cpu - lastCpu) / 1e9 / seconds : 0;
                lastSample = now;
                lastCpu = cpu;
                if (coresUsed > 0.6) {
                    busySeconds++;
                    if (busySeconds >= 4 && now - lastDump > 30_000_000_000L) {
                        lastDump = now;
                        System.err.println("=== FX-FREEZE WATCHDOG: FX thread busy at "
                                + String.format("%.0f%%", coresUsed * 100) + " for " + busySeconds
                                + "s — dumping stacks ===");
                        dumpThread(fxThread, "JavaFX Application Thread");
                        for (Thread t : Thread.getAllStackTraces().keySet()) {
                            if ("QuantumRenderer-0".equals(t.getName())) {
                                dumpThread(t, "QuantumRenderer-0");
                            }
                        }
                    }
                } else {
                    busySeconds = 0;
                }
            }
        }, "m3fx-freeze-watchdog");
        watchdog.setDaemon(true);
        watchdog.start();
    }

    private static void dumpThread(Thread t, String label) {
        StackTraceElement[] stack = t.getStackTrace();
        System.err.println("=== WATCHDOG STACK [" + label + "] depth " + stack.length + " ===");
        for (int i = 0; i < Math.min(stack.length, 50); i++) {
            System.err.println("    at " + stack[i]);
        }
    }

    /**
     * Cleans up on platform shutdown and lets the JVM exit normally instead of force-killing it.
     *
     * <p>{@link System#exit(int)} is deliberately NOT called. {@link MainApp}'s "Launch Full
     * Application Shell Window" action starts a GymApp stage inside the same JVM as the running
     * m3fx gallery, so killing the whole process from here would murder the gallery window too.
     * JVM termination remains safe without it: the freeze-watchdog thread started in
     * {@link #start(Stage)} is a daemon ({@code watchdog.setDaemon(true)}), so it cannot keep the
     * process alive, and the JavaFX launcher (via {@link #launch(String[])}) performs the final
     * JVM exit once the toolkit has shut down. The redundant {@link Platform#exit()} is a no-op
     * while the toolkit is already shutting down and only guarantees the shutdown sequence is
     * entered when {@code stop()} runs without a prior exit request.
     */
    @Override
    public void stop() throws Exception {
        super.stop();
        Platform.exit();
    }

    public static void main(String[] args) {
        // A real launch asks for the gate choreography through its launch arguments; tests never
        // go through main(), so they never ask for it.
        String[] launched = Arrays.copyOf(args, args.length + 1);
        launched[args.length] = LAUNCH_GATES_ARG;
        launch(launched);
    }
}
