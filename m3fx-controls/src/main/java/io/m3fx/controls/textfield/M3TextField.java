package io.m3fx.controls.textfield;

import java.util.Locale;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

@SuppressWarnings("this-escape")
public class M3TextField extends VBox {

    public static final double CONTAINER_HEIGHT = 56;

    static final double LABEL_FLOAT_Y = -13;

    private static final double ICON_HIT_SIZE = 48;

    private static final javafx.css.PseudoClass OVER_PC = javafx.css.PseudoClass.getPseudoClass("over");

    private final ObjectProperty<TextFieldVariant> variant =
            new SimpleObjectProperty<>(this, "variant", TextFieldVariant.FILLED);
    private final StringProperty labelText = new SimpleStringProperty(this, "labelText", "");
    private final StringProperty supportingText =
            new SimpleStringProperty(this, "supportingText", "");
    private final BooleanProperty error = new SimpleBooleanProperty(this, "error", false);
    private final IntegerProperty maxLength = new SimpleIntegerProperty(this, "maxLength", -1);

    private final Label floatingLabel = new Label();
    private final TextField input = new TextField();
    private TextField alternateInput;
    private javafx.beans.value.ChangeListener<String> alternateTextListener;
    private javafx.beans.value.ChangeListener<Boolean> alternateFocusListener;
    private final Label supportLabel = new Label();
    private final Label counterLabel = new Label();
    private final StackPane inputBox = new StackPane();
    private final HBox inputRow = new HBox();

    public M3TextField() {
        this("", TextFieldVariant.FILLED);
    }

