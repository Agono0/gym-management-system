package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.gym.dao.ProgressRecordDao;
import com.gym.ui.Data;
import com.gym.util.DatabaseConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.Pane;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The log-entry sheet is one reading, and it refuses a body fat nobody measured.
 *
 * Two faults on the same sheet. The fields kept whatever was typed for the previous member, so
 * the next Save could store that member's weight and tape measurements against the member now on
 * screen. And a blank body-fat field was saved as {@code 0.0}, which then read back as "0% body
 * fat" in the KPI, the composition donut and the confirmation copy; the record's column is a
 * measurement with no default, so a blank field is refused like any other bad value.
 */
class ProgressLogEntryTest {

    private static Path tempDir;
    private static Stage stage;
    private static ProgressController controller;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        CompletableFuture<Void> started = new CompletableFuture<>();
        try {
            Platform.setImplicitExit(false);
            Platform.startup(() -> started.complete(null));
        } catch (IllegalStateException alreadyRunning) {
            started.complete(null);
        }
        started.get(30, TimeUnit.SECONDS);
        tempDir = Files.createTempDirectory("gym-progress-entry-test");
        DatabaseConnection.setDbUrl("jdbc:sqlite:"
                + tempDir.resolve("gym.db").toAbsolutePath().toString().replace('\\', '/'));
        Data.ensureReady();
        fx(() -> {
            controller = new ProgressController();
            Pane host = new Pane();
            host.getChildren().add(controller.getRoot());
            stage = new Stage();
            stage.setScene(new Scene(host, 1280, 900));
            stage.show();
            return null;
        });
        await(controller::hasSelectedCustomer, "the screen selects a member after its load");
    }

    @AfterAll
    static void releaseDatabase() throws Exception {
        if (stage != null) {
            fx(() -> {
                stage.hide();
                return null;
            });
        }
        DatabaseConnection.resetDbUrl();
        try (var files = Files.walk(tempDir)) {
            files.sorted(Comparator.reverseOrder()).forEach(file -> file.toFile().delete());
        }
    }

    @Test
    void openingTheSheetClearsThePreviousReadings() throws Exception {
        fx(() -> {
            controller.getWeightField().setText("81.5");
            controller.getBodyFatField().setText("22.0");
            controller.getMeasurementsField().setText("waist 84");
            return null;
        });

        fx(() -> {
            controller.onOpenLogDialog();
            return null;
        });

        assertEquals("", fx(() -> controller.getWeightField().getText()),
                "the previous member's weight must not still be in the sheet");
        assertEquals("", fx(() -> controller.getBodyFatField().getText()),
                "the previous member's body fat must not still be in the sheet");
        assertEquals("", fx(() -> controller.getMeasurementsField().getText()),
                "the previous member's measurements must not still be in the sheet");
        fx(() -> {
            controller.onCloseLogSheet();
            return null;
        });
    }

    @Test
    void aBlankBodyFatIsRefusedInsteadOfBeingSavedAsZero() throws Exception {
        int before = new ProgressRecordDao().findAll().size();

        fx(() -> {
            controller.onOpenLogDialog();
            controller.getWeightField().setText("81.5");
            controller.getBodyFatField().setText("");
            controller.getMeasurementsField().setText("waist 84");
            controller.onSaveRecord();
            return null;
        });

        assertTrue(fx(() -> controller.getBodyFatField().isError()),
                "a blank body fat marks the field instead of saving 0.0");
        Thread.sleep(500); // a save runs through Data.submit; give it room to land if it were sent
        assertEquals(before, new ProgressRecordDao().findAll().size(),
                "a blank body fat must not store a reading");
        fx(() -> {
            controller.onCloseLogSheet();
            return null;
        });
    }

    private static <T> T fx(Supplier<T> action) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(action.get());
            } catch (Throwable failure) {
                result.completeExceptionally(failure);
            }
        });
        return result.get(30, TimeUnit.SECONDS);
    }

    private static void await(Supplier<Boolean> condition, String message) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (System.nanoTime() < deadline) {
            if (fx(condition)) {
                return;
            }
            Thread.sleep(100);
        }
        if (!fx(condition)) {
            fail(message);
        }
    }
}
