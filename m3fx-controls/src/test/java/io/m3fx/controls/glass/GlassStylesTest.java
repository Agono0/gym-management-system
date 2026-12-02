package io.m3fx.controls.glass;

import static org.junit.jupiter.api.Assertions.*;

import javafx.application.Platform;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Locks the two glass treatments in {@link GlassStyles} so the A/B choice cannot drift after it is
 * made: option A must stay free of every optical distortion term, and option B must keep the
 * Liquid Glass pipeline.
 *
 * <p>Expectations come from the {@link GlassStyles} Javadoc and the constants it publishes.
 */
class GlassStylesTest {

    private static final double EPS = 1e-9;

    @BeforeAll
    static void initFx() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException e) {
            latch.countDown();
        }
        assertTrue(latch.await(5, TimeUnit.SECONDS), "JavaFX failed to initialize");
    }

    private static void runOnFx(Runnable action) throws Throwable {
        CountDownLatch latch = new CountDownLatch(1);
        Throwable[] error = new Throwable[1];
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable t) {
                error[0] = t;
            } finally {
                latch.countDown();
            }
        });
        assertTrue(latch.await(10, TimeUnit.SECONDS), "JavaFX action timed out");
        if (error[0] != null) {
            throw error[0];
        }
    }

    @Test
    void m3SurfaceHasNoOpticalDistortion() throws Throwable {
        runOnFx(() -> {
            M3GlassPane pane = GlassStyles.m3Surface(null, Color.web("#201A1E"));
            assertEquals(0.0, pane.getRefraction(), EPS, "A must not refract");
            assertEquals(0.0, pane.getBevelDepth(), EPS, "A must not carry a bevel");
            assertEquals(0.0, pane.getBevelWidth(), EPS, "A must not carry a bevel width");
            assertEquals(0.0, pane.getAberration(), EPS, "A must not split color");
            assertEquals(1.0, pane.getMagnify(), EPS, "A must not magnify the backdrop");
            assertEquals(0.0, pane.getNikdelvinDepth(), EPS, "A must not carry the rim");
            assertEquals(0.0, pane.getNikdelvinStrength(), EPS, "A must not carry the rim");
            assertEquals(GlassStyles.M3_SURFACE_BLUR, pane.getBlurRadius(), EPS,
                    "A blurs only enough to soften edges");
            assertTrue(pane.isShadow(), "A takes its depth from M3 elevation");
            assertEquals(GlassShape.RECT, pane.getGlassShape());
            assertEquals(GlassStyles.M3_SHAPE_MEDIUM, pane.getCornerRadius(), EPS);
        });
    }

    @Test
    void m3SurfaceWashIsOpaqueEnoughForBodyText() throws Throwable {
        runOnFx(() -> {
            Color tint = Color.web("#201A1E");
            M3GlassPane pane = GlassStyles.m3Surface(null, tint);
            assertNotNull(pane.getTint(), "A is always tinted with the theme surface color");
            assertEquals(GlassStyles.M3_SURFACE_TINT_ALPHA, pane.getTint().getOpacity(), 1e-6);
            assertEquals(tint.getRed(), pane.getTint().getRed(), 1e-6, "hue comes from the theme");
            assertEquals(tint.getGreen(), pane.getTint().getGreen(), 1e-6);
            assertEquals(tint.getBlue(), pane.getTint().getBlue(), 1e-6);
            assertTrue(GlassStyles.M3_SURFACE_TINT_ALPHA >= 0.90,
                    "the wash must stay dense enough for AA body text over any backdrop");
        });
    }

    @Test
    void liquidLayerKeepsTheLiquidGlassPipeline() throws Throwable {
        runOnFx(() -> {
            M3GlassPane pane = GlassStyles.liquidLayer(null, Color.web("#201A1E"));
            assertTrue(pane.getRefraction() > 0.0, "B keeps the refraction bezel");
            assertTrue(pane.getBevelDepth() > 0.0, "B keeps the bevel");
            assertEquals(GlassStyles.LIQUID_LAYER_BLUR, pane.getBlurRadius(), EPS,
                    "B keeps the regular Liquid Glass blur");
            assertNotNull(pane.getTint(), "B is tinted into the M3 theme");
            assertEquals(GlassStyles.LIQUID_LAYER_TINT_ALPHA, pane.getTint().getOpacity(), 1e-6);
            assertTrue(GlassStyles.LIQUID_LAYER_TINT_ALPHA < GlassStyles.M3_SURFACE_TINT_ALPHA,
                    "B must stay the more transparent of the two, or the comparison is meaningless");
        });
    }

    @Test
    void m3GlassEdgeKeepsTheWashAndConfinesOpticsToTheRim() throws Throwable {
        runOnFx(() -> {
            M3GlassPane pane = GlassStyles.m3GlassEdge(null, Color.web("#201A1E"));
            assertEquals(GlassStyles.M3_SURFACE_TINT_ALPHA, pane.getTint().getOpacity(), 1e-6,
                    "C keeps A's dense wash, which is what keeps body text legible");
            assertTrue(pane.getRefraction() > 0.0, "C keeps glass optics");
            assertTrue(pane.getBevelWidth() <= 0.05,
                    "C's bevel is a rim band, not a lens over the middle of the surface");
            assertEquals(1.0, pane.getMagnify(), EPS, "C never magnifies what is behind the text");
            assertEquals(0.0, pane.getAberration(), EPS, "C never splits color");
            assertEquals(0.0, pane.getNikdelvinStrength(), EPS);
            assertEquals(GlassStyles.M3_SURFACE_BLUR, pane.getBlurRadius(), EPS);
        });
    }

    @Test
    void m3GlassBalancedTradesWashForVisibleGlass() throws Throwable {
        runOnFx(() -> {
            M3GlassPane pane = GlassStyles.m3GlassBalanced(null, Color.web("#201A1E"));
            assertEquals(GlassStyles.GLASS_BALANCED_TINT_ALPHA, pane.getTint().getOpacity(), 1e-6);
            assertTrue(GlassStyles.GLASS_BALANCED_TINT_ALPHA < GlassStyles.M3_SURFACE_TINT_ALPHA,
                    "D is lighter than the plain surface on purpose: that is what lets the glass read");
            assertTrue(pane.getRefraction() > 0.0);
            assertTrue(pane.getBevelWidth() <= 0.05, "the optics stay a rim band");
            assertEquals(1.0, pane.getMagnify(), EPS);
            assertEquals(0.0, pane.getAberration(), EPS);
        });
    }

    @Test
    void theDefaultCardSurfaceIsTheBalancedRimGlass() throws Throwable {
        runOnFx(() -> {
            M3GlassPane pane = GlassStyles.defaultSurface(null, Color.web("#201A1E"));
            assertEquals(GlassStyles.GLASS_BALANCED_TINT_ALPHA, pane.getTint().getOpacity(), 1e-6,
                    "the default card surface is D; A is only for surfaces that must not depend on a backdrop");
            assertTrue(pane.getRefraction() > 0.0);
        });
    }

    @Test
    void bothTreatmentsShareShapeSoOnlyTheTreatmentDiffers() throws Throwable {
        runOnFx(() -> {
            M3GlassPane a = GlassStyles.m3Surface(null, null);
            M3GlassPane b = GlassStyles.liquidLayer(null, null);
            assertEquals(a.getGlassShape(), b.getGlassShape());
            assertEquals(a.getCornerRadius(), b.getCornerRadius(), EPS);
            assertNull(a.getTint(), "a null theme color leaves the surface untinted");
            assertNull(b.getTint(), "a null theme color leaves the surface untinted");
        });
    }
}
