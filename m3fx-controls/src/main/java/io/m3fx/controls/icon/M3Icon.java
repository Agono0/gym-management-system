package io.m3fx.controls.icon;

import io.m3fx.controls.internal.M3Fonts;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.scene.Node;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.SVGPath;

/**
 * Shared M3 icon wrapper. JavaFX cannot render Material Symbols ligature fonts, so icons are
 * supplied either as catalog symbols ({@link M3Icons}), raw SVG path content, or short glyph text
 * when an icon font is set via CSS.
 *
 * <p>Unknown catalog names are reported, not swallowed: they render a small neutral placeholder
 * ring, log a single warning per unknown name to {@code System.err} and announce themselves as
 * {@code "unknown icon: <name>"} through the accessible text. They never throw.
 */
public final class M3Icon extends StackPane {

    /** Default M3 icon size in dp. */
    public static final double DEFAULT_SIZE = 24;
    /** Small M3 icon size in dp. */
    public static final double SMALL_SIZE = 20;
    /** Extra-small M3 icon size in dp. */
    public static final double XSMALL_SIZE = 18;

    /**
     * Neutral ring placeholder rendered for unknown symbol names (24x24 view box, matching the
     * bundled catalog paths).
     */
    private static final String UNKNOWN_PLACEHOLDER_PATH =
            "M12 2a10 10 0 1 0 0 20 10 10 0 1 0 0-20zm0 2.5a7.5 7.5 0 1 1 0 15 7.5 7.5 0 1 1 0-15z";

    /**
     * Symbols whose meaning is a direction. In a right-to-left layout they point the other way;
     * every other glyph in the catalog is an object or a state and is never mirrored, because a
     * flipped person or barbell is a defect rather than localisation.
     */
    private static final Set<String> DIRECTIONAL = Set.of(
            "arrow_back", "arrow_forward", "chevron_left", "chevron_right", "back", "undo",
            "logout");

    /** Unknown names already warned about, so each distinct name logs exactly one warning. */
    private static final Set<String> WARNED_UNKNOWN_NAMES = ConcurrentHashMap.newKeySet();

    private final StringProperty symbolName = new SimpleStringProperty(this, "symbolName");

    private final DoubleProperty size = new SimpleDoubleProperty(this, "size", DEFAULT_SIZE);

    /** Creates an empty icon node. */
    public M3Icon() {
        getStyleClass().add("m3-icon");
        setMinSize(DEFAULT_SIZE, DEFAULT_SIZE);
        setPrefSize(DEFAULT_SIZE, DEFAULT_SIZE);
        setMaxSize(DEFAULT_SIZE, DEFAULT_SIZE);
        // FXML/Scene Builder friendly: <M3Icon symbolName="search"/> renders the catalog icon.
        symbolNameProperty().addListener((obs, oldV, name) -> renderSymbol(name));
        getChildren().addListener((javafx.collections.ListChangeListener<javafx.scene.Node>) c -> applySizeScale());
        // The scene root's orientation changes when the language does, and a direction-bearing
        // glyph has to follow it without the screen being rebuilt.
        effectiveNodeOrientationProperty().addListener((obs, oldV, newV) -> applySizeScale());
        size.addListener((obs, oldV, v) -> {
            double d = v.doubleValue();
            if (d > 0 && !Double.isInfinite(d)) {
                setMinSize(d, d);
                setPrefSize(d, d);
                setMaxSize(d, d);
                applySizeScale();
            }
        });
    }

    /** Alias of {@link #symbolNameProperty()} under the shorter bean name {@code name}. */
    public StringProperty nameProperty() {
        return symbolName;
    }

    /** Returns the catalog symbol name (alias of {@link #getSymbolName()}). */
    public String getName() {
        return symbolName.get();
    }

    /** Sets the catalog symbol name (alias of {@link #setSymbolName(String)}). */
    public void setName(String name) {
        symbolName.set(name);
    }

    /** Returns the icon edge length property in px; setting it resizes min, pref and max size. */
    public DoubleProperty sizeProperty() {
        return size;
    }

    /** Returns the icon edge length in px (default {@link #DEFAULT_SIZE}). */
    public double getSize() {
        return size.get();
    }

    /**
     * Sets the icon edge length, square, in px.
     *
     * @param size edge length, ignored when not positive and finite
     */
    public void setSize(double size) {
        this.size.set(size);
    }

    /** Returns the catalog symbol name property (FXML-settable). */
    public StringProperty symbolNameProperty() {
        return symbolName;
    }

    /** Returns the catalog symbol name. */
    public String getSymbolName() {
        return symbolName.get();
    }

    /**
     * Sets the catalog symbol name and renders it.
     *
     * @param symbolName catalog name such as {@code search}, may be {@code null} to clear
     */
    public void setSymbolName(String symbolName) {
        this.symbolName.set(symbolName);
    }

