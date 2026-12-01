package io.m3fx.controls.fxcontract;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.m3fx.controls.picker.M3Calendar;
import io.m3fx.controls.scene3d.M3Scene3D;
import java.time.DayOfWeek;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * FXMLLoader sets an attribute through a {@code setX}/{@code getX} pair, so properties that only
 * had {@code xProperty()} could not be written from FXML. These accessors are now bound to the properties.
 */
class FxmlAccessorsTest {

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
    void calendarFirstDayOfWeekHasBeanAccessors() throws Throwable {
        onFx(() -> {
            M3Calendar c = new M3Calendar();
            invoke(c, "setFirstDayOfWeek", DayOfWeek.class, DayOfWeek.SATURDAY);
            assertEquals(DayOfWeek.SATURDAY, c.firstDayOfWeekProperty().get());
            c.firstDayOfWeekProperty().set(DayOfWeek.MONDAY);
            assertEquals(DayOfWeek.MONDAY, c.getClass().getMethod("getFirstDayOfWeek").invoke(c));
        });
    }

    @Test
    void scene3dCameraHasBeanAccessors() throws Throwable {
        onFx(() -> {
            M3Scene3D s = new M3Scene3D();
            invoke(s, "setCameraPitch", double.class, 12.0);
            invoke(s, "setCameraYaw", double.class, 34.0);
            invoke(s, "setCameraDistance", double.class, 560.0);
            assertEquals(12.0, s.cameraPitchProperty().get());
            assertEquals(34.0, s.cameraYawProperty().get());
            assertEquals(560.0, s.cameraDistanceProperty().get());
            s.cameraYawProperty().set(77.0);
            assertEquals(77.0, s.getClass().getMethod("getCameraYaw").invoke(s));
        });
    }

    private static void invoke(Object o, String name, Class<?> type, Object arg) throws Exception {
        o.getClass().getMethod(name, type).invoke(o, arg);
    }

    private interface Body {
        void run() throws Exception;
    }

    private static void onFx(Body b) throws Throwable {
        CountDownLatch l = new CountDownLatch(1);
        Throwable[] err = new Throwable[1];
        Platform.runLater(() -> {
            try {
                b.run();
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
