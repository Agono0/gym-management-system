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
            return loader.load();
        } catch (IOException e) {
            throw new UncheckedIOException("cannot load " + url + ": " + e.getMessage(), e);
        }
    }
}
