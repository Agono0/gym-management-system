package io.m3fx.controls.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * Pins the library's own copy: every key has an Arabic value, the Arabic value is a real
 * translation and not the English text copied over, and a lookup honours the pinned locale before
 * falling back to the English pattern at the call site.
 */
class M3MessagesTest {

    private static Properties load(String resource) throws IOException {
        Properties properties = new Properties();
        try (InputStream in = M3MessagesTest.class.getResourceAsStream(resource)) {
            assertNotNull(in, "missing bundle " + resource);
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                properties.load(reader);
            }
        }
        return properties;
    }

    @AfterEach
    void resetLocale() {
        M3Messages.setLocale(null);
    }

    @Test
    void arabicBundleCarriesEveryEnglishKey() throws IOException {
        Set<String> english = new TreeSet<>(load("/io/m3fx/i18n/messages.properties").stringPropertyNames());
        Set<String> arabic = new TreeSet<>(load("/io/m3fx/i18n/messages_ar.properties").stringPropertyNames());
        assertTrue(english.containsAll(arabic), "Arabic keys with no English key: " + arabic);
        assertEquals(english, arabic, "the two bundles must carry the same keys");
    }

    /**
     * Keys whose Arabic value is deliberately Latin: a keycap prints the name of the key the user
     * presses, and that key says ESC on an Arabic keyboard too. Anything else that reaches this
     * list is an untranslated string hiding behind it.
     */
    private static final Set<String> LATIN_BY_DESIGN = Set.of("control.commandPalette.close");

    @Test
    void arabicValuesAreTranslatedNotCopied() throws IOException {
        Properties english = load("/io/m3fx/i18n/messages.properties");
        Properties arabic = load("/io/m3fx/i18n/messages_ar.properties");
        for (String key : english.stringPropertyNames()) {
            String value = arabic.getProperty(key);
            assertNotNull(value, "no Arabic value for " + key);
            if (LATIN_BY_DESIGN.contains(key)) {
                assertEquals(english.getProperty(key), value, key + " is Latin by design");
                continue;
            }
            assertTrue(value.codePoints().anyMatch(c -> c >= 0x0600 && c <= 0x06FF),
                    key + " has no Arabic script: " + value);
        }
    }

    @Test
    void pinnedLocaleWinsOverTheCallSiteFallback() {
        M3Messages.setLocale(Locale.forLanguageTag("ar"));
        String arabic = M3Messages.text("control.floorMap.available", "Available");
        assertEquals("متاح", arabic);

        M3Messages.setLocale(Locale.ENGLISH);
        assertEquals("Available", M3Messages.text("control.floorMap.available", "Available"));
    }

    @Test
    void patternsFormatWithTheirArguments() {
        M3Messages.setLocale(Locale.ENGLISH);
        assertEquals("Slide 2 of 5",
                M3Messages.text("control.carousel.slideOf", "Slide {0} of {1}", 2, 5));
    }

    @Test
    void unknownKeyFallsBackToTheCallSiteText() {
        M3Messages.setLocale(Locale.ENGLISH);
        assertEquals("Some component copy",
                M3Messages.text("control.notAKey", "Some component copy"));
    }
}
