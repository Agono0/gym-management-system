package io.m3fx.controls.css;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import io.m3fx.core.token.TypeRole;
import io.m3fx.core.token.TypeScale;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Pins each component's text style to the typography token that defines it in
 * androidx.compose.material3 (VERSION 41.1.19 token sources), so a component rule can no longer
 * drift from the role it belongs to.
 *
 * <p>Why this exists: the stylesheet applied the type scale's <em>sizes</em> to components but
 * often dropped its <em>face</em>, so every medium-weight role (label-large, label-medium,
 * title-small) rendered regular, and the two expanded top-app-bar headline rows were one step
 * larger than their tokens. Both are invisible in a diff and obvious on screen, which is exactly
 * the kind of defect a plain-text assertion should hold down.
 *
 * <p>Source of each mapping, all in the androidx token package:
 * <ul>
 *   <li>{@code AppBarSmallTokens.TitleFont} = title-large; {@code AppBarMediumTokens.HeadlineFont}
 *       = headline-small; {@code AppBarLargeTokens.HeadlineFont} = headline-medium.
 *   <li>{@code NavigationBarTokens} label = label-medium (weight 500 in both states).
 *   <li>{@code PrimaryNavigationTabTokens}/{@code SecondaryNavigationTabTokens} = title-small.
 *   <li>{@code ChipsTokens} and the four chip variants = label-large.
 *   <li>{@code OutlinedSegmentedButtonTokens} = label-large.
 *   <li>{@code ListTokens}: label body-large, supporting text body-medium, overline label-small.
 *   <li>{@code DialogTokens}: headline headline-small, supporting body-medium.
 *   <li>{@code StatusStripTokens}: message body-medium, action label-large.
 *   <li>{@code PlainTooltipTokens} = body-small; {@code RichTooltipTokens} title title-small,
 *       content body-medium.
 *   <li>{@code BadgeTokens.LargeLabelTextFont} = label-small.
 *   <li>{@code SearchBarTokens}/{@code SearchViewTokens} text = body-large.
 *   <li>{@code DatePickerModalTokens.WeekdaysLabelTextFont} = body-large.
 * </ul>
 */
class ComponentTypographyCssTest {

    /** Component selector to the role its token names. */
    private static final Map<String, TypeRole> ROLES = roles();

    private static Map<String, TypeRole> roles() {
        Map<String, TypeRole> map = new LinkedHashMap<>();
        map.put(".m3-top-app-bar-title", TypeScale.TITLE_LARGE);
        map.put(".m3-top-app-bar-medium .m3-top-app-bar-headline", TypeScale.HEADLINE_SMALL);
        map.put(".m3-top-app-bar-large .m3-top-app-bar-headline", TypeScale.HEADLINE_MEDIUM);
        map.put(".m3-navigation-label", TypeScale.LABEL_MEDIUM);
        map.put(".m3-tabs .tab-label", TypeScale.TITLE_SMALL);
        map.put(".m3-tabs-secondary .tab", TypeScale.TITLE_SMALL);
        map.put(".m3-chip-text", TypeScale.LABEL_LARGE);
        map.put(".m3-segmented-segment", TypeScale.LABEL_LARGE);
        map.put(".m3-menu-item .label", TypeScale.LABEL_LARGE);
        map.put(".m3-fab-menu-label", TypeScale.LABEL_LARGE);
        map.put(".m3-list-headline", TypeScale.BODY_LARGE);
        map.put(".m3-list-supporting", TypeScale.BODY_MEDIUM);
        map.put(".m3-list-overline", TypeScale.LABEL_SMALL);
        map.put(".m3-dialog-title", TypeScale.HEADLINE_SMALL);
        map.put(".m3-dialog-content", TypeScale.BODY_MEDIUM);
        map.put(".m3-status-strip-text", TypeScale.BODY_MEDIUM);
        map.put(".m3-status-strip-action", TypeScale.LABEL_LARGE);
        map.put(".m3-tooltip", TypeScale.BODY_SMALL);
        map.put(".m3-tooltip-rich-title", TypeScale.TITLE_SMALL);
        map.put(".m3-tooltip-rich-body", TypeScale.BODY_MEDIUM);
        map.put(".m3-badge", TypeScale.LABEL_SMALL);
        map.put(".m3-search-input", TypeScale.BODY_LARGE);
        map.put(".m3-search-suggestions .list-cell", TypeScale.BODY_LARGE);
        map.put(".m3-calendar-weekday", TypeScale.BODY_LARGE);
        return map;
    }

    /** The face a spec weight resolves to in the bundled Roboto faces. */
    private static String faceFor(int weight) {
        return switch (weight) {
            case 500 -> "Roboto Medium";
            case 700 -> "Roboto Bold";
            default -> "Roboto Regular";
        };
    }

    @Test
    void everyComponentUsesItsSpecSize() {
        for (Map.Entry<String, TypeRole> entry : ROLES.entrySet()) {
            String value = CssBlocks.value(entry.getKey(), "-fx-font-size");
            assertNotNull(value, "no -fx-font-size for " + entry.getKey());
            assertEquals(entry.getValue().size(), Double.parseDouble(value.replace("px", "")), 0.001,
                    entry.getKey() + " should be " + entry.getValue().name());
        }
    }

    @Test
    void everyComponentUsesItsSpecFace() {
        for (Map.Entry<String, TypeRole> entry : ROLES.entrySet()) {
            // Regular is the root face, so a 400-weight role may inherit it; a 500/700 role must
            // name its face, because JavaFX resolves the family's default to the regular face.
            if (entry.getValue().weight() == 400) {
                continue;
            }
            String value = CssBlocks.value(entry.getKey(), "-fx-font-family");
            assertNotNull(value, entry.getKey() + " names no face, so it renders regular");
            assertEquals(faceFor(entry.getValue().weight()), value.replace("\"", ""),
                    entry.getKey() + " should use the " + entry.getValue().name() + " face");
        }
    }
}
