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

public final class FxmlSupport {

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

    private static void attachAppStyles(Parent root) {
        URL appStyles = FxmlSupport.class.getResource("/theme/app.css");
        if (appStyles != null && !root.getStylesheets().contains(appStyles.toExternalForm())) {
            root.getStylesheets().add(appStyles.toExternalForm());
        }
    }
}
