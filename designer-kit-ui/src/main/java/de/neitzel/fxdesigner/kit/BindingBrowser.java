package de.neitzel.fxdesigner.kit;

import de.neitzel.fxdesigner.protocol.BindingMetadata;
import java.util.function.*;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.scene.control.*;
import javafx.scene.layout.*;

/** Shared target discovery with explicit handoff to the binding editor. */
final class BindingBrowser extends VBox {
  /** Combo box used to edit paths. */
  final ComboBox<BindingMetadata.Attribute> paths = new ComboBox<>();
  /** Combo box used to edit directions. */
  final ComboBox<String> directions = new ComboBox<>();
  /** Table view used to select targets. */
  final TableView<BindingMetadata.Target> targets = new TableView<>();
  /** List view used to display methods. */
  final ListView<BindingMetadata.Computed> methods = new ListView<>();
  /**
   * Label for current outcome or availability classification ({@code Build and Refresh, then discover binding targets.}).
   */
  final Label status = new Label("Build and Refresh, then discover binding targets.");
  /** Whether updating applies. */
  private boolean updating;

  /**
   * Creates binding browser from discover and create.
   *
   * @param discover callback requesting fresh target metadata
   * @param create callback used to create the selected resource
   */
  BindingBrowser(BiConsumer<String, String> discover, Consumer<BindingDocument.Values> create) {
    setSpacing(5);
    paths.setId("binding-path");
    directions.setId("binding-direction");
    targets.setId("binding-targets");
    status.setId("binding-status");
    methods.setId("computed-methods");
    methods.setPrefHeight(100);
    paths.setPrefWidth(320);
    directions.getItems().setAll("view", "model", "both");
    directions.setValue("both");
    Button refresh = new Button("Discover bindings");
    refresh.setOnAction(e -> discover.accept(path(), directions.getValue()));
    Button use = new Button("Use selected target");
    use.setDisable(true);
    targets
        .getSelectionModel()
        .selectedItemProperty()
        .addListener((o, a, b) -> use.setDisable(b == null));
    use.setOnAction(
        e -> {
          var target = targets.getSelectionModel().getSelectedItem();
          if (target != null)
            create.accept(
                new BindingDocument.Values(
                    target.control(), target.property(), path(), directions.getValue(), ""));
        });
    paths.setOnAction(
        e -> {
          if (!updating) discover.accept(path(), directions.getValue());
        });
    directions.setOnAction(
        e -> {
          if (!updating && !paths.getItems().isEmpty())
            discover.accept(path(), directions.getValue());
        });
    column("Control", BindingMetadata.Target::control, 110);
    column("Property", BindingMetadata.Target::property, 120);
    column("Type", BindingMetadata.Target::type, 180);
    column("Compatibility", BindingMetadata.Target::status, 160);
    column("Explanation", BindingMetadata.Target::reason, 420);
    targets.setPrefHeight(160);
    status.setWrapText(true);
    getChildren()
        .addAll(
            new HBox(
                8, refresh, new Label("Model path"), paths, new Label("Direction"), directions),
            status,
            targets,
            use,
            new Label("Computed sources (public Controller methods)"),
            methods);
  }

  /**
   * Reads the property path selected in the discovery browser.
   *
   * @return path resolved for the selected declaration
   */
  private String path() {
    return paths.getValue() == null ? "" : paths.getValue().path();
  }

  /**
   * Creates a discovery table column with the supplied value extractor.
   *
   * @param name name used for lookup or display
   * @param value value supplied to the operation
   * @param width horizontal extent in logical pixels
   */
  private void column(String name, Function<BindingMetadata.Target, String> value, int width) {
    var c = new TableColumn<BindingMetadata.Target, String>(name);
    c.setCellValueFactory(v -> new ReadOnlyStringWrapper(value.apply(v.getValue())));
    c.setPrefWidth(width);
    targets.getColumns().add(c);
  }

  /**
   * Clears discovery choices associated with the previous source.
   *
   * @param message message delivered to the caller
   */
  void invalidate(String message) {
    updating = true;
    try {
      paths.getItems().clear();
      paths.setValue(null);
      targets.getItems().clear();
      methods.getItems().clear();
      status.setText(message);
    } finally {
      updating = false;
    }
  }

  /**
   * Presents the discovered paths and targets for the current context.
   *
   * @param metadata metadata obtained without constructing application objects
   * @param provenance source of the evidence shown for the declaration
   */
  void show(BindingMetadata metadata, String provenance) {
    updating = true;
    try {
      paths.getItems().setAll(metadata.attributes());
      paths.setValue(
          metadata.attributes().stream()
              .filter(a -> a.path().equals(metadata.path()))
              .findFirst()
              .orElse(null));
      directions.setValue(metadata.direction());
      targets.getItems().setAll(metadata.targets());
      methods.getItems().setAll(metadata.computed());
      status.setText(
          "Model: "
              + metadata.model()
              + " · ViewModel: "
              + metadata.viewModel()
              + " · Controller: "
              + metadata.controller()
              + " · "
              + provenance
              + "\n"
              + String.join("\n", metadata.diagnostics()));
    } finally {
      updating = false;
    }
  }
}
