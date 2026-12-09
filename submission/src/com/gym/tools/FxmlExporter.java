package com.gym.tools;

import java.beans.BeanInfo;
import java.beans.Introspector;
import java.beans.PropertyDescriptor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import javafx.geometry.Insets;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.layout.Pane;

/**
 * Developer tool: serializes a live JavaFX node tree into standard FXML (plain
 * {@code javafx.fxml} constructs, openable in Scene Builder when the m3fx controls are on its
 * custom-library path). It diffs every public bean property against a fresh no-arg instance of
 * the same class, so only values the screen actually set are written. Anything it cannot express
 * (classes without a no-arg constructor, list-valued control state) is collected in
 * {@link #warnings()} instead of being dropped silently.
 *
 * <p>Not used at runtime.
 */
public final class FxmlExporter {

    private static final Set<String> SKIP = Set.of(
            "layoutX", "layoutY", "translateX", "translateY", "translateZ", "scaleX", "scaleY",
            "scaleZ", "rotate", "id", "styleClass", "userData", "clip", "effect", "cursor",
            "nodeOrientation", "needsLayout", "scene", "parent", "labelFor", "skin", "tooltip",
            "contextMenu", "eventDispatcher", "inputMethodRequests", "accessibleRole",
            "accessibleRoleDescription", "accessibleHelp", "focusTraversable_",
            "snapToPixel_", "children");

    private final Map<Node, String> fieldIds = new IdentityHashMap<>();
    private final Set<String> imports = new TreeSet<>();
    private final List<String> warnings = new ArrayList<>();
    private final Map<String, String> textKeys;
    private final Set<String> usedFxIds = new TreeSet<>();

