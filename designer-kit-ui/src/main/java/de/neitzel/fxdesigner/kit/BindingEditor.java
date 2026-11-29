package de.neitzel.fxdesigner.kit;

import de.neitzel.fxdesigner.protocol.BindingMetadata;
import java.util.function.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;

/** View-wide declarations and an explicit, revision-bound edit form shared by both hosts. */
final class BindingEditor extends VBox {
  /**
   * Intent for binding editor carrying kind, source and index.
   *
   * @param kind category used to interpret the remaining data
   * @param source FXML source containing the declaration
   * @param index zero-based position in the selection
   * @param values values forming the operation's input
   * @param remove whether remove applies
   * @param replace whether replace applies
   */
  record Intent(
      BindingDocument.Kind kind,
      String source,
      Integer index,
      BindingDocument.Values values,
      boolean remove,
      boolean replace) {}

  /** List view used to display bindings. */
  private final ListView<BindingDocument.Entry> bindings = new ListView<>();
  /** Text field for control referenced by the declaration ({@code control}). */
  /** Text field for property addressed on the selected object ({@code property}). */
  /** Text field for location or property path to resolve ({@code path}). */
  /** Text field for converter applied between model and control types ({@code converter}). */
  /** Text field for method referenced by the declaration ({@code method}). */
  /** Text field for designer surface used by the operation ({@code pane}). */
  /** Text field for application component used in the view ({@code component}). */
  /** Text field for collection bound to the repeated content ({@code collection}). */
  private final TextField control = field("control"),
      property = field("property"),
      path = field("path"),
      converter = field("converter"),
      method = field("method"),
      pane = field("pane"),
      component = field("component"),
      collection = field("collection");
  /** Combo box used to edit repeat collections. */
  /** Combo box used to edit repeat components. */
  /** Combo box used to edit repeat panes. */
  private final ComboBox<BindingMetadata.RepeatOption> repeatCollections = new ComboBox<>(),
      repeatComponents = new ComboBox<>(),
      repeatPanes = new ComboBox<>();
  /** Combo box used to edit methods. */
  private final ComboBox<BindingMetadata.Computed> methods = new ComboBox<>();
  /** Category used to interpret the remaining data. */
  private final BindingDocument.Kind kind;
  /** Combo box used to edit converters. */
  private final ComboBox<BindingMetadata.Converter> converters = new ComboBox<>();
  /** Button for inspect ({@code Find Converters / Validate}). */
  private final Button inspect = new Button("Find Converters / Validate");
  /** Combo box used to edit command paths. */
  /** Combo box used to edit command targets. */
  private final ComboBox<String> commandPaths = new ComboBox<>(), commandTargets = new ComboBox<>();
  /** Combo box used to edit direction. */
  private final ComboBox<String> direction = new ComboBox<>();
  /** Check box for replace ({@code Replace conflicting bindings}). */
  private final CheckBox replace = new CheckBox("Replace conflicting bindings");
  /**
   * Label for current outcome or availability classification ({@code Open a valid FXML document to edit bindings.}).
   */
  private final Label status = new Label("Open a valid FXML document to edit bindings.");
  /** Button for fresh ({@code New binding}). */
  /** Button for callback that commits an accepted change ({@code Apply binding}). */
  /** Button for remove ({@code Remove binding}). */
  private final Button fresh = new Button("New binding"),
      apply = new Button("Apply binding"),
      remove = new Button("Remove binding");
  /** Input source for the operation. */
  private String source = "";
  /** Entry or state selected by the caller. */
  private Integer selected;
  /** Whether loading applies. */
  /** Whether whether a value can be written through the declared property. */
  /** Currently active operation owned by the coordinator. */
  /** Whether following canvas applies. */
  /** Whether updating choices applies. */
  private boolean loading, writable, active, followingCanvas, updatingChoices;
  /** Callback used to open a source location. */
  private final Consumer<String> navigate;

