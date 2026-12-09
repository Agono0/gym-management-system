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

@SuppressWarnings("this-escape")
public class M3Chip extends ToggleButton {

    private final ObjectProperty<ChipVariant> variant =
            new SimpleObjectProperty<>(this, "variant", ChipVariant.ASSIST);
    private final BooleanProperty closable = new SimpleBooleanProperty(this, "closable", false);
    private final BooleanProperty wrapLabel = new SimpleBooleanProperty(this, "wrapLabel", false);
    private final ObjectProperty<Runnable> onClose = new SimpleObjectProperty<>(this, "onClose");

    public M3Chip() {
        this("", ChipVariant.ASSIST);
    }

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
        addEventHandler(KeyEvent.KEY_PRESSED, e -> {
            if (isDisabled()) {
                return;
            }
            if (e.getCode() == KeyCode.SPACE || e.getCode() == KeyCode.ENTER) {
                e.consume();
                fire();
            }
        });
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

    public static M3Chip assist(String text) {
        return new M3Chip(text, ChipVariant.ASSIST);
    }

    public static M3Chip filter(String text) {
        return new M3Chip(text, ChipVariant.FILTER);
    }

    public static M3Chip input(String text) {
        M3Chip chip = new M3Chip(text, ChipVariant.INPUT);
        chip.setClosable(true);
        return chip;
    }

    public static M3Chip suggestion(String text) {
        return new M3Chip(text, ChipVariant.SUGGESTION);
    }

    public M3Chip withIcon(Node icon) {
        setGraphic(icon);
        return this;
    }

    public ObjectProperty<ChipVariant> variantProperty() {
        return variant;
    }

    public ChipVariant getVariant() {
        return variant.get();
    }

    public void setVariant(ChipVariant variant) {
        ChipVariant old = this.variant.get();
        this.variant.set(variant == null ? ChipVariant.ASSIST : variant);
        if (this.variant.get() == ChipVariant.INPUT) {
            setClosable(true);
        }
        updateStyleClass(old, this.variant.get());
    }

    public BooleanProperty wrapLabelProperty() {
        return wrapLabel;
    }

    public boolean isWrapLabel() {
        return wrapLabel.get();
    }

    public void setWrapLabel(boolean wrapLabel) {
        this.wrapLabel.set(wrapLabel);
    }

    public BooleanProperty closableProperty() {
        return closable;
    }

    public boolean isClosable() {
        return closable.get();
    }

    public void setClosable(boolean closable) {
        this.closable.set(closable);
    }

    public ObjectProperty<Runnable> onCloseProperty() {
        return onClose;
    }

    public Runnable getOnClose() {
        return onClose.get();
    }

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

    static final class ChipSkin extends SkinBase<M3Chip> {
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
            boolean isClose = chip.isClosable();
            closeSlot.setVisible(isClose);
            closeSlot.setManaged(isClose);
            boolean showCheck = chip.getVariant() == ChipVariant.FILTER && chip.isSelected();
            if (showCheck) {
                M3Icon check = M3Icon.symbol("check");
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
