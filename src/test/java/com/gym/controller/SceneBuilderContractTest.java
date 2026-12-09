package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javafx.application.Platform;
import javafx.beans.value.WritableValue;
import javafx.collections.ObservableList;
import javafx.collections.ObservableMap;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.NodeList;

class SceneBuilderContractTest {

    private static final String BUNDLE = "com.gym.i18n.messages";
    private static final String BUNDLE_AR = "com.gym.i18n.messages_ar";

    private static final String SHOWCASE = "main";

    private static final Set<String> TEXT_ATTRIBUTES = Set.of(
            "text", "title", "labelText", "supportingText", "promptText", "headline", "supporting",
            "deltaText", "accessibleText", "placeholderText", "emptyText", "helperText", "caption");

    private static final Pattern PLACEHOLDER =
            Pattern.compile("[-\\u2013\\u2014\\u00b7\\s0-9.,:|/]*");

    private static final Pattern STRUCTURE = Pattern.compile(
            "new\\s+(VBox|HBox|GridPane|FlowPane|BorderPane|StackPane|ScrollPane|TilePane"
                    + "|AnchorPane|Pane|Region|Label|Separator|SplitPane)\\s*\\(");

    private static final Pattern DECLARATION = Pattern.compile(
            "^\\s*(?:private|public|protected)\\s+[\\w<>\\[\\], ]+\\s+\\w+\\s*=\\s*new\\s");

    private static final Map<String, String> CREATABLE = new ConcurrentHashMap<>();

    private static Stream<String> fxmlFiles() {
        return shippedFiles().stream();
    }

    private static List<String> shippedFiles() {
        URL dir = SceneBuilderContractTest.class.getResource("/fxml");
        Set<String> keys = new TreeSet<>();
        if (dir != null && "file".equals(dir.getProtocol())) {
            File[] files = new File(dir.getPath()).listFiles((d, name) -> name.endsWith(".fxml"));
            if (files != null) {
                for (File file : files) {
                    String name = file.getName();
                    keys.add(name.substring(0, name.length() - ".fxml".length()));
                }
            }
        }
        if (keys.isEmpty()) {
            for (Screen screen : Screen.values()) {
                keys.add(screen.key());
            }
            keys.add("launch-gate");
            keys.add(SHOWCASE);
        }
        return new ArrayList<>(keys);
    }

    @BeforeAll
    static void startToolkit() throws Exception {
        CompletableFuture<Void> started = new CompletableFuture<>();
        try {
            Platform.setImplicitExit(false);
            Platform.startup(() -> started.complete(null));
        } catch (IllegalStateException alreadyRunning) {
            started.complete(null);
        }
        started.get(30, TimeUnit.SECONDS);
    }


    @ParameterizedTest
    @MethodSource("fxmlFiles")
    void opensWithoutAPrebuiltController(String key) throws Exception {
        URL url = resource(key);
        ResourceBundle bundle = ResourceBundle.getBundle(BUNDLE);
        Parent root = onFx(() -> new FXMLLoader(url, bundle).load());
        assertNotNull(root, key + ".fxml produced no root node");
    }


    @ParameterizedTest
    @MethodSource("fxmlFiles")
    void namesItsController(String key) throws Exception {
        String declared = controllerName(key);
        if (declared == null) {
            assertEquals(SHOWCASE, key,
                    key + ".fxml names no fx:controller but is a screen of the app");
            return;
        }
        Class<?> controller = controllerFor(key);
        assertNotNull(controller.getConstructor(),
                declared + " has no public no-arg constructor for the editor to call");
        Class<?> registered = registeredControllerFor(key);
        if (registered != null) {
            assertEquals(registered.getName(), declared,
                    key + ".fxml must name " + registered.getName() + " as fx:controller");
        }
    }

    private static Class<?> registeredControllerFor(String key) {
        for (Screen screen : Screen.values()) {
            if (screen.key().equals(key)) {
                try {
                    return onFx(() -> screen.create().getClass());
                } catch (Exception cannotBuild) {
                    return null;
                }
            }
        }
        return null;
    }


    @ParameterizedTest
    @MethodSource("fxmlFiles")
    void everyElementTypeIsCreatable(String key) throws Exception {
        Doc doc = Doc.read(key);
        List<String> problems = new ArrayList<>();
        for (String type : doc.elementTypes()) {
            Class<?> resolved = doc.resolve(type);
            if (resolved == null) {
                problems.add(type + " (no <?import?> for it)");
                continue;
            }
            String problem = creationProblem(resolved);
            if (problem != null) {
                problems.add(type + " (" + problem + ")");
            }
        }
        assertEquals(List.of(), problems,
                key + ".fxml uses element types a design tool cannot instantiate");
    }


