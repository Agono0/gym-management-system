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

class PressScaleUsageTest {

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