    public M3TextField(String labelText, TextFieldVariant variant) {
        getStyleClass().add("m3-text-field");
        setVariant(variant);
        variantProperty().addListener((obs, oldV, newV) -> updateStyleClass(oldV, newV));

        floatingLabel.getStyleClass().add("m3-text-field-label");
        floatingLabel.textProperty().bind(labelTextProperty());
        floatingLabel.setMouseTransparent(true);

        input.getStyleClass().add("m3-text-field-input");
        inputRow.getChildren().add(input);
        HBox.setHgrow(input, Priority.ALWAYS);
        input.setMinWidth(0);
        input.textProperty().addListener((obs, oldV, newV) -> refreshStates());
        input.focusedProperty().addListener((obs, oldV, newV) -> refreshStates());

        inputBox.getChildren().addAll(inputRow, floatingLabel);
        inputBox.getStyleClass().add("m3-text-field-box");
        StackPane.setAlignment(floatingLabel, Pos.CENTER_LEFT);
        inputBox.setMinHeight(CONTAINER_HEIGHT);

        Region counterSpacer = new Region();
        HBox.setHgrow(counterSpacer, Priority.ALWAYS);
        HBox bottomRow = new HBox(supportLabel, counterSpacer, counterLabel);
        bottomRow.getStyleClass().add("m3-text-field-bottom");
        supportLabel.getStyleClass().add("m3-text-field-support");
        supportLabel.setWrapText(true);
        supportLabel.setMinWidth(0);
        supportLabel.textProperty().bind(supportingTextProperty());
        counterLabel.getStyleClass().add("m3-text-field-counter");

        setLabelText(labelText);
        setSpacing(0);
        setPadding(Insets.EMPTY);
        getChildren().addAll(inputBox, bottomRow);

        errorProperty().addListener((obs, oldV, isError) -> {
            pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("error"), isError);
            refreshStates();
        });
        setFocusTraversable(false);
        refreshStates();
    }

    @Override
    public void requestFocus() {
        input.requestFocus();
    }

    public TextField getInput() {
        return input;
    }

    public ObjectProperty<TextFieldVariant> variantProperty() {
        return variant;
    }

    public TextFieldVariant getVariant() {
        return variant.get();
    }

    public void setVariant(TextFieldVariant variant) {
        TextFieldVariant old = this.variant.get();
        this.variant.set(variant == null ? TextFieldVariant.FILLED : variant);
        updateStyleClass(old, this.variant.get());
    }

    public StringProperty labelTextProperty() {
        return labelText;
    }

    public String getLabelText() {
        return labelText.get();
    }

    public void setLabelText(String labelText) {
        this.labelText.set(labelText == null ? "" : labelText);
    }

    public StringProperty supportingTextProperty() {
        return supportingText;
    }

    public String getSupportingText() {
        return supportingText.get();
    }

    public void setSupportingText(String supportingText) {
        this.supportingText.set(supportingText == null ? "" : supportingText);
    }

    public BooleanProperty errorProperty() {
        return error;
    }

    public boolean isError() {
        return error.get();
    }

    public void setError(boolean error) {
        this.error.set(error);
    }

    public IntegerProperty maxLengthProperty() {
        return maxLength;
    }

    public int getMaxLength() {
        return maxLength.get();
    }

    public void setMaxLength(int maxLength) {
        this.maxLength.set(maxLength);
        refreshStates();
    }

    public String getText() {
        return input.getText();
    }

    public StringProperty textProperty() {
        return input.textProperty();
    }

    public void setText(String text) {
        input.setText(text);
    }

    public void setLeadingIcon(Node icon) {
        inputRow.getChildren().removeIf(n -> "m3-text-field-leading".equals(n.getId()));
        if (icon != null) {
            inputRow.getChildren().add(0, iconHitArea(icon, "m3-text-field-leading"));
        }
        floatingLabel.setTranslateX(icon == null ? 0 : ICON_HIT_SIZE);
    }

    public void setTrailingIcon(Node icon) {
        inputRow.getChildren().removeIf(n -> "m3-text-field-trailing".equals(n.getId()));
        if (icon != null) {
            Node hit = iconHitArea(icon, "m3-text-field-trailing");
            HBox.setMargin(hit, new Insets(0, -16, 0, 0));
            inputRow.getChildren().add(hit);
        }
    }

    private Node iconHitArea(Node icon, String id) {
        javafx.scene.layout.StackPane hit = new javafx.scene.layout.StackPane(icon);
        hit.setId(id);
        hit.getStyleClass().add(id);
        hit.setMinSize(ICON_HIT_SIZE, ICON_HIT_SIZE);
        hit.setPrefSize(ICON_HIT_SIZE, ICON_HIT_SIZE);
        hit.setMaxSize(ICON_HIT_SIZE, ICON_HIT_SIZE);
        hit.setAlignment(Pos.CENTER);
        return hit;
    }

    private void refreshStates() {
        boolean floated = isInputFocused() || isAnyInputNonEmpty();
        pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("floated"), floated);
        double targetY = floated ? LABEL_FLOAT_Y : 0;
        if (floatingLabel.getTranslateY() != targetY) {
            io.m3fx.controls.internal.SpringAnimation.animate(
                    floatingLabel.translateYProperty(), targetY,
                    io.m3fx.controls.internal.SpringAnimation.FAST, null);
        }
        pseudoClassStateChanged(
                javafx.css.PseudoClass.getPseudoClass("input-focused"), isInputFocused());
        if (getMaxLength() > 0) {
            int length = input.getText() == null ? 0 : input.getText().length();
            counterLabel.setText(length + " / " + getMaxLength());
            boolean atOrOverLimit = length >= getMaxLength();
            counterLabel.pseudoClassStateChanged(OVER_PC, atOrOverLimit);
            if (length > getMaxLength()) {
                input.setText(input.getText().substring(0, getMaxLength()));
                input.positionCaret(getMaxLength());
            }
        } else {
            counterLabel.setText("");
            counterLabel.pseudoClassStateChanged(OVER_PC, false);
        }
    }

    private void updateStyleClass(TextFieldVariant oldV, TextFieldVariant newV) {
        if (oldV != null) {
            getStyleClass().remove("m3-text-field-" + oldV.name().toLowerCase(Locale.ROOT));
        }
        if (newV != null && !getStyleClass().contains("m3-text-field-" + newV.name().toLowerCase(Locale.ROOT))) {
            getStyleClass().add("m3-text-field-" + newV.name().toLowerCase(Locale.ROOT));
        }
    }

    public void trackAlternateInput(TextField alternate) {
        if (alternateInput != null) {
            alternateInput.textProperty().removeListener(alternateTextListener);
            alternateInput.focusedProperty().removeListener(alternateFocusListener);
        }
        alternateInput = alternate;
        if (alternate != null) {
            alternateTextListener = (obs, ov, nv) -> refreshStates();
            alternateFocusListener = (obs, ov, nv) -> refreshStates();
            alternate.textProperty().addListener(alternateTextListener);
            alternate.focusedProperty().addListener(alternateFocusListener);
        }
        refreshStates();
    }

    private boolean isInputFocused() {
        return input.isFocused() || (alternateInput != null && alternateInput.isFocused());
    }

    private boolean isAnyInputNonEmpty() {
        return nonEmpty(input) || (alternateInput != null && nonEmpty(alternateInput));
    }

    private static boolean nonEmpty(TextField field) {
        return field.getText() != null && !field.getText().isEmpty();
    }
}
