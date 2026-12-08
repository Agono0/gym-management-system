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

/**
 * Pins the stylesheet's type scale to {@link TypeScale}, and pins its Arabic faces to its Latin
 * ones. Plain text assertions; no toolkit.
 *
 * <p>This is the guard for a defect that had no guard: the stylesheet rendered every 500-weight
 * role as bold, because a comment claimed JavaFX CSS could not express medium and the bundled
 * Roboto-Medium face was loaded and never referenced. Sizes and faces are now asserted per role,
 * so a role can no longer drift from the token that defines it, and a Latin face can no longer
 * ship without the Arabic counterpart that RTL needs.
 */
class TypeScaleCssTest {

    /** Latin face per spec weight. */
    private static final Map<Integer, String> LATIN = Map.of(
            400, M3Fonts.LATIN_REGULAR,
            500, M3Fonts.LATIN_MEDIUM,
            700, M3Fonts.LATIN_BOLD);

    /** Arabic face per Latin face. */
    private static final Map<String, String> ARABIC = Map.of(
            M3Fonts.LATIN_REGULAR, M3Fonts.ARABIC_REGULAR,
            M3Fonts.LATIN_MEDIUM, M3Fonts.ARABIC_MEDIUM,
            M3Fonts.LATIN_BOLD, M3Fonts.ARABIC_BOLD);

    /** Declaration value without the quotes a font family carries. */
    private static String face(String selector) {
        String v = CssBlocks.value(selector, "-fx-font-family");
        return v == null ? null : v.replace("\"", "");
    }

    /** Declaration value as a number, so 57px and 57.0px compare equal. */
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
        // JavaFX resolves every weight below bold in the Roboto family to the Medium face, so a
        // weight cannot express Regular or Medium; the faces are named instead. A rule that sets
        // -fx-font-weight is either a silent 500 (the defect this file exists to prevent) or a
        // bold that the Regular default family cannot reach, which falls back to the system font.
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
                // The base family pairs with .root.rtl itself, not with ".root.rtl .root";
                // rootRepointsTheBaseFamily covers it.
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
        // The "rtl" class has to fix the base family on its own: text that carries no type role
        // keeps .root's Latin face, and Arabic then falls back to a per-machine system font whose
        // advance widths do not match what the label measured. An inline family set by the app
        // still wins over this rule, so this cannot override a host that styles its own root.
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
