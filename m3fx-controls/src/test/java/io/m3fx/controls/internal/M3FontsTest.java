package io.m3fx.controls.internal;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javafx.scene.text.Font;
import org.junit.jupiter.api.Test;

import java.io.InputStream;

/** The bundled Roboto faces must be on the classpath and loadable. */
class M3FontsTest {

    @Test
    void bundledRobotoFacesAreOnTheClasspath() {
        for (String face : new String[] {"Regular", "Medium", "Bold"}) {
            String path = "/io/m3fx/fonts/Roboto-" + face + ".ttf";
            try (InputStream stream = M3Fonts.class.getResourceAsStream(path)) {
                assertNotNull(stream, "bundled font missing: " + path);
            } catch (Exception e) {
                throw new AssertionError("bundled font unreadable: " + path, e);
            }
        }
    }

    @Test
    void loadRegistersTheBundledFaces() throws Exception {
        M3Fonts.load();
        assertTrue(M3Fonts.isLoaded(), "load() marks the fonts loaded");
        try (InputStream stream = M3Fonts.class.getResourceAsStream("/io/m3fx/fonts/Roboto-Regular.ttf")) {
            assertNotNull(stream);
            assertNotNull(Font.loadFont(stream, 12), "Roboto Regular must register with JavaFX");
        }
    }
}
