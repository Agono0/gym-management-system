package io.m3fx.controls.fxcontract;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import io.m3fx.controls.data.M3SpeedDial;
import io.m3fx.controls.fab.M3Fab;
import io.m3fx.controls.fab.M3FabMenu;
import java.util.concurrent.CompletableFuture;
import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class OffThreadConstructionTest {

    @BeforeAll
    static void fx() {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException ignored) {
        }
    }

    private static Object offFx(java.util.function.Supplier<Object> s) throws Exception {
        CompletableFuture<Object> f = new CompletableFuture<>();
        Thread t = new Thread(() -> {
            try {
                f.complete(s.get());
            } catch (Throwable e) {
                f.completeExceptionally(e);
            }
        }, "explorer");
        t.start();
        return f.get(10, java.util.concurrent.TimeUnit.SECONDS);
    }

    @Test
    void fabConstructsOffFxThread() {
        assertDoesNotThrow(() -> assertNotNull(offFx(M3Fab::new)));
    }

    @Test
    void fabMenuConstructsOffFxThread() {
        assertDoesNotThrow(() -> assertNotNull(offFx(M3FabMenu::new)));
    }

    @Test
    void speedDialConstructsOffFxThread() {
        assertDoesNotThrow(() -> assertNotNull(offFx(M3SpeedDial::new)));
    }
}
