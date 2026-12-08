package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.fail;

import com.gym.dao.EquipmentDao;
import com.gym.model.Equipment;
import com.gym.model.EquipmentCondition;
import com.gym.ui.Data;
import com.gym.util.DatabaseConnection;
import io.m3fx.controls.data.M3DataTable;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.Pane;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * A refused inspector write does not stay on screen as if it had been saved.
 *
 * The inspector mutated the selected row first and only then asked the DAO to write it. When the
 * write was refused the error branch re-selected that same row, so the ledger table, the
 * condition chips and the 3D twin all showed a change the database never accepted. The row now
 * goes back to the value the database still holds.
 */
class EquipmentInspectorRevertTest {

    private static Path tempDir;
    private static Stage stage;
    private static EquipmentController controller;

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
        tempDir = Files.createTempDirectory("gym-equipment-revert-test");
        DatabaseConnection.setDbUrl("jdbc:sqlite:"
                + tempDir.resolve("gym.db").toAbsolutePath().toString().replace('\\', '/'));
        Data.ensureReady();
        fx(() -> {
            controller = new EquipmentController();
            Pane host = new Pane();
            host.getChildren().add(controller.getRoot());
            stage = new Stage();
            stage.setScene(new Scene(host, 1400, 900));
            stage.show();
            return null;
        });
        await(() -> firstRow() != null, "the ledger loads its rows");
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
    void aRefusedConditionChangeIsRolledBackInTheLedger() throws Exception {
        Equipment row = fx(EquipmentInspectorRevertTest::firstRow);
        assertNotNull(row, "the seeded ledger carries equipment");
        EquipmentCondition stored = row.getCondition();
        EquipmentCondition attempted = stored == EquipmentCondition.POOR
                ? EquipmentCondition.GOOD : EquipmentCondition.POOR;

        fx(() -> {
            controller.selectEquipmentById(row.getId());
            return null;
        });
        // The row is removed behind the controller's back, so the inspector's write is refused.
        new EquipmentDao().delete(row.getId());

        fx(() -> {
            controller.applyCondition(attempted);
            return null;
        });

        await(() -> row.getCondition() == stored,
                "the ledger row keeps the condition the database still holds");
        assertEquals(stored, fx(row::getCondition));
    }

    /** The first row the ledger table currently shows, or null while it is still loading. */
    @SuppressWarnings("unchecked")
    private static Equipment firstRow() {
        Node table = controller.getRoot().lookup("#equipmentTableView");
        if (!(table instanceof M3DataTable<?>)) {
            return null;
        }
        var items = ((M3DataTable<Equipment>) table).getItems();
        return items.isEmpty() ? null : items.get(0);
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
