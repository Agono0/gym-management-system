package io.m3fx.controls.fab;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import io.m3fx.controls.icon.M3Icon;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** An icon-only FAB must announce its icon; the caller's accessible text always wins. */
class M3FabA11yTest {

    @BeforeAll
    static void fx() {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException ignored) {
            // toolkit already running
        }
    }

    private static <T> T onFx(java.util.concurrent.Callable<T> c) throws Exception {
        java.util.concurrent.CompletableFuture<T> f = new java.util.concurrent.CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                f.complete(c.call());
            } catch (Throwable t) {
                f.completeExceptionally(t);
            }
        });
        return f.get(10, java.util.concurrent.TimeUnit.SECONDS);
    }

    @Test
    void iconOnlyFabAnnouncesIcon() throws Exception {
        String text = onFx(() -> {
            M3Fab fab = new M3Fab(M3Icon.symbol("add"), FabSize.MEDIUM);
            new Scene(new StackPane(fab));
            return fab.getAccessibleText();
        });
        assertEquals("Add", text);
    }

    @Test
    void callerAccessibleTextWins() throws Exception {
        String text = onFx(() -> {
            M3Fab fab = new M3Fab(M3Icon.symbol("add"), FabSize.MEDIUM);
            fab.setAccessibleText("New workout");
            fab.setGraphic(M3Icon.symbol("delete"));
            return fab.getAccessibleText();
        });
        assertEquals("New workout", text);
    }

    @Test
    void extendedFabKeepsItsVisibleLabel() throws Exception {
        String text = onFx(() -> M3Fab.extended("New workout", M3Icon.symbol("add")).getAccessibleText());
        assertNull(text);
    }
}
