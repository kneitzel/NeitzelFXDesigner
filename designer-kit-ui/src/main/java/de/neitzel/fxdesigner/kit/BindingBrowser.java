package de.neitzel.fxdesigner.kit;

import de.neitzel.fxdesigner.protocol.BindingMetadata;
import java.util.function.*;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.scene.control.*;
import javafx.scene.layout.*;

/** Shared target discovery with explicit handoff to the binding editor. */
final class BindingBrowser extends VBox {
  final ComboBox<BindingMetadata.Attribute> paths = new ComboBox<>();
  final ComboBox<String> directions = new ComboBox<>();
  final TableView<BindingMetadata.Target> targets = new TableView<>();
  final ListView<BindingMetadata.Computed> methods = new ListView<>();
  final Label status = new Label("Build and Refresh, then discover binding targets.");
  private boolean updating;

  BindingBrowser(
      BiConsumer<String, String> discover, Consumer<DirectBindingDocument.Values> create) {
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
                new DirectBindingDocument.Values(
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

  private String path() {
    return paths.getValue() == null ? "" : paths.getValue().path();
  }

  private void column(String name, Function<BindingMetadata.Target, String> value, int width) {
    var c = new TableColumn<BindingMetadata.Target, String>(name);
    c.setCellValueFactory(v -> new ReadOnlyStringWrapper(value.apply(v.getValue())));
    c.setPrefWidth(width);
    targets.getColumns().add(c);
  }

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