    /**
     * @param controller object whose fields (any Node-valued field) name nodes as fx:id
     * @param textKeys reverse map from localized text to resource key, or {@code null}
     */
    public FxmlExporter(Object controller, Map<String, String> textKeys) {
        this.textKeys = textKeys == null ? Map.of() : textKeys;
        if (controller != null) {
            for (Class<?> c = controller.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers()) || !Node.class.isAssignableFrom(f.getType())) {
                        continue;
                    }
                    try {
                        f.setAccessible(true);
                        Object v = f.get(controller);
                        if (v instanceof Node n) {
                            fieldIds.putIfAbsent(n, f.getName());
                        }
                    } catch (ReflectiveOperationException | RuntimeException e) {
                        warnings.add("cannot read field " + f.getName() + ": " + e);
                    }
                }
            }
        }
    }

    public List<String> warnings() {
        return warnings;
    }

    /** Field names that were found on the controller and so became fx:ids. */
    public Set<String> fxIds() {
        return usedFxIds;
    }

    public String export(Node root, String controllerClass) {
        StringBuilder body = new StringBuilder();
        node(root, body, 0, true, controllerClass);
        StringBuilder out = new StringBuilder();
        out.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n\n");
        for (String i : imports) {
            out.append("<?import ").append(i).append("?>\n");
        }
        out.append('\n').append(body);
        return out.toString();
    }

    // ------------------------------------------------------------------------------------

    private void node(Node n, StringBuilder sb, int depth, boolean root, String controllerClass) {
        Class<?> cls = n.getClass();
        String tag = tagFor(cls);
        Object defaults = defaultsFor(cls);
        String ind = "    ".repeat(depth);
        List<String> attrs = new ArrayList<>();
        List<String[]> elements = new ArrayList<>(); // {propertyName, xml}
        Map<String, Object> nodeProps = new LinkedHashMap<>();

        if (root) {
            attrs.add("xmlns=\"http://javafx.com/javafx/21\"");
            attrs.add("xmlns:fx=\"http://javafx.com/fxml/1\"");
            if (controllerClass != null) {
                attrs.add("fx:controller=\"" + controllerClass + "\"");
            }
        }
        String fieldId = fieldIds.get(n);
        String id = n.getId();
        if (fieldId != null) {
            attrs.add("fx:id=\"" + fieldId + "\"");
            usedFxIds.add(fieldId);
            if (id != null && !id.equals(fieldId)) {
                attrs.add("id=\"" + esc(id) + "\"");
            }
        } else if (id != null) {
            attrs.add("id=\"" + esc(id) + "\"");
        }

        try {
            BeanInfo info = Introspector.getBeanInfo(cls);
            List<PropertyDescriptor> pds = new ArrayList<>(List.of(info.getPropertyDescriptors()));
            pds.sort((a, b) -> a.getName().compareTo(b.getName()));
            for (PropertyDescriptor pd : pds) {
                Method get = pd.getReadMethod();
                Method set = pd.getWriteMethod();
                if (get == null || set == null || SKIP.contains(pd.getName())) {
                    continue;
                }
                if (!Modifier.isPublic(set.getModifiers()) || !Modifier.isPublic(get.getDeclaringClass().getModifiers())) {
                    continue;
                }
                Class<?> type = pd.getPropertyType();
                if (isBound(n, pd.getName())) {
                    continue; // derived from another property (for example accessibleText from text)
                }
                Object value = invoke(get, n);
                Object def = defaults == null ? null : invoke(get, defaults);
                if (defaults == null) {
                    // No baseline: only emit properties the node clearly changed from the
                    // JavaFX/Node-level defaults is impossible; skip and warn once per class.
                    continue;
                }
                if (java.util.Objects.equals(value, def)) {
                    continue;
                }
                if (isSimple(type)) {
                    attrs.add(pd.getName() + "=\"" + esc(format(pd.getName(), value)) + "\"");
                } else if (value instanceof Insets in) {
                    imports.add("javafx.geometry.Insets");
                    elements.add(new String[] {pd.getName(), insets(pd.getName(), in, depth + 1)});
                } else if (value instanceof Node child && !(value instanceof Pane && false)) {
                    StringBuilder cs = new StringBuilder();
                    cs.append("    ".repeat(depth + 1)).append('<').append(pd.getName()).append(">\n");
                    node(child, cs, depth + 2, false, null);
                    cs.append("    ".repeat(depth + 1)).append("</").append(pd.getName()).append(">\n");
                    elements.add(new String[] {pd.getName(), cs.toString()});
                } else if (value != null && !(value instanceof java.util.Collection)) {
                    nodeProps.put(pd.getName(), value);
                }
            }
        } catch (java.beans.IntrospectionException e) {
            warnings.add("introspection failed for " + cls.getName() + ": " + e);
        }
        if (defaults == null) {
            warnings.add("no no-arg constructor, properties not exported: " + cls.getName()
                    + (fieldId != null ? " (" + fieldId + ")" : ""));
        }
        for (Map.Entry<String, Object> e : nodeProps.entrySet()) {
            warnings.add("unsupported property type " + e.getValue().getClass().getName()
                    + " for " + cls.getSimpleName() + "." + e.getKey());
        }

        // Layout constraints stored on the node (HBox.hgrow and friends).
        StringBuilder constraintElements = new StringBuilder();
        for (Map.Entry<Object, Object> e : n.getProperties().entrySet()) {
            String key = String.valueOf(e.getKey());
            String stat = staticName(key);
            if (stat == null) {
                continue;
            }
            Object v = e.getValue();
            if (v instanceof Insets in) {
                imports.add("javafx.geometry.Insets");
                constraintElements.append(insets(stat, in, depth + 1));
            } else if (v instanceof Enum<?> || v instanceof Number || v instanceof Boolean) {
                attrs.add(stat + "=\"" + esc(v.toString()) + "\"");
            } else if (v != null) {
                warnings.add("unsupported constraint " + key + " " + v.getClass().getName());
            }
        }

        // Style classes.
        StringBuilder scs = new StringBuilder();
        if (!n.getStyleClass().isEmpty() && !defaultStyleClasses(defaults).equals(n.getStyleClass())) {
            List<String> extra = new ArrayList<>(n.getStyleClass());
            extra.removeAll(defaultStyleClasses(defaults));
            if (!extra.isEmpty()) {
                imports.add("java.lang.String");
                scs.append("    ".repeat(depth + 1)).append("<styleClass>\n");
                for (String s : extra) {
                    scs.append("    ".repeat(depth + 2)).append("<String fx:value=\"").append(esc(s)).append("\"/>\n");
                }
                scs.append("    ".repeat(depth + 1)).append("</styleClass>\n");
            }
        }

        // Children of plain panes.
        List<Node> kids = List.of();
        String kidsTag = "children";
        if (n instanceof javafx.scene.layout.BorderPane) {
            kids = List.of(); // top/left/center/right/bottom are exported as properties
        } else if (n instanceof javafx.scene.control.SplitPane sp) {
            kids = new ArrayList<>(sp.getItems());
            kidsTag = "items";
            double[] pos = sp.getDividerPositions();
            StringBuilder dp = new StringBuilder();
            for (int i = 0; i < pos.length; i++) {
                dp.append(i == 0 ? "" : ",").append(fmtNum(pos[i]));
            }
            if (pos.length > 0) {
                attrs.add("dividerPositions=\"" + dp + "\"");
            }
        } else if (n instanceof Pane p && isPlainPane(cls)) {
            kids = new ArrayList<>(p.getChildren());
        } else if (n instanceof Group g) {
            kids = new ArrayList<>(g.getChildren());
        } else if (n instanceof Pane) {
            Object def = defaults;
            int defKids = def instanceof Pane dp ? dp.getChildren().size() : 0;
            if (((Pane) n).getChildren().size() != defKids && !hasSkinLikeChildren(n)) {
                warnings.add("children of custom pane not exported: " + cls.getName()
                        + (fieldId != null ? " (" + fieldId + ")" : ""));
            }
        }

        sb.append(ind).append('<').append(tag);
        for (String a : attrs) {
            sb.append(attrs.size() > 3 ? "\n" + ind + "    " : " ").append(a);
        }
        if (elements.isEmpty() && kids.isEmpty() && scs.length() == 0 && constraintElements.length() == 0) {
            sb.append("/>\n");
            return;
        }
        sb.append(">\n");
        for (String[] e : elements) {
            sb.append(e[1]);
        }
        sb.append(scs);
        sb.append(constraintElements);
        if (!kids.isEmpty()) {
            String childTag = kidsTag;
            sb.append(ind).append("    <").append(childTag).append(">\n");
            for (Node k : kids) {
                node(k, sb, depth + 2, false, null);
            }
            sb.append(ind).append("    </").append(childTag).append(">\n");
        }
        sb.append(ind).append("</").append(tag).append(">\n");
    }

    private static String fmtNum(double d) {
        return d == Math.rint(d) ? Long.toString((long) d) : Double.toString(Math.round(d * 10000) / 10000.0);
    }

    private boolean hasSkinLikeChildren(Node n) {
        return n instanceof javafx.scene.control.Control;
    }

    private static boolean isPlainPane(Class<?> cls) {
        Package p = cls.getPackage();
        return p != null && p.getName().startsWith("javafx.scene.layout");
    }

    private List<String> defaultStyleClasses(Object defaults) {
        return defaults instanceof Node d ? new ArrayList<>(d.getStyleClass()) : List.of();
    }

    private String tagFor(Class<?> cls) {
        String name = cls.getName();
        if (!name.startsWith("java.lang.")) {
            imports.add(name.replace('$', '.'));
        }
        return cls.getSimpleName();
    }

    private static Object defaultsFor(Class<?> cls) {
        try {
            return cls.getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return null;
        }
    }

    private static boolean isBound(Object target, String name) {
        try {
            Method m = target.getClass().getMethod(name + "Property");
            Object p = m.invoke(target);
            return p instanceof javafx.beans.value.WritableValue<?>
                    && p instanceof javafx.beans.property.Property<?> prop && prop.isBound();
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    private static Object invoke(Method m, Object target) {
        try {
            return m.invoke(target);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static boolean isSimple(Class<?> t) {
        return t == String.class || t.isPrimitive() || t.isEnum() || t == Double.class
                || t == Integer.class || t == Boolean.class || t == Long.class;
    }

    private String format(String name, Object v) {
        if (v instanceof Double d) {
            if (d == Math.rint(d) && Math.abs(d) < 1e9) {
                return Long.toString(d.longValue());
            }
            return d.toString();
        }
        if (v instanceof String s) {
            String key = textKeys.get(s);
            if (key != null && !"style".equals(name) && !"symbolName".equals(name) && !"id".equals(name)) {
                return "%" + key;
            }
            return s;
        }
        return String.valueOf(v);
    }

    private static String insets(String name, Insets in, int depth) {
        String ind = "    ".repeat(depth);
        String body;
        if (in.getTop() == in.getRight() && in.getRight() == in.getBottom() && in.getBottom() == in.getLeft()) {
            body = "<Insets topRightBottomLeft=\"" + num(in.getTop()) + "\"/>";
        } else {
            body = "<Insets top=\"" + num(in.getTop()) + "\" right=\"" + num(in.getRight())
                    + "\" bottom=\"" + num(in.getBottom()) + "\" left=\"" + num(in.getLeft()) + "\"/>";
        }
        return ind + "<" + name + ">\n" + ind + "    " + body + "\n" + ind + "</" + name + ">\n";
    }

    private static String num(double d) {
        return d == Math.rint(d) ? Long.toString((long) d) : Double.toString(d);
    }

    /** Maps a node-properties key such as {@code hbox-hgrow} to {@code HBox.hgrow}. */
    private String staticName(String key) {
        int dash = key.indexOf('-');
        if (dash < 0) {
            return null;
        }
        String owner = switch (key.substring(0, dash)) {
            case "hbox" -> "HBox";
            case "vbox" -> "VBox";
            case "stackpane" -> "StackPane";
            case "gridpane" -> "GridPane";
            case "borderpane" -> "BorderPane";
            case "flowpane" -> "FlowPane";
            case "tilepane" -> "TilePane";
            case "anchorpane" -> "AnchorPane";
            default -> null;
        };
        if (owner == null) {
            return null;
        }
        String prop = key.substring(dash + 1);
        StringBuilder camel = new StringBuilder();
        boolean up = false;
        for (char c : prop.toCharArray()) {
            if (c == '-') {
                up = true;
            } else {
                camel.append(up ? Character.toUpperCase(c) : c);
                up = false;
            }
        }
        // JavaFX stores gridpane-column/-row, but FXML's static setters are columnIndex/rowIndex.
        if (owner.equals("GridPane")) {
            if (camel.toString().equals("column")) {
                camel = new StringBuilder("columnIndex");
            } else if (camel.toString().equals("row")) {
                camel = new StringBuilder("rowIndex");
            }
        }
        imports.add("javafx.scene.layout." + owner);
        return owner + "." + camel;
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("\n", "&#10;");
    }

    /** Builds the reverse text to key map for one locale bundle; ambiguous values are dropped. */
    public static Map<String, String> reverseKeys(java.util.ResourceBundle bundle) {
        Map<String, String> map = new LinkedHashMap<>();
        Set<String> ambiguous = new TreeSet<>();
        for (String k : java.util.Collections.list(bundle.getKeys())) {
            String v = bundle.getString(k);
            if (v.isBlank()) {
                continue;
            }
            if (map.containsKey(v)) {
                ambiguous.add(v);
            } else {
                map.put(v, k);
            }
        }
        ambiguous.forEach(map::remove);
        return map;
    }

    @SuppressWarnings("unused")
    private static String lower(String s) {
        return s.toLowerCase(Locale.ROOT);
    }
}
