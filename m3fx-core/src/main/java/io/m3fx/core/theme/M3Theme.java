package io.m3fx.core.theme;

import io.m3fx.core.color.dynamiccolor.ColorSpec;
import io.m3fx.core.color.dynamiccolor.DynamicScheme;
import io.m3fx.core.color.dynamiccolor.MaterialDynamicColors;
import io.m3fx.core.color.hct.Hct;
import io.m3fx.core.color.scheme.SchemeCmf;
import io.m3fx.core.color.scheme.SchemeContent;
import io.m3fx.core.color.scheme.SchemeExpressive;
import io.m3fx.core.color.scheme.SchemeFidelity;
import io.m3fx.core.color.scheme.SchemeFruitSalad;
import io.m3fx.core.color.scheme.SchemeMonochrome;
import io.m3fx.core.color.scheme.SchemeNeutral;
import io.m3fx.core.color.scheme.SchemeRainbow;
import io.m3fx.core.color.scheme.SchemeTonalSpot;
import io.m3fx.core.color.scheme.SchemeVibrant;
import java.util.EnumMap;
import java.util.Map;
import javafx.scene.paint.Color;

public final class M3Theme {

    public static final double CONTRAST_STANDARD = 0.0;
    public static final double CONTRAST_MEDIUM = 0.5;
    public static final double CONTRAST_HIGH = 1.0;

    private static final DynamicScheme.Platform PLATFORM = DynamicScheme.Platform.PHONE;

    private final Color seed;
    private final ThemeVariant variant;
    private final boolean dark;
    private final double contrast;
    private final ColorSpecVersion specVersion;
    private final Map<ColorRole, Color> colors;

    private M3Theme(
            Color seed, ThemeVariant variant, boolean dark, double contrast,
            ColorSpecVersion requestedSpecVersion) {
        this.seed = seed;
        this.variant = variant;
        this.dark = dark;
        this.contrast = contrast;
        DynamicScheme scheme = buildScheme(seed, variant, dark, contrast, requestedSpecVersion);
        this.specVersion = effectiveSpecVersion(scheme.specVersion);
        this.colors = resolve(scheme);
    }

    public static M3Theme fromSeed(Color seed, ThemeVariant variant, boolean dark, double contrast) {
        return fromSeed(
                seed, variant, dark, contrast,
                variant == ThemeVariant.CMF
                        ? ColorSpecVersion.SPEC_2026
                        : ColorSpecVersion.SPEC_2021);
    }

    public static M3Theme fromSeed(
            Color seed, ThemeVariant variant, boolean dark, double contrast,
            ColorSpecVersion specVersion) {
        if (seed == null) {
            throw new IllegalArgumentException("seed must not be null");
        }
        if (variant == null) {
            throw new IllegalArgumentException("variant must not be null");
        }
        if (specVersion == null) {
            throw new IllegalArgumentException("specVersion must not be null");
        }
        return new M3Theme(seed, variant, dark, contrast, specVersion);
    }

    public static M3Theme fromSeed(Color seed, ThemeVariant variant, boolean dark) {
        return fromSeed(seed, variant, dark, CONTRAST_STANDARD);
    }

    public static M3Theme baseline(boolean dark) {
        return fromSeed(Color.web("#6750A4"), ThemeVariant.TONAL_SPOT, dark, CONTRAST_STANDARD);
    }

    public Color seed() {
        return seed;
    }

    public ThemeVariant variant() {
        return variant;
    }

    public boolean dark() {
        return dark;
    }

    public double contrast() {
        return contrast;
    }

    public ColorSpecVersion specVersion() {
        return specVersion;
    }

    public Color get(ColorRole role) {
        return colors.get(role);
    }

