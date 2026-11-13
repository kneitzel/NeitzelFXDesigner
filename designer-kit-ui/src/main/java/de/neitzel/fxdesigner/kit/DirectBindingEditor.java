package de.neitzel.fxdesigner.kit;

import java.util.function.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;

/** View-wide declarations and an explicit, revision-bound edit form shared by both hosts. */
final class DirectBindingEditor extends VBox {
  record Intent(
      String source,
      Integer index,
      DirectBindingDocument.Values values,
      boolean remove,
      boolean replace) {}

  private final ListView<DirectBindingDocument.Entry> bindings = new ListView<>();
  private final TextField control = field("control"),
      property = field("property"),
      path = field("path"),
      converter = field("converter");
  private final ComboBox<String> direction = new ComboBox<>();
  private final CheckBox replace = new CheckBox("Replace conflicting bindings");
  private final Label status = new Label("Open a valid FXML document to edit bindings.");
  private final Button fresh = new Button("New binding"),
      apply = new Button("Apply binding"),
      remove = new Button("Remove binding");
  private String source = "";
  private Integer selected;
  private boolean loading, writable, active, followingCanvas;
  private final Consumer<String> navigate;

  DirectBindingEditor(Consumer<Intent> edit, Consumer<String> navigate) {
    this.navigate = navigate;
    setSpacing(5);
    bindings.setId("direct-bindings");
    bindings.setPrefHeight(100);
    direction.setId("direct-direction");
    direction.getItems().setAll("view", "model", "both");
    direction.setValue("both");
    replace.setId("direct-replace");
    status.setId("direct-status");
    status.setWrapText(true);
    fresh.setOnAction(e -> newBinding(new DirectBindingDocument.Values("", "", "", "both", "")));
    apply.setOnAction(
        e -> edit.accept(new Intent(source, selected, values(), false, replace.isSelected())));
    remove.setOnAction(e -> edit.accept(new Intent(source, selected, values(), true, false)));
    bindings
        .getSelectionModel()
        .selectedItemProperty()
        .addListener(
            (o, a, b) -> {
              if (loading || b == null) return;
              selected = b.index();
              active = b.editable();
              fill(b.values());
              replace.setSelected(false);
              buttons();
              if (!followingCanvas) navigate.accept(b.values().control());
              if (!b.editable())
                status.setText(
                    "Nested property elements are preserved. Edit this declaration in Source, or"
                        + " remove it explicitly.");
            });
    var grid = new GridPane();
    grid.setHgap(8);
    grid.setVgap(4);
    grid.addRow(
        0,
        new Label("Control (fx:id)"),
        control,
        new Label("Property"),
        property,
        new Label("Direction"),
        direction);
    grid.addRow(1, new Label("Model path"), path, new Label("Converter (optional)"), converter);
    getChildren().addAll(bindings, grid, new HBox(8, fresh, apply, remove, replace), status);
    buttons();
  }

  private static TextField field(String name) {
    var f = new TextField();
    f.setId("direct-" + name);
    f.setPrefColumnCount(14);
    return f;
  }

  private DirectBindingDocument.Values values() {
    return new DirectBindingDocument.Values(
        control.getText().trim(),
        property.getText().trim(),
        path.getText().trim(),
        direction.getValue(),
        converter.getText().trim());
  }

  private void fill(DirectBindingDocument.Values v) {
    control.setText(v.control());
    property.setText(v.property());
    path.setText(v.path());
    direction.setValue(v.direction());
    converter.setText(v.converter());
  }

  void newBinding(DirectBindingDocument.Values v) {
    loading = true;
    bindings.getSelectionModel().clearSelection();
    loading = false;
    selected = null;
    active = true;
    fill(v);
    replace.setSelected(false);
    buttons();
  }

  private void buttons() {
    fresh.setDisable(!writable);
    apply.setDisable(!writable || !active);
    remove.setDisable(!writable || selected == null);
  }

  void load(String text, boolean editable) {
    if (source.equals(text) && writable == editable) return;
    source = text;
    writable = editable;
    loading = true;
    selected = null;
    active = false;
    try {
      var doc = new DirectBindingDocument(text);
      bindings.getItems().setAll(doc.entries);
      bindings.getSelectionModel().clearSelection();
      status.setText(
          doc.errors().isEmpty()
              ? "Select a DirectBinding or choose New binding. Converter types are not yet"
                  + " verified."
              : String.join("\n", doc.errors()));
    } catch (Exception error) {
      bindings.getItems().clear();
      writable = false;
      status.setText("Binding editing unavailable: " + error.getMessage());
    } finally {
      loading = false;
      buttons();
    }
  }

  void selectControl(String id) {
    if (loading || id == null) return;
    var selected = bindings.getSelectionModel().getSelectedItem();
    if (selected != null && selected.values().control().equals(id)) return;
    bindings.getItems().stream()
        .filter(e -> e.values().control().equals(id))
        .findFirst()
        .ifPresent(
            e -> {
              followingCanvas = true;
              try {
                bindings.getSelectionModel().select(e);
              } finally {
                followingCanvas = false;
              }
            });
  }

  void error(String message) {
    status.setText(message);
  }
}
