/*
 * M3 type scale: the 15 baseline roles and the 15 emphasized roles.
 *
 * <p>See <a href="https://m3.material.io/styles/typography/overview">M3 typography spec</a> and
 * {@code material-web/tokens/_md-sys-typescale.scss} (v0.192). Default typeface is Roboto.
 *
 * <p>Values follow the {@code TypeScaleTokens.kt} of androidx.compose.material3:material3:1.5.0
 * (sources jar https://dl.google.com/dl/android/maven2/androidx/compose/material3/material3/1.5.0/material3-1.5.0-sources.jar),
 * the newest stable release: it differs from androidx-main in the tracking of display-large,
 * title-medium and body-medium. In 1.5.0 the Brand and Plain typefaces are both the platform
 * sans-serif, so a role carries no font family here. Weights are the Compose weights: 400 regular,
 * 500 medium, 700 bold (label and title-medium/small emphasized roles).
 */
package io.m3fx.core.token;

/** The full M3 type scale. */
public final class TypeScale {

    private TypeScale() {}

    /** Default M3 typeface. */
    public static final String DEFAULT_FAMILY = "Roboto";

    /** Display large: 57sp / 64sp. */
    public static final TypeRole DISPLAY_LARGE = new TypeRole("display-large", 57, 64, -0.2, 400);
    /** Display medium: 45sp / 52sp. */
    public static final TypeRole DISPLAY_MEDIUM = new TypeRole("display-medium", 45, 52, 0, 400);
    /** Display small: 36sp / 44sp. */
    public static final TypeRole DISPLAY_SMALL = new TypeRole("display-small", 36, 44, 0, 400);
    /** Headline large: 32sp / 40sp. */
    public static final TypeRole HEADLINE_LARGE = new TypeRole("headline-large", 32, 40, 0, 400);
    /** Headline medium: 28sp / 36sp. */
    public static final TypeRole HEADLINE_MEDIUM = new TypeRole("headline-medium", 28, 36, 0, 400);
    /** Headline small: 24sp / 32sp. */
    public static final TypeRole HEADLINE_SMALL = new TypeRole("headline-small", 24, 32, 0, 400);
    /** Title large: 22sp / 28sp. */
    public static final TypeRole TITLE_LARGE = new TypeRole("title-large", 22, 28, 0, 400);
    /** Title medium: 16sp / 24sp, medium weight. */
    public static final TypeRole TITLE_MEDIUM = new TypeRole("title-medium", 16, 24, 0.2, 500);
    /** Title small: 14sp / 20sp, medium weight. */
    public static final TypeRole TITLE_SMALL = new TypeRole("title-small", 14, 20, 0.1, 500);
    /** Label large: 14sp / 20sp, medium weight. */
    public static final TypeRole LABEL_LARGE = new TypeRole("label-large", 14, 20, 0.1, 500);
    /** Label medium: 12sp / 16sp, medium weight. */
    public static final TypeRole LABEL_MEDIUM = new TypeRole("label-medium", 12, 16, 0.5, 500);
    /** Label small: 11sp / 16sp, medium weight. */
    public static final TypeRole LABEL_SMALL = new TypeRole("label-small", 11, 16, 0.5, 500);
    /** Body large: 16sp / 24sp. */
    public static final TypeRole BODY_LARGE = new TypeRole("body-large", 16, 24, 0.5, 400);
    /** Body medium: 14sp / 20sp. */
    public static final TypeRole BODY_MEDIUM = new TypeRole("body-medium", 14, 20, 0.2, 400);
    /** Body small: 12sp / 16sp. */
    public static final TypeRole BODY_SMALL = new TypeRole("body-small", 12, 16, 0.4, 400);

