package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Pins the contract that makes a screen editable in Scene Builder, checked against the same
 * rules Scene Builder itself applies when it opens a file.
 *
 * <p>Why this is separate from {@link FxmlScreensTest}: that test loads each screen the way the
 * app loads it — through {@link FxmlSupport}, which hands the loader a controller that already
 * exists. A tool that opens an FXML file on its own does not have that controller: it reads
 * {@code fx:controller}, builds the class itself and injects into it. Those are different code
 * paths, so a file can pass the app's test and still fail the moment somebody opens it in Scene
 * Builder. This test walks the second path.
 *
 * <p>Each check answers one way a file breaks in the editor:
 * <ul>
 *   <li>loading with no pre-made controller — the editor's own load;</li>
 *   <li>every {@code <?import?>} resolves — an unresolved import is the "class not found"
 *       error the editor shows over an obviously present class;</li>
 *   <li>the named controller has a public no-arg constructor — the editor instantiates it;</li>
 *   <li>every {@code %key} exists in the message bundle — a missing key renders as the key
 *       itself, in the editor and in the app;</li>
 *   <li>no construct the editor cannot round-trip: the {@code toggleGroup="$name"} form (it
 *       does not refresh the shared group on save) and {@code <fx:define>}.</li>
 * </ul>
 *
 * <p>Inline {@code style=} attributes are ratcheted rather than banned: the app has no
 * app-level stylesheet yet, so the few that remain are the ones with nothing behind them. The
 * expected counts below are the current state; a new inline style fails this test, and the
 * counts drop to zero once the stylesheet lane moves them into CSS.
 */
class SceneBuilderContractTest {

    /** The bundle the app resolves {@code %keys} from; Scene Builder's Preview > Set Resource. */
    private static final String BUNDLE = "com.gym.i18n.messages";

    /** Every shipped file: the 19 registered screens plus the controller-free showcase. */
    private static Stream<String> fxmlFiles() {
        return Stream.concat(Stream.of("main"), Stream.of(Screen.values()).map(Screen::key));
    }

    /**
     * Inline style attributes per file, as they stand today. This is a ratchet, not a target:
     * it fails on any addition, and it is meant to shrink to an empty map.
     */
    private static final Map<String, Integer> INLINE_STYLES = Map.of(
            "app-shell", 1,
            "live-workout-hud", 1,
            "payment", 1,
            "trainer-profile", 2);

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
    void loadsWithoutAPrebuiltController(String key) throws Exception {
        URL url = resource(key);
        ResourceBundle bundle = ResourceBundle.getBundle(BUNDLE);
        CompletableFuture<Parent> loaded = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                loaded.complete(new FXMLLoader(url, bundle).load());
            } catch (Throwable problem) {
                loaded.completeExceptionally(problem);
            }
        });
        Parent root = loaded.get(120, TimeUnit.SECONDS);
        assertNotNull(root, key + ".fxml produced no root node");
    }

    @ParameterizedTest
    @MethodSource("fxmlFiles")
    void namesTheRegisteredController(String key) throws Exception {
        String xml = read(key);
        if (!declaresController(xml)) {
            // main.fxml is the controller-free showcase: no controller, and it must not grow one.
            assertEquals("main", key, key + ".fxml names no fx:controller but is a registered screen");
            return;
        }
        String declared = attribute(xml, "fx:controller=\"([^\"]+)\"");
        String expected = registeredController(key).getName();
        assertEquals(expected, declared, key + ".fxml must name " + expected + " as fx:controller");
    }

    @ParameterizedTest
    @MethodSource("fxmlFiles")
    void everyImportResolves(String key) throws Exception {
        String xml = read(key);
        List<String> unresolved = new ArrayList<>();
        Matcher imports = Pattern.compile("<\\?import\\s+([\\w.$]+)\\s*\\?>").matcher(xml);
        while (imports.find()) {
            String name = imports.group(1);
            try {
                Class.forName(name, false, getClass().getClassLoader());
            } catch (ClassNotFoundException | LinkageError missing) {
                unresolved.add(name);
            }
        }
        assertEquals(List.of(), unresolved, key + ".fxml imports classes Scene Builder cannot load");
    }

    @ParameterizedTest
    @MethodSource("fxmlFiles")
    void everyControllerIsInstantiableByTheEditor(String key) throws Exception {
        String xml = read(key);
        if (!declaresController(xml)) {
            return;
        }
        String declared = attribute(xml, "fx:controller=\"([^\"]+)\"");
        Class<?> controller = Class.forName(declared);
        // Scene Builder builds the controller from the file; it needs a public no-arg constructor.
        assertNotNull(controller.getConstructor(), declared + " has no public no-arg constructor");
    }

    @ParameterizedTest
    @MethodSource("fxmlFiles")
    void everyKeyExistsInTheBundle(String key) throws Exception {
        String xml = read(key);
        ResourceBundle bundle = ResourceBundle.getBundle(BUNDLE);
        Set<String> missing = new LinkedHashSet<>();
        Matcher keys = Pattern.compile("\"(%[\\w.\\-]+)\"").matcher(xml);
        while (keys.find()) {
            String bundleKey = keys.group(1).substring(1);
            if (!bundle.containsKey(bundleKey)) {
                missing.add(bundleKey);
            }
        }
        assertEquals(Set.of(), missing, key + ".fxml uses keys the bundle does not define");
    }

    @ParameterizedTest
    @MethodSource("fxmlFiles")
    void avoidsConstructsSceneBuilderCannotRoundTrip(String key) throws Exception {
        String xml = read(key);
        assertFalse(xml.contains("toggleGroup=\"$"),
                key + ".fxml must use the nested <toggleGroup> form; Scene Builder does not"
                        + " refresh the $name form on save");
        assertFalse(xml.contains("<fx:define"),
                key + ".fxml must not use <fx:define>; Scene Builder preserves it but cannot edit"
                        + " it, and the $references it serves do not survive a save");
    }

    @ParameterizedTest
    @MethodSource("fxmlFiles")
    void inlineStyleCountDoesNotGrow(String key) throws Exception {
        String xml = read(key);
        int inlineStyles = xml.split("style=\"", -1).length - 1;
        assertEquals(INLINE_STYLES.getOrDefault(key, 0), inlineStyles,
                key + ".fxml inline style= count changed; styles belong in the stylesheet"
                        + " (see the comment on INLINE_STYLES)");
    }

    /** True when the file really names a controller, not just mentions the word in a comment. */
    private static boolean declaresController(String xml) {
        return Pattern.compile("fx:controller=\"[^\"]+\"").matcher(xml).find();
    }

    /** The controller class the {@link Screen} registry builds for a key, created on the FX thread. */
    private static Class<?> registeredController(String key) throws Exception {
        CompletableFuture<Class<?>> found = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                found.complete(Screen.byKey(key).create().getClass());
            } catch (Throwable problem) {
                found.completeExceptionally(problem);
            }
        });
        return found.get(120, TimeUnit.SECONDS);
    }

    private static URL resource(String key) {
        URL url = SceneBuilderContractTest.class.getResource("/fxml/" + key + ".fxml");
        assertNotNull(url, "missing /fxml/" + key + ".fxml");
        return url;
    }

    private static String read(String key) throws Exception {
        try (InputStream stream = resource(key).openStream()) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String attribute(String xml, String pattern) {
        Matcher matcher = Pattern.compile(pattern).matcher(xml);
        assertTrue(matcher.find(), "expected " + pattern + " in the FXML");
        return matcher.group(1);
    }
}