    public String toCss() {
        StringBuilder sb = new StringBuilder(8192);
        sb.append(".root {\n");
        for (ColorRole role : ColorRole.values()) {
            Color color = get(role);
            sb.append("  ").append(role.cssVariable()).append(": ").append(toWeb(color)).append(";\n");
            sb.append("  ").append(role.cssVariable()).append("-a08: ").append(toRgba(color, 0.08)).append(";\n");
            sb.append("  ").append(role.cssVariable()).append("-a10: ").append(toRgba(color, 0.10)).append(";\n");
            sb.append("  ").append(role.cssVariable()).append("-a12: ").append(toRgba(color, 0.12)).append(";\n");
            sb.append("  ").append(role.cssVariable()).append("-a16: ").append(toRgba(color, 0.16)).append(";\n");
            sb.append("  ").append(role.cssVariable()).append("-a15: ").append(toRgba(color, 0.15)).append(";\n");
            sb.append("  ").append(role.cssVariable()).append("-a18: ").append(toRgba(color, 0.18)).append(";\n");
            sb.append("  ").append(role.cssVariable()).append("-a20: ").append(toRgba(color, 0.20)).append(";\n");
            sb.append("  ").append(role.cssVariable()).append("-a22: ").append(toRgba(color, 0.22)).append(";\n");
            sb.append("  ").append(role.cssVariable()).append("-a25: ").append(toRgba(color, 0.25)).append(";\n");
            sb.append("  ").append(role.cssVariable()).append("-a38: ").append(toRgba(color, 0.38)).append(";\n");
        }
        sb.append("}\n");
        return sb.toString();
    }

    public static String toWeb(Color color) {
        int r = (int) Math.round(color.getRed() * 255);
        int g = (int) Math.round(color.getGreen() * 255);
        int b = (int) Math.round(color.getBlue() * 255);
        return String.format("#%02x%02x%02x", r, g, b);
    }

    public static String toRgba(Color color, double alpha) {
        int r = (int) Math.round(color.getRed() * 255);
        int g = (int) Math.round(color.getGreen() * 255);
        int b = (int) Math.round(color.getBlue() * 255);
        return String.format("rgba(%d, %d, %d, %.2f)", r, g, b, alpha);
    }

