package io.m3fx.controls.menu;

import io.m3fx.controls.internal.MotionUtil;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.stage.Popup;

/**
 * M3 menu shown in a {@link Popup} with keyboard navigation.
 *
 * <p>See <a href="https://m3.material.io/components/menus/overview">M3 menus</a>. Surface
 * container, extra-small shape (4dp), elevation level 2; items are label-large with leading/trailing
 * icon support via {@link #item(String, javafx.scene.Node, Runnable)}. Opens with a short
 * token-driven fade-and-rise; ESC closes and focus returns to the opener (JavaFX popup behavior).
 */
public class M3Menu {

    private final javafx.scene.control.ContextMenu popup = new javafx.scene.control.ContextMenu();

    // Deferred showBelow state: one pending owner at a time; listeners are removed as soon as
    // the deferred show runs or the owner leaves its scene.
    private javafx.scene.Node pendingOwner;
    private javafx.beans.value.ChangeListener<javafx.geometry.Bounds> pendingLayoutListener;
    private javafx.beans.value.ChangeListener<javafx.scene.Scene> pendingSceneListener;

    /** Creates an empty menu. */
    public M3Menu() {
        popup.getStyleClass().add("m3-menu");
    }

    /**
     * Adds a text item.
     *
     * @param text item text
     * @param onSelect selection handler, may be {@code null}
     * @return this menu, for chaining
     */
    public M3Menu item(String text, Runnable onSelect) {
        return item(text, null, onSelect);
    }

    /**
     * Adds an item with a leading icon.
     *
     * @param text item text
     * @param icon leading icon, may be {@code null}
     * @param onSelect selection handler, may be {@code null}
     * @return this menu, for chaining
     */
    public M3Menu item(String text, javafx.scene.Node icon, Runnable onSelect) {
        MenuItem menuItem = new MenuItem(text == null ? "" : text, icon);
        menuItem.getStyleClass().add("m3-menu-item");
        if (onSelect != null) {
            menuItem.setOnAction(e -> onSelect.run());
        }
        popup.getItems().add(menuItem);
        return this;
    }

    /**
     * Adds a custom node item.
     *
     * @param content custom content
     * @return this menu, for chaining
     */
    public M3Menu customItem(javafx.scene.Node content) {
        return customItem(content, true);
    }

    /**
     * Adds a custom node item that can keep the menu open when it is clicked, for rows that hold a
     * control of their own (a switch, a slider) instead of firing an action.
     *
     * @param content custom content
     * @param hideOnClick whether a click on the row closes the menu
     * @return this menu, for chaining
     */
    public M3Menu customItem(javafx.scene.Node content, boolean hideOnClick) {
        CustomMenuItem custom = new CustomMenuItem(content, hideOnClick);
        custom.getStyleClass().add("m3-menu-item");
        popup.getItems().add(custom);
        return this;
    }

    /**
     * Adds a divider between items.
     *
     * @return this menu, for chaining
     */
    public M3Menu divider() {
        popup.getItems().add(new SeparatorMenuItem());
        return this;
    }

    /**
     * Adds a cascading submenu (spec cascading menu support).
     *
     * @param text submenu label
     * @param submenu the menu to open from this item; its current items are moved into the submenu
     * @return this menu, for chaining
     */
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

    /**
     * Shows the menu anchored to a node.
     *
     * @param owner the anchor node
     * @param screenX screen x
     * @param screenY screen y
     */
    public void show(javafx.scene.Node owner, double screenX, double screenY) {
        popup.show(owner, screenX, screenY);
        animateOpen();
    }

    /**
     * Shows the menu below its anchor node. If the anchor has no screen coordinates yet
     * (shown before layout, or before its window exists) the show is deferred until they become
     * valid — the menu is never dropped at the screen origin.
     *
     * @param owner the anchor node
     */
    public void showBelow(javafx.scene.Node owner) {
        cancelDeferredShow();
        javafx.geometry.Bounds bounds = owner.localToScreen(owner.getBoundsInLocal());
        if (bounds != null) {
            showAtAnchorBounds(owner, bounds);
            return;
        }
        // Defer: re-check whenever the anchor's layout bounds change or its scene changes.
        pendingOwner = owner;
        pendingLayoutListener = (obs, oldV, newV) -> tryDeferredShow();
        pendingSceneListener = (obs, oldScene, newScene) -> {
            if (newScene == null) {
                cancelDeferredShow(); // the anchor never got a window; abort instead of guessing
            } else {
                tryDeferredShow();
            }
        };
        owner.layoutBoundsProperty().addListener(pendingLayoutListener);
        owner.sceneProperty().addListener(pendingSceneListener);
        tryDeferredShow();
    }

    /** Runs a deferred showBelow once the anchor has valid screen bounds. */
    private void tryDeferredShow() {
        if (pendingOwner == null || popup.isShowing()) {
            cancelDeferredShow();
            return;
        }
        javafx.geometry.Bounds bounds = pendingOwner.localToScreen(pendingOwner.getBoundsInLocal());
        if (bounds == null) {
            return; // still waiting for layout/window
        }
        javafx.scene.Node owner = pendingOwner;
        cancelDeferredShow();
        showAtAnchorBounds(owner, bounds);
    }

    /** Shows the popup under the anchor's screen bounds (never at the screen origin). */
    private void showAtAnchorBounds(javafx.scene.Node owner, javafx.geometry.Bounds bounds) {
        popup.show(owner, bounds.getMinX(), bounds.getMaxY() + 4);
        animateOpen();
    }

    /** Detaches the deferral listeners and clears the pending state. */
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

    /**
     * Short token-driven open transition (fade + slight rise) on the popup's root so the menu
     * settles instead of popping. Uses the shared slide-in helper; a menu hidden mid-animation
     * simply discards its detached scene, so no cleanup is required.
     */
    private void animateOpen() {
        javafx.scene.Scene scene = popup.getScene();
        if (scene != null && scene.getRoot() != null) {
            // The menu's own spring entrance (fade plus a short travel) instead of a fixed-duration
            // slide: the settle is what makes the expansion read as smooth. Scale is pinned at 1.0
            // because a scaling popup root would resize the popup window on every frame.
            MotionUtil.enter(scene.getRoot(), MotionUtil.MotionDirection.UP, 1.0);
        }
    }

    /** Hides the menu and cancels a deferred {@link #showBelow(javafx.scene.Node)} still waiting. */
    public void hide() {
        cancelDeferredShow();
        javafx.scene.Scene scene = popup.isShowing() ? popup.getScene() : null;
        if (scene == null || scene.getRoot() == null) {
            popup.hide();
            return;
        }
        // Collapse the same way it expanded: the popup fades out on the way down and is only
        // dropped once the motion is done. A re-open during that window cancels the exit (enter()
        // stops the tracked animation), so the menu never disappears under the pointer.
        javafx.scene.Node root = scene.getRoot();
        MotionUtil.exit(root, () -> {
            if (popup.isShowing()) {
                popup.hide();
            }
        });
    }

    /**
     * Returns {@code true} while the popup is showing.
     *
     * @return whether showing
     */
    public boolean isShowing() {
        return popup.isShowing();
    }

    /** Returns the underlying popup (for advanced anchoring). */
    public javafx.scene.control.ContextMenu popup() {
        return popup;
    }
}
