package io.m3fx.controls.textfield;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Label;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Supporting text wraps in a narrow field instead of ellipsizing the hint. */
class M3TextFieldSupportWrapTest {

    @BeforeAll
    static void fx() {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException ignored) {
            // toolkit already running
        }
    }

    @Test
    void supportingTextWraps() throws Exception {
        java.util.concurrent.CompletableFuture<Boolean> f = new java.util.concurrent.CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                M3TextField field = new M3TextField();
                field.setSupportingText("Filters the roster below");
                Node n = field.lookup(".m3-text-field-support");
                assertNotNull(n);
                f.complete(((Label) n).isWrapText());
            } catch (Throwable t) {
                f.completeExceptionally(t);
            }
        });
        assertTrue(f.get(10, java.util.concurrent.TimeUnit.SECONDS));
    }
}