    public static int toArgb(Color color) {
        int a = (int) Math.round(color.getOpacity() * 255);
        int r = (int) Math.round(color.getRed() * 255);
        int g = (int) Math.round(color.getGreen() * 255);
        int b = (int) Math.round(color.getBlue() * 255);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static Color fromArgb(int argb) {
        int a = (argb >> 24) & 0xFF;
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        return Color.rgb(r, g, b, a / 255.0);
    }

    private static DynamicScheme buildScheme(
            Color seed, ThemeVariant variant, boolean dark, double contrast,
            ColorSpecVersion requestedSpecVersion) {
        if (variant == ThemeVariant.CMF && requestedSpecVersion != ColorSpecVersion.SPEC_2026) {
            throw new IllegalArgumentException(
                    "CMF variant is only defined for SPEC_2026, got " + requestedSpecVersion);
        }
        Hct source = Hct.fromInt(toArgb(seed));
        ColorSpec.SpecVersion specVersion = internalSpecVersion(requestedSpecVersion);
        return switch (variant) {
            case VIBRANT -> new SchemeVibrant(source, dark, contrast, specVersion, PLATFORM);
            case EXPRESSIVE -> new SchemeExpressive(source, dark, contrast, specVersion, PLATFORM);
            case NEUTRAL -> new SchemeNeutral(source, dark, contrast, specVersion, PLATFORM);
            case MONOCHROME -> new SchemeMonochrome(source, dark, contrast, specVersion, PLATFORM);
            case FIDELITY -> new SchemeFidelity(source, dark, contrast, specVersion, PLATFORM);
            case CONTENT -> new SchemeContent(source, dark, contrast, specVersion, PLATFORM);
            case RAINBOW -> new SchemeRainbow(source, dark, contrast, specVersion, PLATFORM);
            case FRUIT_SALAD -> new SchemeFruitSalad(source, dark, contrast, specVersion, PLATFORM);
            case CMF -> new SchemeCmf(source, dark, contrast, specVersion, PLATFORM);
            case TONAL_SPOT -> new SchemeTonalSpot(source, dark, contrast, specVersion, PLATFORM);
        };
    }

    private static ColorSpec.SpecVersion internalSpecVersion(ColorSpecVersion specVersion) {
        return switch (specVersion) {
            case SPEC_2021 -> ColorSpec.SpecVersion.SPEC_2021;
            case SPEC_2025 -> ColorSpec.SpecVersion.SPEC_2025;
            case SPEC_2026 -> ColorSpec.SpecVersion.SPEC_2026;
        };
    }

    private static ColorSpecVersion effectiveSpecVersion(ColorSpec.SpecVersion specVersion) {
        return switch (specVersion) {
            case SPEC_2021 -> ColorSpecVersion.SPEC_2021;
            case SPEC_2025 -> ColorSpecVersion.SPEC_2025;
            case SPEC_2026 -> ColorSpecVersion.SPEC_2026;
        };
    }

    private static Map<ColorRole, Color> resolve(DynamicScheme scheme) {
        MaterialDynamicColors mdc = new MaterialDynamicColors();
        Map<ColorRole, Color> map = new EnumMap<>(ColorRole.class);
        map.put(ColorRole.PRIMARY, fromArgb(mdc.primary().getArgb(scheme)));
        map.put(ColorRole.PRIMARY_DIM, fromArgb(mdc.primaryDim().getArgb(scheme)));
        map.put(ColorRole.ON_PRIMARY, fromArgb(mdc.onPrimary().getArgb(scheme)));
        map.put(ColorRole.PRIMARY_CONTAINER, fromArgb(mdc.primaryContainer().getArgb(scheme)));
        map.put(ColorRole.ON_PRIMARY_CONTAINER, fromArgb(mdc.onPrimaryContainer().getArgb(scheme)));
        map.put(ColorRole.PRIMARY_FIXED, fromArgb(mdc.primaryFixed().getArgb(scheme)));
        map.put(ColorRole.PRIMARY_FIXED_DIM, fromArgb(mdc.primaryFixedDim().getArgb(scheme)));
        map.put(ColorRole.ON_PRIMARY_FIXED, fromArgb(mdc.onPrimaryFixed().getArgb(scheme)));
        map.put(
                ColorRole.ON_PRIMARY_FIXED_VARIANT,
                fromArgb(mdc.onPrimaryFixedVariant().getArgb(scheme)));
        map.put(ColorRole.INVERSE_PRIMARY, fromArgb(mdc.inversePrimary().getArgb(scheme)));
        map.put(ColorRole.SECONDARY, fromArgb(mdc.secondary().getArgb(scheme)));
        map.put(ColorRole.SECONDARY_DIM, fromArgb(mdc.secondaryDim().getArgb(scheme)));
        map.put(ColorRole.ON_SECONDARY, fromArgb(mdc.onSecondary().getArgb(scheme)));
        map.put(ColorRole.SECONDARY_CONTAINER, fromArgb(mdc.secondaryContainer().getArgb(scheme)));
        map.put(
                ColorRole.ON_SECONDARY_CONTAINER,
                fromArgb(mdc.onSecondaryContainer().getArgb(scheme)));
        map.put(ColorRole.SECONDARY_FIXED, fromArgb(mdc.secondaryFixed().getArgb(scheme)));
        map.put(ColorRole.SECONDARY_FIXED_DIM, fromArgb(mdc.secondaryFixedDim().getArgb(scheme)));
        map.put(ColorRole.ON_SECONDARY_FIXED, fromArgb(mdc.onSecondaryFixed().getArgb(scheme)));
        map.put(
                ColorRole.ON_SECONDARY_FIXED_VARIANT,
                fromArgb(mdc.onSecondaryFixedVariant().getArgb(scheme)));
        map.put(ColorRole.TERTIARY, fromArgb(mdc.tertiary().getArgb(scheme)));
        map.put(ColorRole.TERTIARY_DIM, fromArgb(mdc.tertiaryDim().getArgb(scheme)));
        map.put(ColorRole.ON_TERTIARY, fromArgb(mdc.onTertiary().getArgb(scheme)));
        map.put(ColorRole.TERTIARY_CONTAINER, fromArgb(mdc.tertiaryContainer().getArgb(scheme)));
        map.put(
                ColorRole.ON_TERTIARY_CONTAINER,
                fromArgb(mdc.onTertiaryContainer().getArgb(scheme)));
        map.put(ColorRole.TERTIARY_FIXED, fromArgb(mdc.tertiaryFixed().getArgb(scheme)));
        map.put(ColorRole.TERTIARY_FIXED_DIM, fromArgb(mdc.tertiaryFixedDim().getArgb(scheme)));
        map.put(ColorRole.ON_TERTIARY_FIXED, fromArgb(mdc.onTertiaryFixed().getArgb(scheme)));
        map.put(
                ColorRole.ON_TERTIARY_FIXED_VARIANT,
                fromArgb(mdc.onTertiaryFixedVariant().getArgb(scheme)));
        map.put(ColorRole.ERROR, fromArgb(mdc.error().getArgb(scheme)));
        map.put(ColorRole.ERROR_DIM, fromArgb(mdc.errorDim().getArgb(scheme)));
        map.put(ColorRole.ON_ERROR, fromArgb(mdc.onError().getArgb(scheme)));
        map.put(ColorRole.ERROR_CONTAINER, fromArgb(mdc.errorContainer().getArgb(scheme)));
        map.put(ColorRole.ON_ERROR_CONTAINER, fromArgb(mdc.onErrorContainer().getArgb(scheme)));
        map.put(ColorRole.BACKGROUND, fromArgb(mdc.background().getArgb(scheme)));
        map.put(ColorRole.ON_BACKGROUND, fromArgb(mdc.onBackground().getArgb(scheme)));
        map.put(ColorRole.SURFACE, fromArgb(mdc.surface().getArgb(scheme)));
        map.put(ColorRole.ON_SURFACE, fromArgb(mdc.onSurface().getArgb(scheme)));
        map.put(ColorRole.SURFACE_VARIANT, fromArgb(mdc.surfaceVariant().getArgb(scheme)));
        map.put(ColorRole.ON_SURFACE_VARIANT, fromArgb(mdc.onSurfaceVariant().getArgb(scheme)));
        map.put(ColorRole.SURFACE_DIM, fromArgb(mdc.surfaceDim().getArgb(scheme)));
        map.put(ColorRole.SURFACE_BRIGHT, fromArgb(mdc.surfaceBright().getArgb(scheme)));
        map.put(
                ColorRole.SURFACE_CONTAINER_LOWEST,
                fromArgb(mdc.surfaceContainerLowest().getArgb(scheme)));
        map.put(
                ColorRole.SURFACE_CONTAINER_LOW,
                fromArgb(mdc.surfaceContainerLow().getArgb(scheme)));
        map.put(ColorRole.SURFACE_CONTAINER, fromArgb(mdc.surfaceContainer().getArgb(scheme)));
        map.put(
                ColorRole.SURFACE_CONTAINER_HIGH,
                fromArgb(mdc.surfaceContainerHigh().getArgb(scheme)));
        map.put(
                ColorRole.SURFACE_CONTAINER_HIGHEST,
                fromArgb(mdc.surfaceContainerHighest().getArgb(scheme)));
        map.put(ColorRole.SURFACE_TINT, fromArgb(mdc.surfaceTint().getArgb(scheme)));
        map.put(ColorRole.INVERSE_SURFACE, fromArgb(mdc.inverseSurface().getArgb(scheme)));
        map.put(ColorRole.INVERSE_ON_SURFACE, fromArgb(mdc.inverseOnSurface().getArgb(scheme)));
        map.put(ColorRole.OUTLINE, fromArgb(mdc.outline().getArgb(scheme)));
        map.put(ColorRole.OUTLINE_VARIANT, fromArgb(mdc.outlineVariant().getArgb(scheme)));
        map.put(ColorRole.SCRIM, fromArgb(mdc.scrim().getArgb(scheme)));
        map.put(ColorRole.SHADOW, fromArgb(mdc.shadow().getArgb(scheme)));
        return map;
    }
}
