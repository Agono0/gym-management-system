package com.gym.controller;

import com.gym.ui.I18n;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URL;
import java.util.Collections;
import java.util.Enumeration;
import java.util.ResourceBundle;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;

/**
 * Loads a screen's FXML into an already-constructed controller. The FXML names its controller
 * with {@code fx:controller} so Scene Builder shows the {@code @FXML} fields; at runtime the
 * loader is told to use the instance that is loading itself, so the screen's constructor stays
 * the single entry point ({@link Screen} keeps creating controllers with {@code Controller::new}).
 * {@code %key} texts resolve through {@link I18n}, so the active language applies at load time.
 * The loaded root also carries {@code /theme/app.css}, the app's own style rules, so a screen
 * gets them by naming a class rather than by declaring a stylesheet or an inline style.
 */
public final class FxmlSupport {

    /** Resolves {@code %key} through the live app language (falls back to the key). */
    private static final ResourceBundle I18N_BUNDLE = new ResourceBundle() {
        @Override
        protected Object handleGetObject(String key) {
            return I18n.tr(key);
        }

        @Override
        public Enumeration<String> getKeys() {
            return Collections.emptyEnumeration();
        }

        @Override
        public boolean containsKey(String key) {
            return true;
        }
    };

    private FxmlSupport() {
    }

    /**
     * Loads {@code /fxml/<name>.fxml}, injecting its {@code fx:id}s into the controller's
     * {@code @FXML} fields.
     *
     * @return the FXML root
     * @throws UncheckedIOException when the file is missing or malformed
     */
    public static <T extends Parent> T load(Object controller, String name) {
        URL url = FxmlSupport.class.getResource("/fxml/" + name + ".fxml");
        if (url == null) {
            throw new UncheckedIOException(new IOException("missing FXML resource /fxml/" + name + ".fxml"));
        }
        FXMLLoader loader = new FXMLLoader(url, I18N_BUNDLE);
        loader.setControllerFactory(type -> controller);
        try {
            T root = loader.load();
            attachAppStyles(root);
            return root;
        } catch (IOException e) {
            throw new UncheckedIOException("cannot load " + url + ": " + e.getMessage(), e);
        }
    }

    /**
     * Puts the app's own style rules on a screen root. A stylesheet on a {@link Parent} applies to
     * everything below it, so one call here covers a whole screen without every screen declaring
     * the file or every scene adding it. The colours in that file are theme lookups, and they
     * resolve because the scene carries the generated theme (see {@code theme/README.md}).
     */
    private static void attachAppStyles(Parent root) {
        URL appStyles = FxmlSupport.class.getResource("/theme/app.css");
        if (appStyles != null && !root.getStylesheets().contains(appStyles.toExternalForm())) {
            root.getStylesheets().add(appStyles.toExternalForm());
        }
    }
}