    @ParameterizedTest
    @MethodSource("fxmlFiles")
    void everyAttributeIsWritable(String key) throws Exception {
        Doc doc = Doc.read(key);
        List<String> problems = new ArrayList<>();
        for (Doc.El el : doc.elements) {
            String owner = el.type(doc);
            if (owner == null) {
                continue;
            }
            Class<?> ownerType = doc.resolve(owner);
            if (ownerType == null || !javafx.scene.Node.class.isAssignableFrom(ownerType)) {
                continue;
            }
            if (creationProblem(ownerType) != null) {
                continue;
            }
            for (Map.Entry<String, String> attribute : el.attributes.entrySet()) {
                String name = attribute.getKey();
                if (name.startsWith("fx:") || name.startsWith("xmlns")) {
                    continue;
                }
                if (name.startsWith("on") && attribute.getValue().startsWith("#")) {
                    continue;
                }
                if (!writable(ownerType, name, doc)) {
                    problems.add("<" + owner + " " + name + "=...>");
                }
            }
        }
        assertEquals(List.of(), problems,
                key + ".fxml sets attributes with no setter or property a design tool can write");
    }


    @ParameterizedTest
    @MethodSource("fxmlFiles")
    void everyHandlerResolves(String key) throws Exception {
        Doc doc = Doc.read(key);
        Class<?> controller = doc.controllerClass();
        List<String> problems = new ArrayList<>();
        for (Map.Entry<String, String> attribute : doc.handlers().entrySet()) {
            String handler = attribute.getValue().substring(1);
            if (controller == null) {
                problems.add(attribute.getKey() + "=\"" + attribute.getValue()
                        + "\" but the file names no controller");
                continue;
            }
            if (!callable(controller, handler)) {
                problems.add(attribute.getKey() + "=\"#" + handler + "\"");
            }
        }
        assertEquals(List.of(), problems,
                key + ".fxml names handlers the controller does not expose");
    }


    @ParameterizedTest
    @MethodSource("fxmlFiles")
    void everyFxIdIsInjected(String key) throws Exception {
        Doc doc = Doc.read(key);
        Class<?> controller = doc.controllerClass();
        if (controller == null) {
            assertTrue(doc.referencedIds().containsAll(doc.ids()),
                    key + ".fxml has no controller, so every fx:id must be a shared definition"
                            + " referenced with <fx:reference>");
            return;
        }
        Set<String> fields = injectedFields(controller);
        Set<String> missing = new LinkedHashSet<>();
        for (String id : doc.ids()) {
            if (fields.contains(id)) {
                continue;
            }
            if (doc.isSharedDefinition(id)) {
                continue;
            }
            missing.add(id);
        }
        assertEquals(Set.of(), missing,
                key + ".fxml has fx:ids no @FXML field in " + controller.getSimpleName()
                        + " receives (a node the controller never touches needs no fx:id)");
        Set<String> withoutId = new LinkedHashSet<>(fields);
        withoutId.removeAll(doc.ids());
        assertEquals(Set.of(), withoutId,
                controller.getSimpleName() + " declares @FXML fields no fx:id in " + key
                        + ".fxml injects");
    }


    @ParameterizedTest
    @MethodSource("fxmlFiles")
    void everyKeyResolvesInBothBundles(String key) throws Exception {
        Doc doc = Doc.read(key);
        ResourceBundle english = ResourceBundle.getBundle(BUNDLE);
        ResourceBundle arabic = ResourceBundle.getBundle(BUNDLE_AR);
        List<String> problems = new ArrayList<>();
        for (String used : doc.keys()) {
            String bundleKey = used.substring(1);
            if (!english.containsKey(bundleKey)) {
                problems.add(bundleKey + " (missing from messages.properties)");
            } else if (english.getString(bundleKey).isBlank()) {
                problems.add(bundleKey + " (blank in messages.properties)");
            }
            if (!arabic.containsKey(bundleKey)) {
                problems.add(bundleKey + " (missing from messages_ar.properties)");
            } else if (arabic.getString(bundleKey).isBlank()) {
                problems.add(bundleKey + " (blank in messages_ar.properties)");
            }
        }
        assertEquals(List.of(), problems, key + ".fxml uses keys the bundles do not define");
    }


