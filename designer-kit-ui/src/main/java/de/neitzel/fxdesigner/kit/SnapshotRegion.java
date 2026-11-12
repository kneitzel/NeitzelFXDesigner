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

  private de.neitzel.fxdesigner.protocol.LayoutMetrics metrics;

  public boolean measurements(de.neitzel.fxdesigner.protocol.LayoutMetrics value) {
    boolean changed =
        metrics == null
            || Math.abs(metrics.prefWidth() - value.prefWidth()) > .5
            || Math.abs(metrics.prefHeight() - value.prefHeight()) > .5
            || Math.abs(metrics.minWidth() - value.minWidth()) > .5
            || Math.abs(metrics.minHeight() - value.minHeight()) > .5
            || Math.abs(metrics.maxWidth() - value.maxWidth()) > .5
            || Math.abs(metrics.maxHeight() - value.maxHeight()) > .5
            || Math.abs(metrics.baseline() - value.baseline()) > .5
            || !metrics.bias().equals(value.bias());
    metrics = value;
    if (changed) requestLayout();
    return changed;
  }

  @Override
  public javafx.geometry.Orientation getContentBias() {
    return metrics == null || metrics.bias().equals("NONE")
        ? null
        : javafx.geometry.Orientation.valueOf(metrics.bias());
  }

  @Override
  public double getBaselineOffset() {
    return metrics == null ? super.getBaselineOffset() : metrics.baseline();
  }

  protected double computeMinWidth(double height) {
    return metrics == null ? 0 : metrics.minWidth();
  }

  protected double computeMinHeight(double width) {
    return metrics == null ? 0 : metrics.minHeight();
  }

  protected double computeMaxWidth(double height) {
    return metrics == null ? Double.MAX_VALUE : metrics.maxWidth();
  }

  protected double computeMaxHeight(double width) {
    return metrics == null ? Double.MAX_VALUE : metrics.maxHeight();
  }

  public void failed() {
    status.setText("Preview failed — retained image is stale; Retry with Render drafts");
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
    return metrics == null ? 300 : metrics.prefWidth();
  }

  protected double computePrefHeight(double width) {
    return metrics == null ? 220 : metrics.prefHeight();
  }
}
