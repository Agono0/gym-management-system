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

public final class M3Icon extends StackPane {

    public static final double DEFAULT_SIZE = 24;
    public static final double SMALL_SIZE = 20;
    public static final double XSMALL_SIZE = 18;

    private static final String UNKNOWN_PLACEHOLDER_PATH =
            "M12 2a10 10 0 1 0 0 20 10 10 0 1 0 0-20zm0 2.5a7.5 7.5 0 1 1 0 15 7.5 7.5 0 1 1 0-15z";

    private static final Set<String> DIRECTIONAL = Set.of(
            "arrow_back", "arrow_forward", "chevron_left", "chevron_right", "back", "undo",
            "logout");

    private static final Set<String> WARNED_UNKNOWN_NAMES = ConcurrentHashMap.newKeySet();

    private final StringProperty symbolName = new SimpleStringProperty(this, "symbolName");

    private final DoubleProperty size = new SimpleDoubleProperty(this, "size", DEFAULT_SIZE);

    public M3Icon() {
        getStyleClass().add("m3-icon");
        setMinSize(DEFAULT_SIZE, DEFAULT_SIZE);
        setPrefSize(DEFAULT_SIZE, DEFAULT_SIZE);
        setMaxSize(DEFAULT_SIZE, DEFAULT_SIZE);
        symbolNameProperty().addListener((obs, oldV, name) -> renderSymbol(name));
        getChildren().addListener((javafx.collections.ListChangeListener<javafx.scene.Node>) c -> applySizeScale());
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

    public StringProperty nameProperty() {
        return symbolName;
    }

    public String getName() {
        return symbolName.get();
    }

    public void setName(String name) {
        symbolName.set(name);
    }

    public DoubleProperty sizeProperty() {
        return size;
    }

    public double getSize() {
        return size.get();
    }

    public void setSize(double size) {
        this.size.set(size);
    }

    public StringProperty symbolNameProperty() {
        return symbolName;
    }

    public String getSymbolName() {
        return symbolName.get();
    }

    public void setSymbolName(String symbolName) {
        this.symbolName.set(symbolName);
    }

    public static M3Icon symbol(String name) {
        M3Icon icon = new M3Icon();
        icon.setSymbolName(name);
        return icon;
    }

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

    private static void warnUnknownIcon(String name) {
        if (WARNED_UNKNOWN_NAMES.add(name)) {
            System.err.println("[m3fx] M3Icon: unknown icon name '" + name
                    + "' - rendering a neutral placeholder. See M3Icons.names() for the catalog.");
        }
    }

    static String placeholderPathForTesting() {
        return UNKNOWN_PLACEHOLDER_PATH;
    }

    public static M3Icon ofGlyph(String glyph) {
        M3Icon icon = new M3Icon();
        javafx.scene.control.Label label = new javafx.scene.control.Label(glyph == null ? "" : glyph);
        label.getStyleClass().add("m3-icon-glyph");
        icon.getChildren().add(label);
        return icon;
    }

    public static M3Icon ofSvg(String svgPath) {
        M3Icon icon = new M3Icon();
        icon.setSvgContent(svgPath);
        return icon;
    }

    public void setSvgContent(String svgPath) {
        getChildren().clear();
        SVGPath svg = new SVGPath();
        svg.setContent(svgPath == null ? "" : svgPath);
        svg.getStyleClass().add("m3-icon-svg");
        getChildren().add(svg);
        applySizeScale();
    }

    private void applySizeScale() {
        double d = size.get();
        if (!(d > 0) || Double.isInfinite(d)) {
            return;
        }
        double k = d / DEFAULT_SIZE;
        String name = getSymbolName();
        boolean mirrored = name != null && DIRECTIONAL.contains(name) && M3Fonts.isRtl(this);
        for (javafx.scene.Node n : getChildren()) {
            n.setScaleX(mirrored ? -k : k);
            n.setScaleY(k);
        }
    }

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

    public static Region wrap(Node node, double size) {
        StackPane box = new StackPane(node);
        box.getStyleClass().add("m3-icon");
        box.setMinSize(size, size);
        box.setPrefSize(size, size);
        box.setMaxSize(size, size);
        return box;
    }
}
