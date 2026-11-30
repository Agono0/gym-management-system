package io.m3fx.controls.layoutcheck;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.m3fx.controls.M3Stylesheets;
import io.m3fx.controls.appbar.M3TopAppBar;
import io.m3fx.controls.appbar.TopAppBarVariant;
import io.m3fx.controls.textfield.M3TextField;
import io.m3fx.controls.textfield.TextFieldVariant;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Rendered-layout checks: the text-field icon hit targets and the medium app bar title in a narrow parent. */
class ControlsLayoutVerifyTest {

    private static final String LONG = "Membership renewal payment reminder notice 37";

    @BeforeAll
    static void initFx() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException e) {
            latch.countDown();
        }
        assertTrue(latch.await(5, TimeUnit.SECONDS));
        Platform.setImplicitExit(false);
    }

    private static void fx(Runnable r) throws Throwable {
        CountDownLatch l = new CountDownLatch(1);
        Throwable[] err = new Throwable[1];
        Platform.runLater(() -> {
            try {
                r.run();
            } catch (Throwable t) {
                err[0] = t;
            } finally {
                l.countDown();
            }
        });
        assertTrue(l.await(15, TimeUnit.SECONDS));
        if (err[0] != null) {
            throw err[0];
        }
    }

    /** Lays the control out in a parent of exactly {@code width} px and returns that parent. */
    private static StackPane host(Region control, double width) {
        StackPane parent = new StackPane(control);
        parent.setAlignment(Pos.TOP_LEFT);
        parent.setMinWidth(width);
        parent.setPrefWidth(width);
        parent.setMaxWidth(width);
        Scene scene = new Scene(parent, width, 400);
        M3Stylesheets.applyTo(scene, M3Stylesheets.getLatestTheme());
        parent.applyCss();
        parent.layout();
        return parent;
    }

    @Test
    void mediumTopAppBarWrapsLongTitle() throws Throwable {
        fx(() -> {
            M3TopAppBar bar = new M3TopAppBar(LONG, TopAppBarVariant.MEDIUM);
            StackPane parent = host(bar, 200);
            assertEquals(200, bar.getLayoutBounds().getWidth(), 0.5);
            Node headline = bar.lookup(".m3-top-app-bar-headline");
            assertTrue(headline != null && headline.getLayoutBounds().getWidth() <= 200.5, "headline stays inside");
            assertEquals(200, parent.getWidth(), 1e-6);
        });
    }

    @Test
    void textFieldIconHitTargetsAre48Square() throws Throwable {
        fx(() -> {
            M3TextField field = new M3TextField("Name", TextFieldVariant.FILLED);
            field.setLeadingIcon(new Region());
            field.setTrailingIcon(new Region());
            host(field, 300);
            for (String id : List.of("#m3-text-field-leading", "#m3-text-field-trailing")) {
                Node hit = field.lookup(id);
                assertEquals(48, hit.getLayoutBounds().getWidth(), 1e-6, id + " width rendered");
                assertEquals(48, hit.getLayoutBounds().getHeight(), 1e-6, id + " height rendered");
            }
        });
    }
}