    @ParameterizedTest
    @MethodSource("fxmlFiles")
    void hasNoInlineStyles(String key) throws Exception {
        String xml = Doc.read(key).xml;
        List<String> offenders = new ArrayList<>();
        Matcher style = Pattern.compile("\\sstyle=\"([^\"]*)\"").matcher(xml);
        while (style.find()) {
            offenders.add(style.group(1));
        }
        assertEquals(List.of(), offenders,
                key + ".fxml carries inline style= attributes; an inline style beats the theme"
                        + " stylesheet and survives the light/dark switch (move it to app.css)");
    }


    @ParameterizedTest
    @MethodSource("fxmlFiles")
    void hasNoLiteralUserVisibleText(String key) throws Exception {
        assumeTrue(!SHOWCASE.equals(key),
                "main.fxml is the developer showcase of the m3fx controls, not a screen of the app");
        Doc doc = Doc.read(key);
        List<String> problems = new ArrayList<>();
        for (Doc.El el : doc.elements) {
            String type = el.type(doc);
            for (Map.Entry<String, String> attribute : el.attributes.entrySet()) {
                String name = attribute.getKey();
                String value = attribute.getValue();
                if (!TEXT_ATTRIBUTES.contains(name) || value.startsWith("%")) {
                    continue;
                }
                if ("accessibleText".equals(name) && "M3Icon".equals(type)) {
                    continue;
                }
                if (PLACEHOLDER.matcher(value).matches()) {
                    continue;
                }
                problems.add("<" + el.tag + " " + name + "=\"" + value + "\">");
            }
            String text = el.text.trim();
            if (!text.isEmpty() && !text.startsWith("%") && !PLACEHOLDER.matcher(text).matches()) {
                problems.add("<" + el.tag + "> " + text);
            }
        }
        assertEquals(List.of(), problems,
                key + ".fxml carries literal text; user-visible text comes from a bundle key so the"
                        + " language switch reaches every screen");
    }


    @ParameterizedTest
    @MethodSource("fxmlFiles")
    void avoidsConstructsSceneBuilderCannotRoundTrip(String key) throws Exception {
        String xml = Doc.read(key).xml;
        assertFalse(xml.contains("toggleGroup=\"$"),
                key + ".fxml must use the nested <toggleGroup> form; Scene Builder does not"
                        + " refresh the $name form on save");
        assertFalse(xml.contains("<fx:define"),
                key + ".fxml must not use <fx:define>; Scene Builder preserves it but cannot edit"
                        + " it, and the $references it serves do not survive a save");
    }


    @ParameterizedTest
    @MethodSource("fxmlFiles")
    void controllerLoadsItsViewAndBuildsNoStructure(String key) throws Exception {
        assumeTrue(!SHOWCASE.equals(key), "main.fxml is the controller-free showcase");
        Class<?> controller = controllerFor(key);
        Path source = Path.of("src/main/java/" + controller.getName().replace('.', '/') + ".java");
        assumeTrue(Files.isRegularFile(source),
                "controller source tree is not next to the test run; run from the project root");

        String code = Files.readString(source, StandardCharsets.UTF_8);
        assertTrue(code.contains("FxmlSupport.load(this, \"" + key + "\")"),
                controller.getSimpleName() + " must load /fxml/" + key + ".fxml through"
                        + " FxmlSupport.load(this, \"" + key + "\")");

        List<String> built = new ArrayList<>();
        String name = controller.getSimpleName();
        for (String body : List.of(constructorBody(code, name), wireBody(code))) {
            for (String line : body.split("\n")) {
                if (DECLARATION.matcher(line).find()) {
                    continue;
                }
                Matcher structure = STRUCTURE.matcher(line);
                while (structure.find()) {
                    built.add(structure.group(1));
                }
            }
        }
        assertEquals(List.of(), built,
                controller.getSimpleName() + " builds screen structure in Java (" + built
                        + "); the skeleton belongs in " + key + ".fxml, so the file is complete"
                        + " when it is opened in Scene Builder");
    }


    private static String creationProblem(Class<?> type) {
        return CREATABLE.computeIfAbsent(type.getName(), fqn -> {
            try {
                type.getConstructor();
                return "";
            } catch (NoSuchMethodException noNoArg) {
            }
            try {
                Class<?> builder = Class.forName(type.getName() + "Builder", false,
                        SceneBuilderContractTest.class.getClassLoader());
                builder.getConstructor();
                return "";
            } catch (Throwable noBuilder) {
            }
            try {
                String doc = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                        + "<?import " + type.getName() + "?>\n"
                        + "<" + type.getSimpleName()
                        + " xmlns=\"http://javafx.com/javafx/21\""
                        + " xmlns:fx=\"http://javafx.com/fxml/1\"/>\n";
                Path probe = Files.createTempFile("fxcontract-", ".fxml");
                try {
                    Files.writeString(probe, doc, StandardCharsets.UTF_8);
                    onFx(() -> new FXMLLoader(probe.toUri().toURL()).load());
                } finally {
                    Files.deleteIfExists(probe);
                }
                return "";
            } catch (Throwable notCreatable) {
                return "no public no-arg constructor, no builder, and the loader rejects it: "
                        + notCreatable.getMessage();
            }
        }).isEmpty() ? null : CREATABLE.get(type.getName());
    }

