package io.m3fx.controls;

import io.m3fx.core.theme.M3Theme;
import io.m3fx.controls.internal.M3Fonts;
import java.io.IOException;
import java.lang.ref.Reference;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import javafx.scene.Scene;

public final class M3Stylesheets {

    public static final String M3FX_CSS = "/io/m3fx/css/m3fx.css";

    public static final String GLASS_CSS = "/io/m3fx/css/glass.css";

    private static volatile M3Theme latestTheme = M3Theme.baseline(true);

    private static final Map<Scene, List<String>> APPLIED_URLS =
            Collections.synchronizedMap(new WeakHashMap<>());

    private static final Object THEME_FILE_LOCK = new Object();

    private static final Map<Path, Integer> THEME_FILE_REFS = new HashMap<>();

    private static final List<SceneThemeRef> SCENE_THEME_REFS = new ArrayList<>();

    private static final ReferenceQueue<Scene> RELEASED_SCENES = new ReferenceQueue<>();

    static {
        Runtime.getRuntime().addShutdownHook(
                new Thread(M3Stylesheets::deleteStragglerThemeFiles, "m3fx-theme-css-sweep"));
    }

    private static final class SceneThemeRef extends WeakReference<Scene> {

        private Path themeFile;

        SceneThemeRef(Scene scene, Path themeFile) {
            super(scene, RELEASED_SCENES);
            this.themeFile = themeFile;
        }
    }

    private M3Stylesheets() {}

    public static void setLatestTheme(M3Theme theme) {
        if (theme != null) {
            latestTheme = theme;
        }
    }

    public static void applyTo(Scene scene, M3Theme theme) {
        M3Fonts.load();
        latestTheme = theme;
        if (scene != null) {
            scene.getProperties().put("m3fx.theme", theme);
            scene.setFill(theme.get(io.m3fx.core.theme.ColorRole.SURFACE));
            removeAppliedUrls(scene);
            try {
                Path themeFile = themeStylesheetFile(theme);
                trackSceneThemeFile(scene, themeFile);
                addTracked(scene, themeFile.toUri().toString());
            } catch (IOException e) {
                throw new IllegalStateException("Could not write M3 theme stylesheet", e);
            }
            var css = M3Stylesheets.class.getResource(M3FX_CSS);
            if (css != null) {
                addTracked(scene, css.toExternalForm());
            }
            var glassCss = M3Stylesheets.class.getResource(GLASS_CSS);
            if (glassCss != null) {
                addTracked(scene, glassCss.toExternalForm());
            }
        }
    }

    public static M3Theme getTheme(Scene scene) {
        if (scene != null && scene.getProperties().get("m3fx.theme") instanceof M3Theme t) {
            return t;
        }
        return null;
    }

    public static M3Theme getLatestTheme() {
        return latestTheme;
    }

    public static void applyComponentsOnly(Scene scene) {
        var css = M3Stylesheets.class.getResource(M3FX_CSS);
        if (css != null) {
            addTrackedIfAbsent(scene, css.toExternalForm());
        }
        var glassCss = M3Stylesheets.class.getResource(GLASS_CSS);
        if (glassCss != null) {
            addTrackedIfAbsent(scene, glassCss.toExternalForm());
        }
    }

    private static void removeAppliedUrls(Scene scene) {
        List<String> applied = APPLIED_URLS.remove(scene);
        if (applied != null) {
            scene.getStylesheets().removeAll(applied);
        }
    }

    private static void addTracked(Scene scene, String url) {
        scene.getStylesheets().remove(url);
        scene.getStylesheets().add(url);
        APPLIED_URLS.computeIfAbsent(scene, s -> Collections.synchronizedList(new ArrayList<>()))
                .add(url);
    }

    private static void addTrackedIfAbsent(Scene scene, String url) {
        List<String> applied =
                APPLIED_URLS.computeIfAbsent(
                        scene, s -> Collections.synchronizedList(new ArrayList<>()));
        if (!applied.contains(url) && !scene.getStylesheets().contains(url)) {
            scene.getStylesheets().add(url);
        }
        if (!applied.contains(url)) {
            applied.add(url);
        }
    }

    private static Path themeStylesheetFile(M3Theme theme) throws IOException {
        String css = theme.toCss();
        Path file = Path.of(
                System.getProperty("java.io.tmpdir"),
                "m3fx-theme-" + contentHash(css) + ".css");
        if (Files.notExists(file)) {
            synchronized (THEME_FILE_LOCK) {
                if (Files.notExists(file)) {
                    Files.writeString(file, css, StandardCharsets.UTF_8);
                }
            }
        }
        return file;
    }

    private static String contentHash(String content) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(content.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes, 0, 8);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }

    private static void trackSceneThemeFile(Scene scene, Path themeFile) {
        synchronized (THEME_FILE_LOCK) {
            sweepReleasedScenes();
            SceneThemeRef existing = findSceneRef(scene);
            if (existing == null) {
                SCENE_THEME_REFS.add(new SceneThemeRef(scene, themeFile));
                acquireThemeFile(themeFile);
            } else if (!existing.themeFile.equals(themeFile)) {
                releaseThemeFile(existing.themeFile);
                acquireThemeFile(themeFile);
                existing.themeFile = themeFile;
            }
        }
    }

    private static SceneThemeRef findSceneRef(Scene scene) {
        for (SceneThemeRef ref : SCENE_THEME_REFS) {
            if (ref.get() == scene) {
                return ref;
            }
        }
        return null;
    }

    static void releaseScene(Scene scene) {
        synchronized (THEME_FILE_LOCK) {
            sweepReleasedScenes();
            SceneThemeRef existing = findSceneRef(scene);
            if (existing != null) {
                SCENE_THEME_REFS.remove(existing);
                releaseThemeFile(existing.themeFile);
            }
        }
    }

    private static void sweepReleasedScenes() {
        Reference<? extends Scene> released;
        while ((released = RELEASED_SCENES.poll()) != null) {
            SceneThemeRef ref = (SceneThemeRef) released;
            SCENE_THEME_REFS.remove(ref);
            releaseThemeFile(ref.themeFile);
        }
    }

    private static void acquireThemeFile(Path themeFile) {
        THEME_FILE_REFS.merge(themeFile, 1, Integer::sum);
    }

    private static void releaseThemeFile(Path themeFile) {
        Integer count = THEME_FILE_REFS.get(themeFile);
        if (count == null || count <= 1) {
            THEME_FILE_REFS.remove(themeFile);
            deleteQuietly(themeFile);
        } else {
            THEME_FILE_REFS.put(themeFile, count - 1);
        }
    }

    static void deleteStragglerThemeFiles() {
        synchronized (THEME_FILE_LOCK) {
            for (Path file : List.copyOf(THEME_FILE_REFS.keySet())) {
                deleteQuietly(file);
            }
            THEME_FILE_REFS.clear();
            SCENE_THEME_REFS.clear();
        }
    }

    private static void deleteQuietly(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
        }
    }
}
