package io.m3fx.controls.css;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.m3fx.controls.internal.M3Fonts;
import io.m3fx.core.token.TypeRole;
import io.m3fx.core.token.TypeScale;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TypeScaleCssTest {

    private static final Map<Integer, String> LATIN = Map.of(
            400, M3Fonts.LATIN_REGULAR,
            500, M3Fonts.LATIN_MEDIUM,
            700, M3Fonts.LATIN_BOLD);

    private static final Map<String, String> ARABIC = Map.of(
            M3Fonts.LATIN_REGULAR, M3Fonts.ARABIC_REGULAR,
            M3Fonts.LATIN_MEDIUM, M3Fonts.ARABIC_MEDIUM,
            M3Fonts.LATIN_BOLD, M3Fonts.ARABIC_BOLD);

    private static String face(String selector) {
        String v = CssBlocks.value(selector, "-fx-font-family");
        return v == null ? null : v.replace("\"", "");
    }

    private static double px(String selector) {
        String v = CssBlocks.value(selector, "-fx-font-size");
        assertNotNull(v, "no -fx-font-size for " + selector);
        return Double.parseDouble(v.replace("px", ""));
    }

    private static List<TypeRole> allRoles() {
        List<TypeRole> roles = new ArrayList<>(List.of(TypeScale.ALL));
        roles.addAll(List.of(TypeScale.ALL_EMPHASIZED));
        return roles;
    }

    @Test
    void everyRoleExistsAtItsSpecSize() {
        for (TypeRole role : allRoles()) {
            assertEquals(role.size(), px("." + role.name()), 0.001, "." + role.name() + " size");
        }
    }

    @Test
    void everyRoleNamesItsSpecFace() {
        for (TypeRole role : allRoles()) {
            assertEquals(LATIN.get(role.weight()), face("." + role.name()),
                    "." + role.name() + " face for weight " + role.weight());
        }
    }

    @Test
    void noRuleAsksForAFontWeight() {
        for (String selector : CssBlocks.selectors()) {
            assertNull(CssBlocks.value(selector, "-fx-font-weight"),
                    selector + " sets a font weight; name the face instead");
        }
    }

    @Test
    void rootInheritsTheRegularFace() {
        assertEquals(M3Fonts.LATIN_REGULAR, face(".root"),
                ".root must name the Regular face: the Roboto family resolves every weight below bold to Medium");
    }

    @Test
    void titleLargeIsTheSpecRoleAndTheBannerHasItsOwnClass() {
        assertEquals(TypeScale.TITLE_LARGE.size(), px(".title-large"), 0.001,
                ".title-large is the 22px spec role; banner headers use .banner-title");
        assertEquals(32.0, px(".banner-title"), 0.001);
        assertEquals(M3Fonts.LATIN_REGULAR, face(".banner-title"));
    }

    @Test
    void labelRolesUseTheLabelColourRole() {
        for (TypeRole role : allRoles()) {
            if (!role.name().startsWith("label")) {
                continue;
            }
            assertEquals("-md-sys-color-on-surface-variant",
                    CssBlocks.value("." + role.name(), "-fx-text-fill"), "." + role.name());
        }
    }

    @Test
    void everyLatinFaceHasAnArabicCounterpart() {
        for (String selector : CssBlocks.selectors()) {
            if (selector.equals(".root")) {
                continue;
            }
            String latin = face(selector);
            String arabic = latin == null ? null : ARABIC.get(latin);
            if (arabic == null) {
                continue;
            }
            assertEquals(arabic, face(".root.rtl " + selector),
                    selector + " names a Latin face, so RTL needs .root.rtl " + selector);
        }
    }

    @Test
    void rootRepointsTheBaseFamily() {
        assertEquals(M3Fonts.ARABIC_REGULAR, face(".root.rtl"),
                ".root.rtl must name the Arabic Regular face");
    }

    @Test
    void rtlRulesOnlyRestateFaces() {
        for (String selector : CssBlocks.selectors()) {
            if (!selector.startsWith(".root.rtl ")) {
                continue;
            }
            assertTrue(face(selector) != null,
                    selector + " is an RTL rule, so it must set a face");
        }
    }
}