  /**
   * Initializes binding editor with kind and navigate.
   *
   * @param kind category used to interpret the remaining data
   * @param edit change to submit to the source owner
   * @param navigate callback used to open a source location
   * @param discover callback requesting fresh target metadata
   */
  BindingEditor(
      BindingDocument.Kind kind,
      Consumer<Intent> edit,
      Consumer<String> navigate,
      Consumer<BindingDocument.Values> discover) {
    this.kind = kind;
    boolean computed = kind == BindingDocument.Kind.COMPUTED;
    boolean repeat = kind == BindingDocument.Kind.REPEAT;
    boolean command = kind == BindingDocument.Kind.COMMAND;
    String prefix = command ? "command-" : repeat ? "repeat-" : computed ? "computed-" : "direct-";
    this.navigate = navigate;
    for (var field :
        java.util.List.of(control, property, path, converter, method, pane, component, collection))
      field.setId(prefix + field.getId());
    methods.setId("computed-sources");
    methods.setPrefWidth(680);
    methods.setOnAction(
        e -> {
          var m = methods.getValue();
          if (m != null) method.setText(m.method());
        });
    if (computed) {
      inspect.setText("Find methods / Validate");
      fresh.setText("New Computed binding");
      apply.setText("Apply Computed binding");
      remove.setText("Remove Computed binding");
    }
    if (command) {
      inspect.setText("Discover / Validate Commands");
      fresh.setText("New Command binding");
      apply.setText("Apply Command binding");
      remove.setText("Remove Command binding");
      commandPaths.setOnAction(
          e -> {
            if (commandPaths.getValue() != null) path.setText(commandPaths.getValue());
          });
      commandTargets.setOnAction(
          e -> {
            if (commandTargets.getValue() != null) control.setText(commandTargets.getValue());
          });
    }
    if (repeat) {
      inspect.setText("Discover / Validate Repeat");
      fresh.setText("New Repeat binding");
      apply.setText("Apply Repeat binding");
      remove.setText("Remove Repeat binding");
    }
    setSpacing(5);
    converters.setId("direct-converters");
    converters.setPrefWidth(680);
    inspect.setOnAction(e -> discover.accept(values()));
    converters.setOnAction(
        e -> {
          var c = converters.getValue();
          if (c != null) converter.setText(c.name());
        });
    for (var field : java.util.List.of(control, property, path))
      field.textProperty().addListener((o, a, b) -> converters.getItems().clear());
    direction.valueProperty().addListener((o, a, b) -> converters.getItems().clear());
    bindings.setId(prefix + "bindings");
    bindings.setPrefHeight(100);
    direction.setId("direct-direction");
    direction.getItems().setAll("view", "model", "both");
    direction.setValue("both");
    replace.setId(prefix + "replace");
    status.setId(prefix + "status");
    status.setWrapText(true);
    fresh.setOnAction(
        e ->
            newBinding(
                repeat
                    ? BindingDocument.Values.repeat("", "", "")
                    : computed
                        ? BindingDocument.Values.computed("", "", "")
                        : new BindingDocument.Values("", "", "", "both", "")));
    apply.setOnAction(
        e ->
            edit.accept(new Intent(kind, source, selected, values(), false, replace.isSelected())));
    remove.setOnAction(e -> edit.accept(new Intent(kind, source, selected, values(), true, false)));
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
              if (!followingCanvas) navigate.accept(b.values().target());
              if (!b.editable())
                status.setText(
                    "Nested property elements are preserved. Edit this declaration in Source, or"
                        + " remove it explicitly.");
            });
    var grid = new GridPane();
    grid.setHgap(8);
    grid.setVgap(4);
    if (kind == BindingDocument.Kind.DIRECT)
      grid.addRow(
          0,
          new Label("Control (fx:id)"),
          control,
          new Label("Property"),
          property,
          new Label("Direction"),
          direction);
    if (kind == BindingDocument.Kind.DIRECT)
      grid.addRow(1, new Label("Model path"), path, new Label("Converter (optional)"), converter);
    else if (computed) {
      grid.addRow(0, new Label("Control (fx:id)"), control, new Label("Property"), property);
      grid.addRow(1, new Label("Controller method"), method);
      for (var field : java.util.List.of(control, property))
        field.textProperty().addListener((o, a, b) -> methods.getItems().clear());
    }
    if (command) {
      grid.addRow(0, new Label("Control (fx:id)"), control, commandTargets);
      grid.addRow(1, new Label("Command path"), path, commandPaths);
    }
    if (repeat) {
      repeatCollections.setId("repeat-collections");
      repeatComponents.setId("repeat-components");
      repeatPanes.setId("repeat-panes");
      repeatCollections.setPrefWidth(420);
      repeatComponents.setPrefWidth(680);
      repeatPanes.setPrefWidth(420);
      repeatCollections.setOnAction(
          e -> {
            var v = repeatCollections.getValue();
            if (v != null && !updatingChoices) {
              collection.setText(v.name());
              discover.accept(values());
            }
          });
      repeatComponents.setOnAction(
          e -> {
            var v = repeatComponents.getValue();
            if (v != null && !updatingChoices) component.setText(v.name());
          });
      repeatPanes.setOnAction(
          e -> {
            var v = repeatPanes.getValue();
            if (v != null && !updatingChoices) pane.setText(v.name());
          });
      collection.textProperty().addListener((o, a, b) -> repeatComponents.getItems().clear());
      grid.addRow(0, new Label("Pane (fx:id)"), pane, repeatPanes);
      grid.addRow(1, new Label("Collection path"), collection, repeatCollections);
      grid.addRow(2, new Label("Component class"), component, repeatComponents);
    }
    getChildren()
        .addAll(
            bindings,
            grid,
            repeat || command
                ? new HBox(8, inspect)
                : new HBox(8, inspect, computed ? methods : converters),
            new HBox(8, fresh, apply, remove, replace),
            status);
    buttons();
  }

  /**
   * Creates a named text field used to enter a binding attribute.
   *
   * @param name name used for lookup or display
   * @return field selected for the current inspection
   */
  private static TextField field(String name) {
    var f = new TextField();
    f.setId(name);
    f.setPrefColumnCount(14);
    return f;
  }

  /**
   * Collects the binding values entered in the form.
   *
   * @return values forming the operation's input
   */
  private BindingDocument.Values values() {
    if (kind == BindingDocument.Kind.REPEAT)
      return BindingDocument.Values.repeat(
          pane.getText().trim(), component.getText().trim(), collection.getText().trim());
    if (kind == BindingDocument.Kind.COMPUTED)
      return BindingDocument.Values.computed(
          control.getText().trim(), property.getText().trim(), method.getText().trim());
    return new BindingDocument.Values(
        control.getText().trim(),
        property.getText().trim(),
        path.getText().trim(),
        direction.getValue(),
        converter.getText().trim());
  }

  /**
   * Copies the selected declaration into the editable form.
   *
   * @param v values entered for the source-backed binding declaration
   */
  private void fill(BindingDocument.Values v) {
    control.setText(v.control());
    property.setText(v.property());
    path.setText(v.path());
    direction.setValue(kind == BindingDocument.Kind.COMMAND ? "view" : v.direction());
    converter.setText(v.converter());
    method.setText(v.method());
    pane.setText(v.pane());
    component.setText(v.component());
    collection.setText(v.collection());
  }

  /**
   * Starts editing the selected control property.
   *
   * @param v values entered for the source-backed binding declaration
   */
  void editProperty(BindingDocument.Values v) {
    var existing =
        bindings.getItems().stream()
            .filter(
                e ->
                    e.values().control().equals(v.control())
                        && e.values().property().equals(v.property()))
            .findFirst();
    if (existing.isPresent()) bindings.getSelectionModel().select(existing.get());
    else newBinding(v);
  }

  /**
   * Starts a form for a binding with no existing source declaration.
   *
   * @param v values entered for the source-backed binding declaration
   */
  void newBinding(BindingDocument.Values v) {
    loading = true;
    bindings.getSelectionModel().clearSelection();
    loading = false;
    selected = null;
    active = true;
    fill(v);
    replace.setSelected(false);
    buttons();
  }

  /** Arranges action buttons for the binding form. */
  private void buttons() {
    fresh.setDisable(!writable);
    apply.setDisable(!writable || !active);
    remove.setDisable(!writable || selected == null);
  }

  /**
   * Refreshes the binding form from the current FXML source.
   *
   * @param text text to read or replace
   * @param editable whether the source permits edits
   */
  void load(String text, boolean editable) {
    if (source.equals(text) && writable == editable) return;
    converters.getItems().clear();
    methods.getItems().clear();
    repeatCollections.getItems().clear();
    repeatComponents.getItems().clear();
    repeatPanes.getItems().clear();
    source = text;
    writable = editable;
    loading = true;
    selected = null;
    active = false;
    try {
      var doc = new BindingDocument(text, kind);
      bindings.getItems().setAll(doc.entries);
      bindings.getSelectionModel().clearSelection();
      status.setText(
          doc.errors().isEmpty()
              ? "Select a "
                  + kind.element()
                  + " or create a new binding. Validate to check this draft."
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

  /**
   * Selects the control identified in the source.
   *
   * @param id identifier used to locate the requested entry
   */
  void selectControl(String id) {
    if (loading || id == null) return;
    var selected = bindings.getSelectionModel().getSelectedItem();
    if (selected != null && selected.values().target().equals(id)) return;
    bindings.getItems().stream()
        .filter(e -> e.values().target().equals(id))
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

  /**
   * Applies discovery results to the available binding choices.
   *
   * @param metadata metadata obtained without constructing application objects
   * @param requested value or operation requested by the caller
   * @param provenance source of the evidence shown for the declaration
   */
  void metadata(BindingMetadata metadata, BindingDocument.Values requested, String provenance) {
    status.setText(
        provenance
            + " · ViewModel: "
            + metadata.viewModel()
            + " · Controller: "
            + metadata.controller()
            + "\n"
            + (metadata.problems().isEmpty()
                ? "No detected binding errors."
                : metadata.problems().stream()
                    .map(
                        p ->
                            p.severity()
                                + " "
                                + p.control()
                                + "."
                                + p.property()
                                + ": "
                                + p.message())
                    .collect(java.util.stream.Collectors.joining("\n"))));
    if (kind == BindingDocument.Kind.REPEAT) {
      try {
        var errors = new BindingDocument(source, kind).errors();
        if (!errors.isEmpty()) status.setText(status.getText() + "\n" + String.join("\n", errors));
      } catch (Exception error) {
        status.setText("Validation unavailable: " + error.getMessage());
      }
      status.setText(
          status.getText()
              + "\n"
              + "Compatibility uses declarations; construction and runtime values remain preview"
              + " checks.");
      if (requested != null && values().equals(requested)) {
        updatingChoices = true;
        try {
          repeatCollections.getItems().setAll(metadata.collections());
          repeatComponents.getItems().setAll(metadata.components());
          repeatPanes.getItems().setAll(metadata.panes());
        } finally {
          updatingChoices = false;
        }
      }
      return;
    }
    if (kind == BindingDocument.Kind.COMMAND) {
      commandPaths.getItems().setAll(metadata.commandPaths());
      commandTargets.getItems().setAll(metadata.commandTargets());
      return;
    }
    if (requested == null || !values().equals(requested)) return;
    if (kind == BindingDocument.Kind.COMPUTED) {
      methods.getItems().setAll(metadata.computed());
      return;
    }
    converters.getItems().setAll(metadata.converters());
    var matches =
        metadata.converters().stream().filter(c -> c.status().equals("COMPATIBLE")).toList();
    if (converter.getText().isBlank() && matches.size() == 1) {
      converters.setValue(matches.getFirst());
      status.setText(
          status.getText() + "\nUnique compatible Converter proposed; review and Apply binding.");
    }
  }

  /** Drops cached discovery results for the previous source or build. */
  void invalidateDiscovery() {
    commandPaths.getItems().clear();
    commandTargets.getItems().clear();
    updatingChoices = true;
    try {
      repeatCollections.getItems().clear();
      repeatComponents.getItems().clear();
      repeatPanes.getItems().clear();
    } finally {
      updatingChoices = false;
    }
  }

  /**
   * Displays a binding edit failure in the inspector.
   *
   * @param message message delivered to the caller
   */
  void error(String message) {
    status.setText(message);
  }
}