    private static boolean writable(Class<?> owner, String name, Doc doc) {
        if (name.contains(".")) {
            String[] path = name.split("\\.", 2);
            Class<?> holder = doc.resolve(path[0]);
            String setter = "set" + capitalize(path[1]);
            for (Method method : holder.getMethods()) {
                if (method.getName().equals(setter) && Modifier.isStatic(method.getModifiers())
                        && method.getParameterCount() == 2) {
                    return true;
                }
            }
            return false;
        }
        String capitalized = capitalize(name);
        for (Method method : owner.getMethods()) {
            if (method.getName().equals("set" + capitalized) && method.getParameterCount() == 1
                    && !Modifier.isStatic(method.getModifiers())) {
                return true;
            }
        }
        for (Method method : owner.getMethods()) {
            if (method.getParameterCount() != 0 || Modifier.isStatic(method.getModifiers())) {
                continue;
            }
            if (method.getName().equals(name + "Property")
                    && WritableValue.class.isAssignableFrom(method.getReturnType())) {
                return true;
            }
            if (method.getName().equals("get" + capitalized)) {
                Class<?> returned = method.getReturnType();
                if (ObservableList.class.isAssignableFrom(returned)
                        || ObservableMap.class.isAssignableFrom(returned)
                        || WritableValue.class.isAssignableFrom(returned)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean callable(Class<?> controller, String handler) {
        for (Method method : controller.getMethods()) {
            if (!method.getName().equals(handler)) {
                continue;
            }
            if (Modifier.isPublic(method.getModifiers()) && method.getParameterCount() <= 1) {
                return true;
            }
        }
        return false;
    }

    private static Set<String> injectedFields(Class<?> controller) {
        Set<String> names = new LinkedHashSet<>();
        for (Class<?> type = controller; type != null; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (field.isAnnotationPresent(FXML.class)) {
                    names.add(field.getName());
                }
            }
        }
        return names;
    }

    private static String capitalize(String value) {
        return value.isEmpty() ? value
                : Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }

    private static <T> T onFx(FxCall<T> call) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(call.get());
            } catch (Throwable problem) {
                result.completeExceptionally(problem);
            }
        });
        return result.get(120, TimeUnit.SECONDS);
    }

    @FunctionalInterface
    private interface FxCall<T> {
        T get() throws Exception;
    }

    private static URL resource(String key) {
        URL url = SceneBuilderContractTest.class.getResource("/fxml/" + key + ".fxml");
        assertNotNull(url, "missing /fxml/" + key + ".fxml");
        return url;
    }

    private static String controllerName(String key) throws Exception {
        return Doc.read(key).controllerName();
    }

    private static Class<?> controllerFor(String key) throws Exception {
        Doc doc = Doc.read(key);
        Class<?> controller = doc.controllerClass();
        assertNotNull(controller, "no controller for " + key);
        return controller;
    }

    private static String constructorBody(String code, String className) {
        Matcher start = Pattern.compile("public\\s+" + className + "\\s*\\(\\s*\\)\\s*\\{")
                .matcher(code);
        return start.find() ? block(code, start.end() - 1) : "";
    }

    private static String wireBody(String code) {
        StringBuilder bodies = new StringBuilder();
        Matcher start = Pattern.compile(
                "(?:private|public|protected)\\s+void\\s+(?:wire|install)\\w*\\s*\\(\\s*\\)\\s*\\{")
                .matcher(code);
        while (start.find()) {
            bodies.append(block(code, start.end() - 1)).append('\n');
        }
        return bodies.toString();
    }

    private static String block(String code, int open) {
        int depth = 0;
        for (int i = open; i < code.length(); i++) {
            char c = code.charAt(i);
            if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0) {
                    return code.substring(open + 1, i);
                }
            }
        }
        return code.substring(open + 1);
    }

    private static final class Doc {

        private final String key;
        private final String xml;
        private final Map<String, String> imports = new LinkedHashMap<>();
        private final List<El> elements = new ArrayList<>();

        private Doc(String key, String xml) {
            this.key = key;
            this.xml = xml;
        }

        static Doc read(String key) throws Exception {
            String xml;
            try (InputStream stream = resource(key).openStream()) {
                xml = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            }
            Doc doc = new Doc(key, xml);
            Matcher importLine = Pattern.compile("<\\?import\\s+([\\w.$]+)\\s*\\?>").matcher(xml);
            while (importLine.find()) {
                String fqn = importLine.group(1);
                doc.imports.put(fqn.substring(fqn.lastIndexOf('.') + 1), fqn);
            }
            Document dom = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                    .parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
            doc.walk(dom.getDocumentElement(), null);
            return doc;
        }

        private void walk(Element element, String parentType) {
            String tag = element.getTagName();
            if (tag.startsWith("fx:")) {
                return;
            }
            Map<String, String> attributes = new LinkedHashMap<>();
            String id = null;
            NamedNodeMap raw = element.getAttributes();
            for (int i = 0; i < raw.getLength(); i++) {
                String name = raw.item(i).getNodeName();
                if ("fx:id".equals(name)) {
                    id = raw.item(i).getNodeValue();
                    continue;
                }
                if (name.equals("xmlns") || name.startsWith("xmlns:") || name.startsWith("fx:")) {
                    continue;
                }
                attributes.put(name, raw.item(i).getNodeValue());
            }
            StringBuilder text = new StringBuilder();
            NodeList children = element.getChildNodes();
            for (int i = 0; i < children.getLength(); i++) {
                if (children.item(i).getNodeType() == org.w3c.dom.Node.TEXT_NODE) {
                    text.append(children.item(i).getNodeValue());
                }
            }
            elements.add(new El(tag, parentType, id, attributes, text.toString().trim()));
            String type = isType(tag) ? tag : null;
            for (int i = 0; i < children.getLength(); i++) {
                if (children.item(i) instanceof Element child) {
                    walk(child, type != null ? type : parentType);
                }
            }
        }

        String controllerName() {
            Matcher declared = Pattern.compile("fx:controller=\"([^\"]+)\"").matcher(xml);
            return declared.find() ? declared.group(1) : null;
        }

        Class<?> controllerClass() {
            String name = controllerName();
            if (name == null) {
                return null;
            }
            try {
                return Class.forName(name, false, getClass().getClassLoader());
            } catch (ClassNotFoundException missing) {
                return null;
            }
        }

        Class<?> resolve(String simpleName) {
            String fqn = imports.get(simpleName);
            if (fqn == null) {
                return null;
            }
            try {
                return Class.forName(fqn, false, getClass().getClassLoader());
            } catch (Throwable missing) {
                return null;
            }
        }

        Set<String> elementTypes() {
            Set<String> types = new TreeSet<>();
            for (El el : elements) {
                if (isType(el.tag)) {
                    types.add(el.tag);
                }
            }
            return types;
        }

        Set<String> ids() {
            Set<String> ids = new LinkedHashSet<>();
            for (El el : elements) {
                if (el.id != null) {
                    ids.add(el.id);
                }
            }
            return ids;
        }

        Set<String> referencedIds() {
            Set<String> referenced = new LinkedHashSet<>();
            Matcher reference = Pattern.compile("source=\"([^\"]+)\"").matcher(xml);
            while (reference.find()) {
                referenced.add(reference.group(1));
            }
            return referenced;
        }

        boolean isSharedDefinition(String id) {
            if (!referencedIds().contains(id)) {
                return false;
            }
            for (El el : elements) {
                if (id.equals(el.id)) {
                    return "ToggleGroup".equals(el.tag);
                }
            }
            return false;
        }

        Map<String, String> handlers() {
            Map<String, String> handlers = new LinkedHashMap<>();
            for (El el : elements) {
                for (Map.Entry<String, String> attribute : el.attributes.entrySet()) {
                    if (attribute.getKey().startsWith("on") && attribute.getValue().startsWith("#")) {
                        handlers.put(attribute.getKey(), attribute.getValue());
                    }
                }
            }
            return handlers;
        }

        Set<String> keys() {
            Set<String> keys = new LinkedHashSet<>();
            for (El el : elements) {
                for (String value : el.attributes.values()) {
                    if (value.startsWith("%")) {
                        keys.add(value.split("\\s")[0]);
                    }
                }
                if (el.text.startsWith("%")) {
                    keys.add(el.text.split("\\s")[0]);
                }
            }
            return keys;
        }

        private static boolean isType(String tag) {
            return !tag.isEmpty() && Character.isUpperCase(tag.charAt(0)) && !tag.contains(".");
        }

        private record El(String tag, String parentType, String id, Map<String, String> attributes,
                String text) {
            String type(Doc doc) {
                return isType(tag) ? tag : null;
            }
        }
    }
}
