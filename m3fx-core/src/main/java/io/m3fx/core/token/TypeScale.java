package io.m3fx.core.token;

public final class TypeScale {

    private TypeScale() {}

    public static final String DEFAULT_FAMILY = "Roboto";

    public static final TypeRole DISPLAY_LARGE = new TypeRole("display-large", 57, 64, -0.2, 400);
    public static final TypeRole DISPLAY_MEDIUM = new TypeRole("display-medium", 45, 52, 0, 400);
    public static final TypeRole DISPLAY_SMALL = new TypeRole("display-small", 36, 44, 0, 400);
    public static final TypeRole HEADLINE_LARGE = new TypeRole("headline-large", 32, 40, 0, 400);
    public static final TypeRole HEADLINE_MEDIUM = new TypeRole("headline-medium", 28, 36, 0, 400);
    public static final TypeRole HEADLINE_SMALL = new TypeRole("headline-small", 24, 32, 0, 400);
    public static final TypeRole TITLE_LARGE = new TypeRole("title-large", 22, 28, 0, 400);
    public static final TypeRole TITLE_MEDIUM = new TypeRole("title-medium", 16, 24, 0.2, 500);
    public static final TypeRole TITLE_SMALL = new TypeRole("title-small", 14, 20, 0.1, 500);
    public static final TypeRole LABEL_LARGE = new TypeRole("label-large", 14, 20, 0.1, 500);
    public static final TypeRole LABEL_MEDIUM = new TypeRole("label-medium", 12, 16, 0.5, 500);
    public static final TypeRole LABEL_SMALL = new TypeRole("label-small", 11, 16, 0.5, 500);
    public static final TypeRole BODY_LARGE = new TypeRole("body-large", 16, 24, 0.5, 400);
    public static final TypeRole BODY_MEDIUM = new TypeRole("body-medium", 14, 20, 0.2, 400);
    public static final TypeRole BODY_SMALL = new TypeRole("body-small", 12, 16, 0.4, 400);

    public static final TypeRole DISPLAY_LARGE_EMPHASIZED =
            new TypeRole("display-large-emphasized", 57, 64, 0, 500);
    public static final TypeRole DISPLAY_MEDIUM_EMPHASIZED =
            new TypeRole("display-medium-emphasized", 45, 52, 0, 500);
    public static final TypeRole DISPLAY_SMALL_EMPHASIZED =
            new TypeRole("display-small-emphasized", 36, 44, 0, 500);
    public static final TypeRole HEADLINE_LARGE_EMPHASIZED =
            new TypeRole("headline-large-emphasized", 32, 40, 0, 500);
    public static final TypeRole HEADLINE_MEDIUM_EMPHASIZED =
            new TypeRole("headline-medium-emphasized", 28, 36, 0, 500);
    public static final TypeRole HEADLINE_SMALL_EMPHASIZED =
            new TypeRole("headline-small-emphasized", 24, 32, 0, 500);
    public static final TypeRole TITLE_LARGE_EMPHASIZED =
            new TypeRole("title-large-emphasized", 22, 28, 0, 500);
    public static final TypeRole TITLE_MEDIUM_EMPHASIZED =
            new TypeRole("title-medium-emphasized", 16, 24, 0.15, 700);
    public static final TypeRole TITLE_SMALL_EMPHASIZED =
            new TypeRole("title-small-emphasized", 14, 20, 0.1, 700);
    public static final TypeRole LABEL_LARGE_EMPHASIZED =
            new TypeRole("label-large-emphasized", 14, 20, 0.1, 700);
    public static final TypeRole LABEL_MEDIUM_EMPHASIZED =
            new TypeRole("label-medium-emphasized", 12, 16, 0.5, 700);
    public static final TypeRole LABEL_SMALL_EMPHASIZED =
            new TypeRole("label-small-emphasized", 11, 16, 0.5, 700);
    public static final TypeRole BODY_LARGE_EMPHASIZED =
            new TypeRole("body-large-emphasized", 16, 24, 0.15, 500);
    public static final TypeRole BODY_MEDIUM_EMPHASIZED =
            new TypeRole("body-medium-emphasized", 14, 20, 0.25, 500);
    public static final TypeRole BODY_SMALL_EMPHASIZED =
            new TypeRole("body-small-emphasized", 12, 16, 0.4, 500);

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

    public static final TypeRole[] ALL = {
        DISPLAY_LARGE, DISPLAY_MEDIUM, DISPLAY_SMALL,
        HEADLINE_LARGE, HEADLINE_MEDIUM, HEADLINE_SMALL,
        TITLE_LARGE, TITLE_MEDIUM, TITLE_SMALL,
        LABEL_LARGE, LABEL_MEDIUM, LABEL_SMALL,
        BODY_LARGE, BODY_MEDIUM, BODY_SMALL
    };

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
