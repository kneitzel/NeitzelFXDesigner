package de.neitzel.fxdesigner.kit;

import javafx.beans.property.*;
import javafx.scene.control.Label;
import javafx.scene.image.*;
import javafx.scene.layout.Region;

/** Host-owned pixels only; never loads an application control into the host runtime. */
public final class SnapshotRegion extends Region {
  private final StringProperty caption = new SimpleStringProperty(this, "caption", "");
  private final ObjectProperty<javafx.geometry.Pos> alignment =
      new SimpleObjectProperty<>(this, "alignment", javafx.geometry.Pos.TOP_LEFT);

  public javafx.geometry.Pos getAlignment() {
    return alignment.get();
  }

  public void setAlignment(javafx.geometry.Pos value) {
    alignment.set(value);
  }

  public ObjectProperty<javafx.geometry.Pos> alignmentProperty() {
    return alignment;
  }

  private final ImageView pixels = new ImageView();
  private final Label status = new Label("Render preview");

  public SnapshotRegion() {
    getChildren().addAll(pixels, status);
    pixels.setMouseTransparent(true);
    status.setMouseTransparent(true);
    setStyle("-fx-background-color:#edf3f8;-fx-border-color:#6b879c");
  }

  public String getCaption() {
    return caption.get();
  }

  public void setCaption(String value) {
    caption.set(value);
  }

  public StringProperty captionProperty() {
    return caption;
  }

  public void show(Image image, String message) {
    pixels.setImage(image);
    status.setText(message);
    requestLayout();
  }

  public Image image() {
    return pixels.getImage();
  }

  public String statusText() {
    return status.getText();
  }

  public void updating() {
    status.setText("Updating…");
  }

  protected void layoutChildren() {
    pixels.setFitWidth(getWidth());
    pixels.setFitHeight(getHeight());
    status.resizeRelocate(4, Math.max(0, getHeight() - 24), Math.max(0, getWidth() - 8), 24);
  }

  protected double computePrefWidth(double height) {
    return 300;
  }

  protected double computePrefHeight(double width) {
    return 220;
  }
}
