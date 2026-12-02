package io.m3fx.controls;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * A press-scale spring is not press feedback in M3: the pressed state layer is, and every m3fx
 * control that reacts to a press already paints one. Installing a scale on top of that adds a
 * second answer to a question that already has one, and it shrinks the control's content with it.
 *
 * <p>This guards the class of defect rather than three controls: nothing in this module may call
 * {@code MotionUtil.addPressScale} except {@code MotionUtil} itself, which keeps the helper for
 * callers outside the design system that have no state layer to paint.
 */
class PressScaleUsageTest {

    /** Source roots to scan, whichever exists from the test's working directory. */
    private static Path mainSources() {
        List<Path> candidates = List.of(
                Path.of("src/main/java"),
                Path.of("m3fx-controls/src/main/java"));
        for (Path candidate : candidates) {
            if (Files.isDirectory(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("no m3fx-controls main sources from "
                + Path.of("").toAbsolutePath() + " (tried " + candidates + ")");
    }

    @Test
    void noControlInstallsAPressScale() throws IOException {
        Path root = mainSources();
        List<String> offenders = new ArrayList<>();
        try (Stream<Path> files = Files.walk(root)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                if (file.getFileName().toString().equals("MotionUtil.java")) {
                    continue;
                }
                String text = Files.readString(file);
                if (text.contains("addPressScale(")) {
                    offenders.add(root.relativize(file).toString());
                }
            }
        }
        assertEquals(List.of(), offenders,
                "these classes install a press scale; M3 press feedback is the state layer "
                        + "(.m3-button-state, .m3-fab:pressed, .m3-card-*:clickable:pressed)");
    }

    @Test
    void theScanActuallyFindsTheModule() {
        assertTrue(Files.isDirectory(mainSources()), "the scan must have a source tree to read");
    }
}
