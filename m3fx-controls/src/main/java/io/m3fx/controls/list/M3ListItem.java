package io.m3fx.controls.list;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

@SuppressWarnings("this-escape")
public class M3ListItem extends HBox {

    public static final int ONE_LINE = 1;
    public static final int TWO_LINES = 2;
    public static final int THREE_LINES = 3;

    private final StringProperty headline = new SimpleStringProperty(this, "headline", "");
    private final StringProperty supporting = new SimpleStringProperty(this, "supporting", "");
    private final StringProperty overline = new SimpleStringProperty(this, "overline", "");

    private final Label overlineLabel = new Label();
    private final Label headlineLabel = new Label();
    private final Label supportingLabel = new Label();
    private final HBox leadingBox = new HBox();
    private final HBox trailingBox = new HBox();
    private final VBox textBox = new VBox(2);
    private int lines = ONE_LINE;

    public M3ListItem() {
        this("", "", ONE_LINE);
    }

    public M3ListItem(String headline, String supporting, int lines) {
        getStyleClass().add("m3-list-item");
        leadingBox.getStyleClass().add("m3-list-leading");
        trailingBox.getStyleClass().add("m3-list-trailing");
        overlineLabel.getStyleClass().add("m3-list-overline");
        headlineLabel.getStyleClass().add("m3-list-headline");
        supportingLabel.getStyleClass().add("m3-list-supporting");
        overlineLabel.textProperty().bind(overlineProperty());
        headlineLabel.textProperty().bind(headlineProperty());
        supportingLabel.textProperty().bind(supportingProperty());
        textBox.getChildren().addAll(overlineLabel, headlineLabel);
        HBox.setHgrow(textBox, Priority.ALWAYS);
        setAlignment(Pos.CENTER_LEFT);
        setSpacing(16);
        setHeadline(headline);
        setSupporting(supporting);
        setLines(lines);
        rebuild();
        headlineProperty().addListener((obs, oldV, newV) -> updateAccessibleText());
        supportingProperty().addListener((obs, oldV, newV) -> updateAccessibleText());
        overlineProperty().addListener((obs, oldV, newV) -> updateAccessibleText());
        updateAccessibleText();
    }

    private void updateAccessibleText() {
        StringBuilder announced = new StringBuilder();
        if (!getOverline().isEmpty()) {
            announced.append(getOverline()).append(", ");
        }
        announced.append(getHeadline());
        if (!getSupporting().isEmpty()) {
            announced.append(", ").append(getSupporting());
        }
        setAccessibleText(announced.toString());
    }

    private void rebuild() {
        getChildren().setAll(leadingBox, textBox, trailingBox);
        boolean twoOrThree = textBox.getChildren().contains(supportingLabel);
        String support = getSupporting();
        boolean needsSupport = support != null && !support.isEmpty();
        if (needsSupport && !twoOrThree) {
            textBox.getChildren().add(supportingLabel);
        } else if (!needsSupport && twoOrThree) {
            textBox.getChildren().remove(supportingLabel);
        }
        boolean needsOverline = getOverline() != null && !getOverline().isEmpty();
        boolean hasOverline = textBox.getChildren().contains(overlineLabel);
        if (needsOverline && !hasOverline) {
            textBox.getChildren().add(0, overlineLabel);
        } else if (!needsOverline && hasOverline) {
            textBox.getChildren().remove(overlineLabel);
        }
        leadingBox.setManaged(getLeading() != null);
        trailingBox.setManaged(getTrailing() != null);
        applyHeight();
    }

    private void applyHeight() {
        int natural = ONE_LINE;
        if (!getSupporting().isEmpty()) {
            natural++;
        }
        if (!getOverline().isEmpty()) {
            natural++;
        }
        int effective = Math.min(THREE_LINES, Math.max(lines, natural));
        setMinHeight(switch (effective) {
            case THREE_LINES -> 88;
            case TWO_LINES -> 72;
            default -> 56;
        });
    }

    public StringProperty headlineProperty() {
        return headline;
    }

    public String getHeadline() {
        return headline.get();
    }

    public void setHeadline(String headline) {
        this.headline.set(headline == null ? "" : headline);
        rebuild();
    }

    public StringProperty supportingProperty() {
        return supporting;
    }

    public String getSupporting() {
        return supporting.get();
    }

    public void setSupporting(String supporting) {
        this.supporting.set(supporting == null ? "" : supporting);
        rebuild();
    }

    public StringProperty overlineProperty() {
        return overline;
    }

    public String getOverline() {
        return overline.get();
    }

    public void setOverline(String overline) {
        this.overline.set(overline == null ? "" : overline);
        rebuild();
    }

    public void setLines(int lines) {
        this.lines = Math.min(THREE_LINES, Math.max(ONE_LINE, lines));
        pseudoClassStateChanged(
                javafx.css.PseudoClass.getPseudoClass("two-lines"), this.lines >= TWO_LINES);
        pseudoClassStateChanged(
                javafx.css.PseudoClass.getPseudoClass("three-lines"), this.lines == THREE_LINES);
        applyHeight();
    }

    private final ObjectProperty<Node> leading = new SimpleObjectProperty<>(this, "leading");
    private final ObjectProperty<Node> trailing = new SimpleObjectProperty<>(this, "trailing");

    public ObjectProperty<Node> leadingProperty() {
        return leading;
    }

    public Node getLeading() {
        return leading.get();
    }

    public void setLeading(Node leading) {
        this.leading.set(leading);
        if (leading == null) {
            leadingBox.getChildren().clear();
        } else {
            leadingBox.getChildren().setAll(leading);
        }
        leadingBox.setManaged(leading != null);
    }

    public ObjectProperty<Node> trailingProperty() {
        return trailing;
    }

    public Node getTrailing() {
        return trailing.get();
    }

    public void setTrailing(Node trailing) {
        this.trailing.set(trailing);
        if (trailing == null) {
            trailingBox.getChildren().clear();
        } else {
            trailingBox.getChildren().setAll(trailing);
        }
        trailingBox.setManaged(trailing != null);
    }
}