    /**
     * Creates an icon from the bundled {@link M3Icons} catalog.
     *
     * <p>Never throws. If {@code name} is not in the catalog, the icon renders a small neutral
     * ring placeholder, announces itself through the accessible text as
     * {@code "unknown icon: <name>"} and logs one warning per distinct unknown name to
     * {@code System.err} so typos surface during development without spamming the log when an app
     * builds icons dynamically from data. A {@code null} name renders an empty icon without a
     * warning (the documented "clear" behavior). See {@link M3Icons#names()} for the valid names.
     *
     * @param name catalog name such as {@code search}
     * @return the icon node
     */
    public static M3Icon symbol(String name) {
        M3Icon icon = new M3Icon();
        // Route through the property so property-based consumers see the name too; the
        // property listener renders it (same behavior as calling renderSymbol directly).
        icon.setSymbolName(name);
        return icon;
    }

    /**
     * Renders a catalog name on this icon: the bundled SVG path for known names, the neutral
     * placeholder ring plus a one-time warning for unknown ones, and an empty glyph when the name
     * is {@code null} (the documented way to clear {@code setSymbolName}).
     *
     * @param name catalog name, may be {@code null} to clear
     */
    private void renderSymbol(String name) {
        if (name == null) {
            setSvgContent("");
            setAccessibleText(null);
            return;
        }
        String path = M3Icons.pathFor(name);
        if (path == null) {
            warnUnknownIcon(name);
            setSvgContent(UNKNOWN_PLACEHOLDER_PATH);
            setAccessibleText("unknown icon: " + name);
        } else {
            setSvgContent(path);
            setAccessibleText(name);
        }
    }

    /** Logs a single warning per distinct unknown icon name to {@code System.err}. */
    private static void warnUnknownIcon(String name) {
        if (WARNED_UNKNOWN_NAMES.add(name)) {
            System.err.println("[m3fx] M3Icon: unknown icon name '" + name
                    + "' - rendering a neutral placeholder. See M3Icons.names() for the catalog.");
        }
    }

    /** The neutral ring placeholder path (package-private for tests). */
    static String placeholderPathForTesting() {
        return UNKNOWN_PLACEHOLDER_PATH;
    }

    /**
     * Creates an icon from a single glyph character (rendered with the current icon font).
     *
     * @param glyph the glyph text
     * @return the icon node
     */
    public static M3Icon ofGlyph(String glyph) {
        M3Icon icon = new M3Icon();
        javafx.scene.control.Label label = new javafx.scene.control.Label(glyph == null ? "" : glyph);
        label.getStyleClass().add("m3-icon-glyph");
        icon.getChildren().add(label);
        return icon;
    }

    /**
     * Creates an icon from an SVG path string.
     *
     * @param svgPath path content (the {@code d} attribute)
     * @return the icon node
     */
    public static M3Icon ofSvg(String svgPath) {
        M3Icon icon = new M3Icon();
        icon.setSvgContent(svgPath);
        return icon;
    }

    /**
     * Sets SVG path content on this icon.
     *
     * @param svgPath path content
     */
    public void setSvgContent(String svgPath) {
        getChildren().clear();
        SVGPath svg = new SVGPath();
        svg.setContent(svgPath == null ? "" : svgPath);
        svg.getStyleClass().add("m3-icon-svg");
        getChildren().add(svg);
        applySizeScale();
    }

    /** Scales every child to the {@code size} property so the content follows the box. */
    private void applySizeScale() {
        double d = size.get();
        if (!(d > 0) || Double.isInfinite(d)) {
            return;
        }
        double k = d / DEFAULT_SIZE;
        // A null name is the normal case for raw SVG and glyph icons, and Set.of throws on a null
        // lookup key, so the name is tested before the set is asked about it.
        String name = getSymbolName();
        boolean mirrored = name != null && DIRECTIONAL.contains(name) && M3Fonts.isRtl(this);
        for (javafx.scene.Node n : getChildren()) {
            // Every child kind (catalog/SVG path, glyph label, custom node) follows the size.
            n.setScaleX(mirrored ? -k : k);
            n.setScaleY(k);
        }
    }

    /**
     * Re-applies size and direction to every icon under {@code root}. The right-to-left marker is
     * a style class on the scene root as well as a node orientation, and a style class added to an
     * ancestor does not reach a node listener, so the app refreshes the tree when it applies a
     * language instead of relying on the orientation property alone.
     *
     * @param root the subtree to refresh, may be {@code null}
     */
    public static void refreshAll(Node root) {
        if (root instanceof M3Icon icon) {
            icon.applySizeScale();
        }
        if (root instanceof javafx.scene.Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                refreshAll(child);
            }
        }
    }

    /**
     * Wraps any node as a fixed-size icon.
     *
     * @param node the graphic node
     * @param size icon box size in px
     * @return a sized wrapper
     */
    public static Region wrap(Node node, double size) {
        StackPane box = new StackPane(node);
        box.getStyleClass().add("m3-icon");
        box.setMinSize(size, size);
        box.setPrefSize(size, size);
        box.setMaxSize(size, size);
        return box;
    }
}
