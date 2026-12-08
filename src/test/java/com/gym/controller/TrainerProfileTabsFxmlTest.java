package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The three trainer-profile tabs are declared in trainer-profile.fxml, not built in code. */
class TrainerProfileTabsFxmlTest {

    @BeforeAll
    static void startToolkit() throws Exception {
        CompletableFuture<Void> started = new CompletableFuture<>();
        try {
            Platform.setImplicitExit(false);
            Platform.startup(() -> started.complete(null));
        } catch (IllegalStateException alreadyRunning) {
            started.complete(null);
        }
        started.get(30, TimeUnit.SECONDS);
    }

    @Test
    void tabsAndTheirContentComeFromMarkup() throws Exception {
        String src = new String(TrainerProfileController.class
                .getResourceAsStream("/fxml/trainer-profile.fxml").readAllBytes(),
                java.nio.charset.StandardCharsets.UTF_8);
        for (String id : new String[] {"tabOverview", "tabAthletes", "tabCertifications", "cardRadar",
                "chartCompetency", "cardScheduleDensity", "heatmapWeeklySchedule",
                "tableAssignedAthletes", "cohortHeaderLabel", "cardTimeline", "timelineCertifications"}) {
            assertTrue(src.contains("fx:id=\"" + id + "\""), "fxml declares " + id);
        }
        CompletableFuture<ScreenController> ctl = new CompletableFuture<>();
        CompletableFuture<Parent> root = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                ScreenController c = Screen.byKey("trainer-profile").create();
                ctl.complete(c);
                root.complete(c.getRoot());
            } catch (Throwable t) {
                root.completeExceptionally(t);
            }
        });
        Parent r = root.get(60, TimeUnit.SECONDS);
        CompletableFuture<String> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                java.lang.reflect.Field f = TrainerProfileController.class.getDeclaredField("profileTabs");
                f.setAccessible(true);
                TabPane tabs = (TabPane) f.get(ctl.get());
                assertNotNull(tabs);
                assertEquals(3, tabs.getTabs().size());
                StringBuilder ids = new StringBuilder();
                for (Tab t : tabs.getTabs()) {
                    assertNotNull(t.getContent(), t.getId() + " has content");
                    assertTrue(!t.isClosable());
                    ids.append(t.getId()).append(',');
                }
                assertEquals("tabOverview,tabAthletes,tabCertifications,", ids.toString());
                // fx:id doubles as the node id (CSS #id selectors and lookups keep working).
                for (String id : new String[] {"cardRadar", "chartCompetency", "cardScheduleDensity",
                        "heatmapWeeklySchedule", "tableAssignedAthletes", "cardTimeline",
                        "timelineCertifications"}) {
                    java.lang.reflect.Field nf = TrainerProfileController.class.getDeclaredField(id);
                    nf.setAccessible(true);
                    assertEquals(id, ((javafx.scene.Node) nf.get(ctl.get())).getId());
                }
                result.complete("ok");
            } catch (Throwable t) {
                result.completeExceptionally(t);
            }
        });
        assertEquals("ok", result.get(30, TimeUnit.SECONDS));
    }

    @Test
    void certificationTimelineShowsTheCoachsRealCertifications() throws Exception {
        CompletableFuture<ScreenController> ctl = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                ctl.complete(Screen.byKey("trainer-profile").create());
            } catch (Throwable t) {
                ctl.completeExceptionally(t);
            }
        });
        ScreenController c = ctl.get(60, TimeUnit.SECONDS);
        CompletableFuture<String> out = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                java.lang.reflect.Method m = TrainerProfileController.class
                        .getDeclaredMethod("showCertifications", com.gym.model.Trainer.class);
                m.setAccessible(true);
                java.lang.reflect.Field f = TrainerProfileController.class
                        .getDeclaredField("timelineCertifications");
                f.setAccessible(true);
                io.m3fx.controls.data.M3Timeline tl = (io.m3fx.controls.data.M3Timeline) f.get(c);
                m.invoke(c, new com.gym.model.Trainer(1, "A", "01012345678", "", "", 1, "NSCA-CSCS, CPR , ", "", new java.math.BigDecimal("150.00")));
                StringBuilder titles = new StringBuilder();
                tl.getItems().forEach(it -> titles.append(it.getTitle()).append('|'));
                m.invoke(c, new com.gym.model.Trainer(2, "B", "01112345678", "", "", 1, "", "", new java.math.BigDecimal("150.00")));
                out.complete(titles + "#" + tl.getItems().size() + ":" + tl.getItems().get(0).getTitle());
            } catch (Throwable t) {
                out.completeExceptionally(t);
            }
        });
        assertEquals("NSCA-CSCS|CPR|#1:" + com.gym.ui.I18n.tr("coach.cert.none"), out.get(30, TimeUnit.SECONDS));
    }
}
