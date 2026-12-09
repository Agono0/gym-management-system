package io.m3fx.core.token;

public final class ShapeTokens {

    private ShapeTokens() {}

    public static final double NONE = 0;
    public static final double EXTRA_SMALL = 4;
    public static final double SMALL = 8;
    public static final double MEDIUM = 12;
    public static final double LARGE = 16;
    public static final double LARGE_INCREASED = 20;
    public static final double EXTRA_LARGE = 28;
    public static final double EXTRA_LARGE_INCREASED = 32;
    public static final double EXTRA_EXTRA_LARGE = 48;
    public static final double FULL = 9999;

    @Deprecated
    public static final double EXPRESSIVE_LARGE_INCREASED = EXTRA_LARGE_INCREASED;

    @Deprecated
    public static final double EXPRESSIVE_EXTRA_EXTRA_LARGE = EXTRA_EXTRA_LARGE;

    public static double forName(String name) {
        return switch (name) {
            case "none" -> NONE;
            case "extra-small" -> EXTRA_SMALL;
            case "small" -> SMALL;
            case "medium" -> MEDIUM;
            case "large" -> LARGE;
            case "large-increased" -> LARGE_INCREASED;
            case "extra-large" -> EXTRA_LARGE;
            case "extra-large-increased" -> EXTRA_LARGE_INCREASED;
            case "extra-extra-large" -> EXTRA_EXTRA_LARGE;
            case "full" -> FULL;
            case null, default -> NONE;
        };
    }
}
