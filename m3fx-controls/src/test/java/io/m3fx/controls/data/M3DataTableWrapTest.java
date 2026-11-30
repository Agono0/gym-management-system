package io.m3fx.controls.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.m3fx.controls.M3Stylesheets;
import io.m3fx.core.theme.M3Theme;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Labeled;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Long headers and cell text wrap instead of ending in an ellipsis. */
class M3DataTableWrapTest {

    @BeforeAll
    static void initFx() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException e) {
            latch.countDown();
        }
        assertTrue(latch.await(5, TimeUnit.SECONDS));
    }

    @Test
    void headersAndCellsAreNotEllipsized() throws Throwable {
        CountDownLatch l = new CountDownLatch(1);
        Throwable[] err = new Throwable[1];
        Platform.runLater(() -> {
            try {
                for (double w : new double[] {1024, 600}) {
                    M3DataTable<String[]> t = new M3DataTable<>();
                    t.getColumns().add(new M3DataTable.Column<>("Membership expiry date", r -> r[0], 160));
                    t.getColumns().add(new M3DataTable.Column<>("Customer full name", r -> r[1], 160));
                    t.getItems().add(new String[] {"2026-12-31 (auto renew)", "Abdelrahman Mohamed Ibrahim"});
                    VBox b = new VBox(t);
                    b.setPrefWidth(w);
                    Scene s = new Scene(b, w, 400);
                    M3Stylesheets.applyTo(s, M3Theme.baseline(false));
                    for (int k = 0; k < 2; k++) {
                        b.applyCss();
                        b.layout();
                    }
                    int checked = 0;
                    java.util.List<Node> labels = new java.util.ArrayList<>(t.lookupAll(".m3-data-table-header-label"));
                    labels.addAll(t.lookupAll(".m3-data-table-cell"));
                    for (Node n : labels) {
                        Labeled lab = (Labeled) n;
                        for (Node c : lab.lookupAll(".text")) {
                            if (c instanceof Text tx && c.getParent() == lab) {
                                assertEquals(lab.getText(), tx.getText(), "ellipsized at " + w);
                                checked++;
                            }
                        }
                    }
                    assertEquals(4, checked, "labels inspected at " + w);
                }
            } catch (Throwable x) {
                err[0] = x;
            } finally {
                l.countDown();
            }
        });
        assertTrue(l.await(20, TimeUnit.SECONDS));
        if (err[0] != null) {
            throw err[0];
        }
    }
}
