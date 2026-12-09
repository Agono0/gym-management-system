package io.m3fx.controls.menu;

import io.m3fx.controls.internal.MotionUtil;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.stage.Popup;

public class M3Menu {

    private final javafx.scene.control.ContextMenu popup = new javafx.scene.control.ContextMenu();

    private javafx.scene.Node pendingOwner;
    private javafx.beans.value.ChangeListener<javafx.geometry.Bounds> pendingLayoutListener;
    private javafx.beans.value.ChangeListener<javafx.scene.Scene> pendingSceneListener;

    public M3Menu() {
        popup.getStyleClass().add("m3-menu");
    }

    public M3Menu item(String text, Runnable onSelect) {
        return item(text, null, onSelect);
    }

    public M3Menu item(String text, javafx.scene.Node icon, Runnable onSelect) {
        MenuItem menuItem = new MenuItem(text == null ? "" : text, icon);
        menuItem.getStyleClass().add("m3-menu-item");
        if (onSelect != null) {
            menuItem.setOnAction(e -> onSelect.run());
        }
        popup.getItems().add(menuItem);
        return this;
    }

    public M3Menu customItem(javafx.scene.Node content) {
        return customItem(content, true);
    }

    public M3Menu customItem(javafx.scene.Node content, boolean hideOnClick) {
        CustomMenuItem custom = new CustomMenuItem(content, hideOnClick);
        custom.getStyleClass().add("m3-menu-item");
        popup.getItems().add(custom);
        return this;
    }

    public M3Menu divider() {
        popup.getItems().add(new SeparatorMenuItem());
        return this;
    }

    public M3Menu submenu(String text, M3Menu submenu) {
        javafx.scene.control.Menu menu =
                new javafx.scene.control.Menu(text == null ? "" : text);
        menu.getStyleClass().add("m3-menu-item");
        if (submenu != null) {
            menu.getItems().addAll(submenu.popup().getItems());
            submenu.popup().getItems().clear();
        }
        popup.getItems().add(menu);
        return this;
    }

    public void show(javafx.scene.Node owner, double screenX, double screenY) {
        popup.show(owner, screenX, screenY);
        animateOpen();
    }

    public void showBelow(javafx.scene.Node owner) {
        cancelDeferredShow();
        javafx.geometry.Bounds bounds = owner.localToScreen(owner.getBoundsInLocal());
        if (bounds != null) {
            showAtAnchorBounds(owner, bounds);
            return;
        }
        pendingOwner = owner;
        pendingLayoutListener = (obs, oldV, newV) -> tryDeferredShow();
        pendingSceneListener = (obs, oldScene, newScene) -> {
            if (newScene == null) {
                cancelDeferredShow();
            } else {
                tryDeferredShow();
            }
        };
        owner.layoutBoundsProperty().addListener(pendingLayoutListener);
        owner.sceneProperty().addListener(pendingSceneListener);
        tryDeferredShow();
    }

    private void tryDeferredShow() {
        if (pendingOwner == null || popup.isShowing()) {
            cancelDeferredShow();
            return;
        }
        javafx.geometry.Bounds bounds = pendingOwner.localToScreen(pendingOwner.getBoundsInLocal());
        if (bounds == null) {
            return;
        }
        javafx.scene.Node owner = pendingOwner;
        cancelDeferredShow();
        showAtAnchorBounds(owner, bounds);
    }

    private void showAtAnchorBounds(javafx.scene.Node owner, javafx.geometry.Bounds bounds) {
        popup.show(owner, bounds.getMinX(), bounds.getMaxY() + 4);
        animateOpen();
    }

    private void cancelDeferredShow() {
        if (pendingOwner != null) {
            if (pendingLayoutListener != null) {
                pendingOwner.layoutBoundsProperty().removeListener(pendingLayoutListener);
            }
            if (pendingSceneListener != null) {
                pendingOwner.sceneProperty().removeListener(pendingSceneListener);
            }
        }
        pendingOwner = null;
        pendingLayoutListener = null;
        pendingSceneListener = null;
    }

    private void animateOpen() {
        javafx.scene.Scene scene = popup.getScene();
        if (scene != null && scene.getRoot() != null) {
            MotionUtil.enter(scene.getRoot(), MotionUtil.MotionDirection.UP, 1.0);
        }
    }

    public void hide() {
        cancelDeferredShow();
        javafx.scene.Scene scene = popup.isShowing() ? popup.getScene() : null;
        if (scene == null || scene.getRoot() == null) {
            popup.hide();
            return;
        }
        javafx.scene.Node root = scene.getRoot();
        MotionUtil.exit(root, () -> {
            if (popup.isShowing()) {
                popup.hide();
            }
        });
    }

    public boolean isShowing() {
        return popup.isShowing();
    }

    public javafx.scene.control.ContextMenu popup() {
        return popup;
    }
}
