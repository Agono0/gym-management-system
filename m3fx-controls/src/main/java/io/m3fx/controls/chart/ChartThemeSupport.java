package io.m3fx.controls.chart;

import javafx.collections.MapChangeListener;
import javafx.scene.Scene;
import javafx.scene.layout.Region;

final class ChartThemeSupport {

    private ChartThemeSupport() {}

    static void attach(Region chart, Runnable repaint) {
        Listener listener = new Listener(repaint);
        chart.sceneProperty().addListener((obs, oldScene, newScene) ->
                listener.sceneChanged(oldScene, newScene));
        listener.sceneChanged(null, chart.getScene());
    }

    private static final class Listener {
        private final Runnable repaint;
        private final MapChangeListener<Object, Object> themeListener;

        Listener(Runnable repaint) {
            this.repaint = repaint;
            this.themeListener = change -> {
                if ("m3fx.theme".equals(change.getKey())) {
                    repaint.run();
                }
            };
        }

        void sceneChanged(Scene oldScene, Scene newScene) {
            if (oldScene == newScene) {
                return;
            }
            if (oldScene != null) {
                oldScene.getProperties().removeListener(themeListener);
            }
            if (newScene != null) {
                newScene.getProperties().addListener(themeListener);
            }
            repaint.run();
        }
    }
}
