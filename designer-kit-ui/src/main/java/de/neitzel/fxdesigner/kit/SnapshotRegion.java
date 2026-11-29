package de.neitzel.fxdesigner.kit;

import javafx.beans.property.*;
import javafx.scene.control.Label;
import javafx.scene.image.*;
import javafx.scene.layout.Region;

/** Host-owned pixels only; never loads an application control into the host runtime. */
public final class SnapshotRegion extends Region {
  /** Observable caption exposed to JavaFX bindings. */
  private final StringProperty componentCaption = new SimpleStringProperty(this, "caption", "");
  /** Observable positioning of target pixels within the host region. */
  private final ObjectProperty<javafx.geometry.Pos> contentAlignment =
      new SimpleObjectProperty<>(this, "alignment", javafx.geometry.Pos.TOP_LEFT);

  /**
   * Returns current value of the alignment property.
   *
   * @return current value of the alignment property
   */
  public javafx.geometry.Pos getAlignment() {
    return contentAlignment.get();
  }

  /**
   * Updates the alignment.
   *
   * @param value new alignment value
   */
  public void setAlignment(javafx.geometry.Pos value) {
    contentAlignment.set(value);
  }

  /**
   * Exposes the observable alignment property for JavaFX bindings.
   *
   * @return alignment
   */
  public ObjectProperty<javafx.geometry.Pos> alignmentProperty() {
    return contentAlignment;
  }

  /** Layout measurements captured for the rendered target. */
  private de.neitzel.fxdesigner.protocol.LayoutMetrics metrics;

  /**
   * Applies the sizing measurements supplied by the target.
   *
   * @param value value supplied to the operation
   * @return whether the measurements condition holds
   */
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

  /** {@inheritDoc} */
  @Override
  public javafx.geometry.Orientation getContentBias() {
    return metrics == null || metrics.bias().equals("NONE")
        ? null
        : javafx.geometry.Orientation.valueOf(metrics.bias());
  }

  /** {@inheritDoc} */
  @Override
  public double getBaselineOffset() {
    return metrics == null ? super.getBaselineOffset() : metrics.baseline();
  }

  /**
   * Computes the minimum width using target measurements.
   *
   * @param height vertical extent in logical pixels
   * @return measurement produced by the snapshot region operation
   */
  protected double computeMinWidth(double height) {
    return metrics == null ? 0 : metrics.minWidth();
  }

  /**
   * Computes the minimum height using target measurements.
   *
   * @param width horizontal extent in logical pixels
   * @return measurement produced by the snapshot region operation
   */
  protected double computeMinHeight(double width) {
    return metrics == null ? 0 : metrics.minHeight();
  }

  /**
   * Computes the maximum width using target measurements.
   *
   * @param height vertical extent in logical pixels
   * @return measurement produced by the snapshot region operation
   */
  protected double computeMaxWidth(double height) {
    return metrics == null ? Double.MAX_VALUE : metrics.maxWidth();
  }

  /**
   * Computes the maximum height using target measurements.
   *
   * @param width horizontal extent in logical pixels
   * @return measurement produced by the snapshot region operation
   */
  protected double computeMaxHeight(double width) {
    return metrics == null ? Double.MAX_VALUE : metrics.maxHeight();
  }

  /** Displays the failure reported by target rendering. */
  public void failed() {
    status.setText("Preview failed — retained image is stale; Retry with Render drafts");
  }

  /** Captured image data from the preview. */
  private final ImageView pixels = new ImageView();
  /** Label for current outcome or availability classification ({@code Render preview}). */
  private final Label status = new Label("Render preview");

  /** Creates snapshot region. */
  public SnapshotRegion() {
    getChildren().addAll(pixels, status);
    pixels.setMouseTransparent(true);
    status.setMouseTransparent(true);
    setStyle("-fx-background-color:#edf3f8;-fx-border-color:#6b879c");
  }

  /**
   * Returns current value of the caption property.
   *
   * @return current value of the caption property
   */
  public String getCaption() {
    return componentCaption.get();
  }

  /**
   * Updates the caption.
   *
   * @param value new caption value
   */
  public void setCaption(String value) {
    componentCaption.set(value);
  }

  /**
   * Exposes the observable caption property for JavaFX bindings.
   *
   * @return caption
   */
  public StringProperty captionProperty() {
    return componentCaption;
  }

  /**
   * Displays target-rendered pixels in the host scene.
   *
   * @param image target preview pixels or image supplied for display
   * @param message message delivered to the caller
   */
  public void show(Image image, String message) {
    pixels.setImage(image);
    status.setText(message);
    requestLayout();
  }

  /**
   * Returns the image presented by this host-owned region.
   *
   * @return target preview pixels or image supplied for display
   */
  public Image image() {
    return pixels.getImage();
  }

  /**
   * Returns the status message associated with the preview.
   *
   * @return message currently displayed with the preview image
   */
  public String statusText() {
    return status.getText();
  }

  /** Sets the status while a replacement preview is pending. */
  public void updating() {
    status.setText("Updating…");
  }

  /** Positions the child nodes within the available bounds. */
  protected void layoutChildren() {
    pixels.setFitWidth(getWidth());
    pixels.setFitHeight(getHeight());
    status.resizeRelocate(4, Math.max(0, getHeight() - 24), Math.max(0, getWidth() - 8), 24);
  }

  /**
   * Computes the preferred width using target measurements.
   *
   * @param height vertical extent in logical pixels
   * @return measurement produced by the snapshot region operation
   */
  protected double computePrefWidth(double height) {
    return metrics == null ? 300 : metrics.prefWidth();
  }

  /**
   * Computes the preferred height using target measurements.
   *
   * @param width horizontal extent in logical pixels
   * @return measurement produced by the snapshot region operation
   */
  protected double computePrefHeight(double width) {
    return metrics == null ? 220 : metrics.prefHeight();
  }
}
