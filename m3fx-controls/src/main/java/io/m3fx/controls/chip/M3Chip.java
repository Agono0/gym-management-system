package io.m3fx.controls.chip;

import io.m3fx.controls.icon.M3Icon;
import java.util.Locale;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Skin;
import javafx.scene.control.SkinBase;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

/**
 * M3 chip: assist, filter, input and suggestion variants with icon support and selection state.
 *
 * <p>See <a href="https://m3.material.io/components/chips/overview">M3 chips</a> and the
 * <a href="https://m3.material.io/components/chips/accessibility">chips accessibility table</a>.
 * Height 32dp, small shape (8dp), label-large type. Filter chips toggle selection; input chips
 * expose a close action; all variants meet the 48dp touch target via padding. Keyboard:
 * Space/Enter activate (and select/deselect) the focused chip, Delete/Backspace removes a
 * closable one.
 */
// Suppressed this-escape (false positives javac 27 cannot see across the module boundary):
// (1) the JavaFX property-bean idiom new Simple*Property(this, ...) - the property
// constructor only stores the bean reference, exactly like every built-in control;
// (2) constructor calls to JavaFX final methods (getStyleClass(), setAccessibleRole())
// - final, but javac does not honor ACC_FINAL for symbols from another module. This
// class's own overridable methods are never called during construction.
@SuppressWarnings("this-escape")
public class M3Chip extends ToggleButton {

    private final ObjectProperty<ChipVariant> variant =
            new SimpleObjectProperty<>(this, "variant", ChipVariant.ASSIST);
    private final BooleanProperty closable = new SimpleBooleanProperty(this, "closable", false);
    private final BooleanProperty wrapLabel = new SimpleBooleanProperty(this, "wrapLabel", false);
    private final ObjectProperty<Runnable> onClose = new SimpleObjectProperty<>(this, "onClose");

    /** Creates an assist chip. */
    public M3Chip() {
        this("", ChipVariant.ASSIST);
    }

