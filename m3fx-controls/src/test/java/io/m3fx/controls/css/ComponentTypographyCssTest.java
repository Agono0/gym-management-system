package io.m3fx.controls.css;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import io.m3fx.core.token.TypeRole;
import io.m3fx.core.token.TypeScale;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ComponentTypographyCssTest {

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
