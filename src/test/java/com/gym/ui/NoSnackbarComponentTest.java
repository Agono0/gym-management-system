package com.gym.ui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * The snackbar is gone and must not come back.
 *
 * <p>Every screen answers an action through the overlay's status methods, which land on the
 * shell's inline status strip ({@code M3StatusBar}). The strip owns a row of the layout instead of
 * sitting over the screen, so a message cannot cover a control or take a click, a scroll or a key
 * press from the screen underneath it. A screen that reaches for a snackbar again would bring back
 * exactly the defect this replaced, so the rule is a test and not a comment.
 */
class NoSnackbarComponentTest {

    /** The app's own sources; Gradle runs tests from the module directory. */
    private static final Path SOURCES = Path.of("src/main/java");

    @Test
    void noSourceReachesForASnackbar() throws IOException {
        assertTrue(Files.isDirectory(SOURCES), "run from the module directory: " + SOURCES);
        List<String> offenders = new ArrayList<>();
        try (Stream<Path> files = Files.walk(SOURCES)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                String text = Files.readString(file, StandardCharsets.UTF_8);
                if (text.contains("showSnackbar")
                        || text.contains("M3Snackbar")
                        || text.contains("io.m3fx.controls.snackbar")) {
                    offenders.add(SOURCES.relativize(file).toString());
                }
            }
        }
        assertTrue(offenders.isEmpty(),
                "these sources still reach for a snackbar: " + offenders
                        + " - answer through M3Overlay.showStatus/showError instead");
    }

    @Test
    void theLibraryNoLongerShipsASnackbar() {
        assertThrows(ClassNotFoundException.class,
                () -> Class.forName("io.m3fx.controls.snackbar.M3Snackbar"),
                "the snackbar component is deleted, not just unused");
    }

    @Test
    void theOverlayAnswersThroughTheStatusSurface() throws Exception {
        Class<?> overlay = Class.forName("io.m3fx.controls.overlay.M3Overlay");
        assertNotNull(overlay.getMethod("showStatus", String.class),
                "the plain status answer exists");
        assertNotNull(overlay.getMethod("showStatus", String.class, String.class, Runnable.class),
                "the status answer with one action exists");
        assertNotNull(overlay.getMethod("showError", String.class), "the failure answer exists");
        assertNotNull(overlay.getMethod("showSuccess", String.class), "the success answer exists");
        for (Method method : overlay.getMethods()) {
            assertFalse(method.getName().contains("Snackbar"),
                    "M3Overlay must not offer a snackbar entry point: " + method.getName());
        }
    }
}