    /**
     * Creates a chip with text and variant.
     *
     * @param text label text
     * @param variant chip variant
     */
    public M3Chip(String text, ChipVariant variant) {
        super(text == null ? "" : text);
        getStyleClass().add("m3-chip");
        setMinHeight(32);
        setMinWidth(Region.USE_PREF_SIZE);
        setVariant(variant);
        wrapLabel.addListener((obs, oldV, on) -> setMinWidth(on ? Region.USE_COMPUTED_SIZE : Region.USE_PREF_SIZE));
        variantProperty().addListener((obs, oldV, newV) -> updateStyleClass(oldV, newV));
        closableProperty().addListener((obs, oldV, nowClosable) -> {
            pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("closable"), nowClosable);
        });
        addEventHandler(javafx.event.ActionEvent.ACTION, e -> {
            if (getVariant() != ChipVariant.FILTER && getVariant() != ChipVariant.INPUT) {
                setSelected(false);
            }
        });
        setFocusTraversable(true);
        // Keyboard parity per the M3 chips keyboard table: Space/Enter activate, select or
        // deselect the focused chip (the custom SkinBase skin has no ButtonBehavior, so the
        // firing that ToggleButton skins normally install must be done here). Filter chips
        // toggle via fire(); assist/suggestion/input fire action and the ACTION handler below
        // resets the selection.
        addEventHandler(KeyEvent.KEY_PRESSED, e -> {
            if (isDisabled()) {
                return;
            }
            if (e.getCode() == KeyCode.SPACE || e.getCode() == KeyCode.ENTER) {
                e.consume();
                fire();
            }
        });
        // Keyboard parity with the X affordance: Delete/Backspace removes a closable chip.
        addEventHandler(KeyEvent.KEY_PRESSED, e -> {
            if (isDisabled() || !isClosable()) {
                return;
            }
            if (e.getCode() == KeyCode.DELETE || e.getCode() == KeyCode.BACK_SPACE) {
                e.consume();
                Runnable callback = getOnClose();
                if (callback != null) {
                    callback.run();
                }
            }
        });
        textProperty().addListener((obs, oldV, newV) -> updateAccessibleText());
        selectedProperty().addListener((obs, oldV, newV) -> updateAccessibleText());
        variantProperty().addListener((obs, oldV, newV) -> updateAccessibleText());
        closableProperty().addListener((obs, oldV, newV) -> updateAccessibleText());
        updateAccessibleText();
    }

    /**
     * Keeps the announced text in sync with chip state: selected filter chips announce
     * {@code "selected"} and closable chips advertise the Delete-key removal.
     */
    private void updateAccessibleText() {
        StringBuilder announced = new StringBuilder(getText());
        if (getVariant() == ChipVariant.FILTER && isSelected()) {
            announced.append(", selected");
        }
        if (isClosable()) {
            announced.append(", press Delete to remove");
        }
        setAccessibleText(announced.toString());
    }

    /**
     * Creates an assist chip.
     *
     * @param text label text
     * @return the chip
     */
    public static M3Chip assist(String text) {
        return new M3Chip(text, ChipVariant.ASSIST);
    }

    /**
     * Creates a filter chip.
     *
     * @param text label text
     * @return the chip
     */
    public static M3Chip filter(String text) {
        return new M3Chip(text, ChipVariant.FILTER);
    }

    /**
     * Creates an input chip.
     *
     * @param text label text
     * @return the chip
     */
    public static M3Chip input(String text) {
        M3Chip chip = new M3Chip(text, ChipVariant.INPUT);
        chip.setClosable(true);
        return chip;
    }

    /**
     * Creates a suggestion chip.
     *
     * @param text label text
     * @return the chip
     */
    public static M3Chip suggestion(String text) {
        return new M3Chip(text, ChipVariant.SUGGESTION);
    }

    /**
     * Sets the leading icon graphic.
     *
     * @param icon icon node
     * @return this chip, for chaining
     */
    public M3Chip withIcon(Node icon) {
        setGraphic(icon);
        return this;
    }

    /** Returns the variant property. */
    public ObjectProperty<ChipVariant> variantProperty() {
        return variant;
    }

    /** Returns the variant. */
    public ChipVariant getVariant() {
        return variant.get();
    }

    /**
     * Sets the variant.
     *
     * @param variant the new variant
     */
    public void setVariant(ChipVariant variant) {
        ChipVariant old = this.variant.get();
        this.variant.set(variant == null ? ChipVariant.ASSIST : variant);
        if (this.variant.get() == ChipVariant.INPUT) {
            setClosable(true);
        }
        updateStyleClass(old, this.variant.get());
    }

    /**
     * Returns the wrapLabel property. When {@code true} the label may wrap onto several lines and
     * the chip can shrink below its single-line width. Default {@code false} (min width equals
     * the preferred width, label never wraps).
     *
     * @return the wrapLabel property
     */
    public BooleanProperty wrapLabelProperty() {
        return wrapLabel;
    }

    /**
     * Returns whether the label may wrap.
     *
     * @return {@code true} if wrapping is enabled
     */
    public boolean isWrapLabel() {
        return wrapLabel.get();
    }

    /**
     * Sets whether the label may wrap onto several lines (opt-in, default {@code false}).
     *
     * @param wrapLabel {@code true} to allow wrapping and shrinking
     */
    public void setWrapLabel(boolean wrapLabel) {
        this.wrapLabel.set(wrapLabel);
    }

    /** Returns the closable property (input chips show a close affordance). */
    public BooleanProperty closableProperty() {
        return closable;
    }

    /** Returns whether the chip is closable. */
    public boolean isClosable() {
        return closable.get();
    }

    /**
     * Sets whether the chip shows a close affordance.
     *
     * @param closable {@code true} for closable
     */
    public void setClosable(boolean closable) {
        this.closable.set(closable);
    }

    /** Returns the on-close callback property. */
    public ObjectProperty<Runnable> onCloseProperty() {
        return onClose;
    }

    /** Returns the on-close callback. */
    public Runnable getOnClose() {
        return onClose.get();
    }

    /**
     * Sets the on-close callback run when the close affordance is clicked.
     *
     * @param onClose the callback
     */
    public void setOnClose(Runnable onClose) {
        this.onClose.set(onClose);
    }

    @Override
    protected Skin<?> createDefaultSkin() {
        return new ChipSkin(this);
    }

    private void updateStyleClass(ChipVariant oldV, ChipVariant newV) {
        if (oldV != null) {
            getStyleClass().remove("m3-chip-" + oldV.name().toLowerCase(Locale.ROOT));
        }
        if (newV != null && !getStyleClass().contains("m3-chip-" + newV.name().toLowerCase(Locale.ROOT))) {
            getStyleClass().add("m3-chip-" + newV.name().toLowerCase(Locale.ROOT));
        }
    }

    /** Skin laying out leading icon, chip label and trailing close affordance. */
    static final class ChipSkin extends SkinBase<M3Chip> {
        /** Focus indicator drawn outside the container: secondary, 3dp, 2dp offset. */
        private final Region focusRing = new Region();
        private final HBox root = new HBox(6);
        private final StackPane leadingSlot = new StackPane();
        private final Label textLabel = new Label();
        private final StackPane closeSlot = new StackPane();
        private final javafx.beans.value.ChangeListener<Node> graphicListener;
        private final javafx.beans.value.ChangeListener<Boolean> closableListener;
        private final javafx.beans.value.ChangeListener<Boolean> selectedListener;
        private final javafx.beans.value.ChangeListener<ChipVariant> variantListener;
        private final javafx.beans.value.ChangeListener<Boolean> wrapListener;

        ChipSkin(M3Chip chip) {
            super(chip);
            root.setAlignment(Pos.CENTER);
            root.getStyleClass().add("m3-chip-content");
            root.setMouseTransparent(false);
            root.setMinWidth(Region.USE_PREF_SIZE);

            leadingSlot.getStyleClass().add("m3-chip-leading");
            textLabel.getStyleClass().add("m3-chip-text");
            textLabel.textProperty().bind(chip.textProperty());
            textLabel.textFillProperty().bind(chip.textFillProperty());
            textLabel.fontProperty().bind(chip.fontProperty());
            textLabel.setMinWidth(Region.USE_PREF_SIZE);
            textLabel.setTextOverrun(javafx.scene.control.OverrunStyle.CLIP);
            textLabel.setEllipsisString("");

            M3Icon closeIcon = M3Icon.symbol("close");
            closeIcon.setScaleX(0.7);
            closeIcon.setScaleY(0.7);
            closeSlot.getStyleClass().add("m3-chip-close");
            closeSlot.getChildren().add(closeIcon);
            closeSlot.setCursor(javafx.scene.Cursor.HAND);

            closeSlot.addEventHandler(MouseEvent.MOUSE_PRESSED, javafx.event.Event::consume);
            closeSlot.addEventHandler(MouseEvent.MOUSE_RELEASED, javafx.event.Event::consume);
            closeSlot.addEventHandler(MouseEvent.MOUSE_CLICKED, e -> {
                e.consume();
                Runnable onClose = chip.getOnClose();
                if (onClose != null) {
                    onClose.run();
                }
            });

            root.addEventHandler(MouseEvent.MOUSE_CLICKED, e -> {
                if (!chip.isDisabled()) {
                    chip.fire();
                }
            });

            graphicListener = (o, ov, nv) -> updateSlots(chip);
            closableListener = (o, ov, nv) -> updateSlots(chip);
            selectedListener = (o, ov, nv) -> updateSlots(chip);
            variantListener = (o, ov, nv) -> updateSlots(chip);
            chip.graphicProperty().addListener(graphicListener);
            chip.closableProperty().addListener(closableListener);
            chip.selectedProperty().addListener(selectedListener);
            chip.variantProperty().addListener(variantListener);

            wrapListener = (o, ov, nv) -> applyWrap(nv);
            chip.wrapLabelProperty().addListener(wrapListener);
            applyWrap(chip.isWrapLabel());
            updateSlots(chip);
            root.getChildren().addAll(leadingSlot, textLabel, closeSlot);
            focusRing.getStyleClass().add("m3-chip-focus-ring");
            focusRing.setMouseTransparent(true);
            focusRing.setManaged(false);
            getChildren().addAll(focusRing, root);
        }

        @Override
        protected void layoutChildren(double x, double y, double w, double h) {
            super.layoutChildren(x, y, w, h);
            // Ring sits 2dp off the container edge with a 3dp line: 5dp outside the control bounds.
            focusRing.resizeRelocate(-5, -5, getSkinnable().getWidth() + 10, getSkinnable().getHeight() + 10);
        }

        @Override
        public void dispose() {
            M3Chip chip = getSkinnable();
            if (chip != null) {
                chip.graphicProperty().removeListener(graphicListener);
                chip.closableProperty().removeListener(closableListener);
                chip.selectedProperty().removeListener(selectedListener);
                chip.variantProperty().removeListener(variantListener);
                chip.wrapLabelProperty().removeListener(wrapListener);
                textLabel.textProperty().unbind();
                textLabel.textFillProperty().unbind();
                textLabel.fontProperty().unbind();
            }
            super.dispose();
        }

        private void applyWrap(boolean wrap) {
            double min = wrap ? Region.USE_COMPUTED_SIZE : Region.USE_PREF_SIZE;
            textLabel.setWrapText(wrap);
            textLabel.setMinWidth(min);
            root.setMinWidth(min);
            getSkinnable().requestLayout();
        }

        private void updateSlots(M3Chip chip) {
            // The close slot is settled FIRST: the selected branch below returns early, and when it
            // ran before this line a chip that was already selected when its skin was built kept
            // the close slot at its default (visible) and showed a stray X beside the checkmark.
            boolean isClose = chip.isClosable();
            closeSlot.setVisible(isClose);
            closeSlot.setManaged(isClose);
            // Selected filter chips replace any leading icon with the spec checkmark (18px box).
            boolean showCheck = chip.getVariant() == ChipVariant.FILTER && chip.isSelected();
            if (showCheck) {
                M3Icon check = M3Icon.symbol("check");
                // setSize scales the glyph as well as the box. Setting only min/pref/max left a
                // 24px checkmark inside an 18px slot, which reads as a cropped mark.
                check.setSize(18);
                check.setNodeOrientation(javafx.geometry.NodeOrientation.LEFT_TO_RIGHT);
                leadingSlot.getChildren().setAll(check);
                leadingSlot.setVisible(true);
                leadingSlot.setManaged(true);
                return;
            }
            Node g = chip.getGraphic();
            leadingSlot.getChildren().clear();
            if (g != null) {
                leadingSlot.getChildren().add(g);
                leadingSlot.setVisible(true);
                leadingSlot.setManaged(true);
            } else {
                leadingSlot.setVisible(false);
                leadingSlot.setManaged(false);
            }

        }

        @Override
        protected double computeMinWidth(
                double height, double topInset, double rightInset, double bottomInset, double leftInset) {
            if (getSkinnable().isWrapLabel()) {
                return root.minWidth(height) + leftInset + rightInset;
            }
            return computePrefWidth(height, topInset, rightInset, bottomInset, leftInset);
        }

        @Override
        protected double computePrefWidth(
                double height, double topInset, double rightInset, double bottomInset, double leftInset) {
            return root.prefWidth(height) + leftInset + rightInset;
        }

        @Override
        protected double computeMinHeight(
                double width, double topInset, double rightInset, double bottomInset, double leftInset) {
            return Math.max(32.0, root.prefHeight(width) + topInset + bottomInset);
        }

        @Override
        protected double computePrefHeight(
                double width, double topInset, double rightInset, double bottomInset, double leftInset) {
            return Math.max(32.0, root.prefHeight(width) + topInset + bottomInset);
        }
    }
}
