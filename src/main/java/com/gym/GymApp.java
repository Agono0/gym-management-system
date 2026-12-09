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

public class GymApp extends Application {

    public static final Color SEED_PURPLE = com.gym.ui.ThemePalette.DEFAULT.seed();

    private static final String LAUNCH_GATES_ARG = "--launch-gates";

    public static final boolean SHOW_DEMO_CREDENTIALS =
            Boolean.getBoolean("gym.demoCredentials");

    @Override
    public void start(Stage stage) throws Exception {
        ThemeManager.install(ThemePreferences.defaultStore());

        boolean launchGates = launchGatesRequested();
        AppShellController shellController = new AppShellController(launchGates);
        Parent root = shellController.getRoot();

        Scene scene = new Scene(root, 1280, 800);
        ThemeManager.applyTo(scene);
        root.setNodeOrientation(com.gym.ui.I18n.nodeOrientation());
        com.gym.ui.I18n.applyFontFamily(root);

        stage.setTitle("GYM // Enterprise Gym Management System (2026)");
        stage.setScene(scene);
        stage.setMinWidth(600);
        stage.setMinHeight(700);

        stage.setOnCloseRequest(e -> Platform.exit());

        stage.setMaximized(true);
        stage.show();
        startFreezeWatchdog();

        if (launchGates) {
            shellController.beginLaunchGates();
        }
    }

    private boolean launchGatesRequested() {
        Application.Parameters parameters = getParameters();
        return parameters != null && parameters.getRaw().contains(LAUNCH_GATES_ARG);
    }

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

    @Override
    public void stop() throws Exception {
        super.stop();
        Platform.exit();
    }

    public static void main(String[] args) {
        String[] launched = Arrays.copyOf(args, args.length + 1);
        launched[args.length] = LAUNCH_GATES_ARG;
        launch(launched);
    }
}