    /** Display large emphasized: 57sp / 64sp, weight 500. */
    public static final TypeRole DISPLAY_LARGE_EMPHASIZED =
            new TypeRole("display-large-emphasized", 57, 64, 0, 500);
    /** Display medium emphasized: 45sp / 52sp, weight 500. */
    public static final TypeRole DISPLAY_MEDIUM_EMPHASIZED =
            new TypeRole("display-medium-emphasized", 45, 52, 0, 500);
    /** Display small emphasized: 36sp / 44sp, weight 500. */
    public static final TypeRole DISPLAY_SMALL_EMPHASIZED =
            new TypeRole("display-small-emphasized", 36, 44, 0, 500);
    /** Headline large emphasized: 32sp / 40sp, weight 500. */
    public static final TypeRole HEADLINE_LARGE_EMPHASIZED =
            new TypeRole("headline-large-emphasized", 32, 40, 0, 500);
    /** Headline medium emphasized: 28sp / 36sp, weight 500. */
    public static final TypeRole HEADLINE_MEDIUM_EMPHASIZED =
            new TypeRole("headline-medium-emphasized", 28, 36, 0, 500);
    /** Headline small emphasized: 24sp / 32sp, weight 500. */
    public static final TypeRole HEADLINE_SMALL_EMPHASIZED =
            new TypeRole("headline-small-emphasized", 24, 32, 0, 500);
    /** Title large emphasized: 22sp / 28sp, weight 500. */
    public static final TypeRole TITLE_LARGE_EMPHASIZED =
            new TypeRole("title-large-emphasized", 22, 28, 0, 500);
    /** Title medium emphasized: 16sp / 24sp, weight 700. */
    public static final TypeRole TITLE_MEDIUM_EMPHASIZED =
            new TypeRole("title-medium-emphasized", 16, 24, 0.15, 700);
    /** Title small emphasized: 14sp / 20sp, weight 700. */
    public static final TypeRole TITLE_SMALL_EMPHASIZED =
            new TypeRole("title-small-emphasized", 14, 20, 0.1, 700);
    /** Label large emphasized: 14sp / 20sp, weight 700. */
    public static final TypeRole LABEL_LARGE_EMPHASIZED =
            new TypeRole("label-large-emphasized", 14, 20, 0.1, 700);
    /** Label medium emphasized: 12sp / 16sp, weight 700. */
    public static final TypeRole LABEL_MEDIUM_EMPHASIZED =
            new TypeRole("label-medium-emphasized", 12, 16, 0.5, 700);
    /** Label small emphasized: 11sp / 16sp, weight 700. */
    public static final TypeRole LABEL_SMALL_EMPHASIZED =
            new TypeRole("label-small-emphasized", 11, 16, 0.5, 700);
    /** Body large emphasized: 16sp / 24sp, weight 500. */
    public static final TypeRole BODY_LARGE_EMPHASIZED =
            new TypeRole("body-large-emphasized", 16, 24, 0.15, 500);
    /** Body medium emphasized: 14sp / 20sp, weight 500. */
    public static final TypeRole BODY_MEDIUM_EMPHASIZED =
            new TypeRole("body-medium-emphasized", 14, 20, 0.25, 500);
    /** Body small emphasized: 12sp / 16sp, weight 500. */
    public static final TypeRole BODY_SMALL_EMPHASIZED =
            new TypeRole("body-small-emphasized", 12, 16, 0.4, 500);

    /** All 15 emphasized roles in spec order (same order as {@link #ALL}). */
    public static final TypeRole[] ALL_EMPHASIZED = {
        DISPLAY_LARGE_EMPHASIZED,
        DISPLAY_MEDIUM_EMPHASIZED,
        DISPLAY_SMALL_EMPHASIZED,
        HEADLINE_LARGE_EMPHASIZED,
        HEADLINE_MEDIUM_EMPHASIZED,
        HEADLINE_SMALL_EMPHASIZED,
        TITLE_LARGE_EMPHASIZED,
        TITLE_MEDIUM_EMPHASIZED,
        TITLE_SMALL_EMPHASIZED,
        LABEL_LARGE_EMPHASIZED,
        LABEL_MEDIUM_EMPHASIZED,
        LABEL_SMALL_EMPHASIZED,
        BODY_LARGE_EMPHASIZED,
        BODY_MEDIUM_EMPHASIZED,
        BODY_SMALL_EMPHASIZED
    };

    /** All 15 roles in spec order. */
    public static final TypeRole[] ALL = {
        DISPLAY_LARGE, DISPLAY_MEDIUM, DISPLAY_SMALL,
        HEADLINE_LARGE, HEADLINE_MEDIUM, HEADLINE_SMALL,
        TITLE_LARGE, TITLE_MEDIUM, TITLE_SMALL,
        LABEL_LARGE, LABEL_MEDIUM, LABEL_SMALL,
        BODY_LARGE, BODY_MEDIUM, BODY_SMALL
    };

    /**
     * Looks up a role by name.
     *
     * @param name role name such as {@code label-large}
     * @return the matching role, or {@link #BODY_MEDIUM} if unknown
     */
    public static TypeRole forName(String name) {
        for (TypeRole role : ALL) {
            if (role.name().equals(name)) {
                return role;
            }
        }
        for (TypeRole role : ALL_EMPHASIZED) {
            if (role.name().equals(name)) {
                return role;
            }
        }
        return BODY_MEDIUM;
    }
}
