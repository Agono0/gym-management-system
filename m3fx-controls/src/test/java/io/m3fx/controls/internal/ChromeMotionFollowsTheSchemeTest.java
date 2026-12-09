package io.m3fx.controls.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.m3fx.core.token.MotionTokens;
import io.m3fx.core.token.MotionTokens.MotionScheme;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class ChromeMotionFollowsTheSchemeTest {

    @AfterEach
    void restoreScheme() {
        MotionTokens.setMotionScheme(MotionScheme.EXPRESSIVE);
    }

    @Test
    void chromeSpringsResolveAgainstTheLiveScheme() {
        MotionTokens.setMotionScheme(MotionScheme.EXPRESSIVE);
        assertEquals(MotionTokens.SPATIAL_EXPRESSIVE_DEFAULT, MotionTokens.chromeSettle(),
                "expressive settle is the expressive spatial default");
        assertEquals(MotionTokens.SPATIAL_EXPRESSIVE_BOUNCY, MotionTokens.chromePlayful(),
                "expressive playful is the expressive bouncy spring");

        MotionTokens.setMotionScheme(MotionScheme.STANDARD);
        assertEquals(MotionTokens.SPATIAL_STANDARD_DEFAULT, MotionTokens.chromeSettle(),
                "standard settle is the standard spatial default");
        assertEquals(MotionTokens.SPATIAL_STANDARD_DEFAULT, MotionTokens.chromePlayful(),
                "standard playful settles without bounce too");
    }

    @Test
    void aLiveSchemeFlipChangesTheChromeSpringItResolvesTo() {
        MotionTokens.setMotionScheme(MotionScheme.EXPRESSIVE);
        var expressive = MotionTokens.chromeSettle();
        MotionTokens.setMotionScheme(MotionScheme.STANDARD);
        var standard = MotionTokens.chromeSettle();
        assertNotEquals(expressive, standard,
                "flipping the switch must change the spring the chrome animates on, not only "
                        + "the one page content uses");
    }

    @Test
    void containerEaseResolvesAgainstTheLiveScheme() {
        MotionTokens.setMotionScheme(MotionScheme.EXPRESSIVE);
        String expressive = MotionTokens.containerEase().toString();
        MotionTokens.setMotionScheme(MotionScheme.STANDARD);
        String standard = MotionTokens.containerEase().toString();

        assertEquals(MotionTokens.emphasizedDecelerate().toString(), expressive);
        assertEquals(MotionTokens.standardDecelerate().toString(), standard);
        assertNotEquals(expressive, standard);
    }

    @Test
    void noProductionCodeUsesTheApplePresets() throws IOException {
        Set<String> declaringFiles = Set.of("MotionTokens.java", "SpringAnimation.java");
        List<String> offenders = new ArrayList<>();
        for (Path root : List.of(Path.of("m3fx-controls/src/main/java"), Path.of("src/main/java"))) {
            if (!Files.isDirectory(root)) {
                continue;
            }
            try (Stream<Path> files = Files.walk(root)) {
                for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                    if (declaringFiles.contains(file.getFileName().toString())) {
                        continue;
                    }
                    String text = Files.readString(file);
                    if (text.contains("APPLE_SETTLE") || text.contains("APPLE_PLAYFUL")
                            || text.contains("appleSheetEase")) {
                        offenders.add(root.relativize(file).toString());
                    }
                }
            }
        }
        assertTrue(offenders.isEmpty(),
                "chrome motion must go through MotionTokens.chromeSettle()/chromePlayful()/"
                        + "containerEase(); these files still use the Apple presets: " + offenders);
    }
}
