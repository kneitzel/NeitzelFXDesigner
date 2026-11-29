package de.neitzel.fxdesigner.kit;

import de.neitzel.fxdesigner.contracts.DocumentSnapshot;
import de.neitzel.fxdesigner.generation.ViewGeneration;
import de.neitzel.fxdesigner.generation.ViewGeneration.*;
import de.neitzel.fxdesigner.generation.ViewGeneration.Control;
import de.neitzel.fxdesigner.host.*;
import de.neitzel.fxdesigner.protocol.BindingMetadata;
import de.neitzel.fxdesigner.workflow.*;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.layout.*;

/** One review workflow shared by both hosts; application types stay in target workers. */
public final class ViewGenerationPane extends VBox implements AutoCloseable {
  /** Adapter providing document, navigation and diagnostic services. */
  private final HostServices host;
  /** Location or declaration from which the value was obtained. */
  private final Path origin;
  /** Coordinates builds, target discovery and preview requests for this editor. */
  private final DesignerWorkflow workflow;
  /** Text field for application model exposed to the view ({@code generate-model}). */
  /** Text field for controller associated with the view ({@code generate-controller}). */
  /** Text field for location receiving the moved or copied content ({@code generate-file}). */
  /** Text field for label shown to the user ({@code generate-label}). */
  private final TextField model = text("generate-model", "Fully qualified Model"),
      controller = text("generate-controller", "Optional existing Controller"),
      destination = text("generate-file", "New sibling filename.fxml"),
      label = text("generate-label", "Label");
  /** List view used to display fields. */
  private final ListView<Field> fields = new ListView<>();
  /** Check box for include ({@code Include Attribute}). */
  private final CheckBox include = new CheckBox("Include Attribute");
  /** Combo box used to edit control. */
  private final ComboBox<Control> control = new ComboBox<>();
  /** Combo box used to edit direction. */
  /** Combo box used to edit component. */
  /** Combo box used to edit converter. */
  private final ComboBox<String> direction = new ComboBox<>(),
      component = new ComboBox<>(),
      converter = new ComboBox<>();
  /** Text area used to display columns. */
  /** Text area used to display preview. */
  /** Text area used to display choices. */
  private final TextArea columns = new TextArea(),
      preview = new TextArea(),
      choices = new TextArea();
  /** Visual preview of the proposed generated view. */
  private final GridPane layoutPreview = new GridPane();
  /** Label used to display status. */
  private final Label status =
      new Label("Load a Model from the current successful build, choose fields, then review.");
  /** Button for callback used to create the selected resource ({@code Create reviewed View}). */
  private final Button create = new Button("Create reviewed View");
  /** Observed document or model changes used by the check. */
  private final AutoCloseable changes;
  /** Whether loading applies. */
  /** Whether closed applies. */
  private boolean loading, closed;
  /** Version of the metadata or protocol being read. */
  private long version;
  /** Proposal retained for confirmation before generating source. */
  private Review reviewed;

  /**
   * Review for view generation pane carrying text, filename and build.
   *
   * @param text text to read or replace
   * @param filename name for the generated source file
   * @param build build or captured build identity used by the operation
   * @param revision document revision against which the operation is applied
   * @param version version of the metadata or protocol being read
   */
  private record Review(String text, String filename, String build, long revision, long version) {}

  /**
   * Checked review for view generation pane carrying review and metadata.
   *
   * @param review host callback that obtains consent before writing proposed project files
   * @param metadata metadata obtained without constructing application objects
   */
  private record CheckedReview(Review review, BindingMetadata metadata) {}

  /**
   * Creates a named text entry field with a prompt for the user.
   *
   * @param id identifier used to locate the requested entry
   * @param prompt placeholder or question displayed to the user
   * @return text to read or replace
   */
  private static TextField text(String id, String prompt) {
    var field = new TextField();
    field.setId(id);
    field.setPromptText(prompt);
    return field;
  }

  /**
   * Creates or finds the button used for the indicated action.
   *
   * @param name name used for lookup or display
   * @param action operation to execute on the required thread
   * @return action control or its lookup identifier
   */
  private static Button button(String name, Runnable action) {
    var b = new Button(name);
    b.setOnAction(e -> action.run());
    return b;
  }

  /**
   * Runs the supplied operation on the JavaFX application thread.
   *
   * @param task work to execute on the selected thread
   */
  private void fx(Runnable task) {
    Platform.runLater(
        () -> {
          if (!closed) task.run();
        });
  }

  /**
   * Displays a generation failure in the review pane.
   *
   * @param error cause or diagnostic describing the failure
   */
  private void fail(Throwable error) {
    while (error.getCause() != null) error = error.getCause();
    status.setText("Generation: " + error.getMessage());
  }

  /** Discards a proposal based on stale discovery or source state. */
  private void invalidate() {
    if (loading) return;
    version++;
    reviewed = null;
    create.setDisable(true);
    status.setText("Choices changed; review again before creating a file.");
  }

  /**
   * Initializes view generation pane with host and origin.
   *
   * @param host adapter providing document, navigation and diagnostic services
   * @param launch configured build and target launch environment
   * @param origin location or declaration from which the value was obtained
   * @throws Exception if the supplied state cannot be initialized
   */
  public ViewGenerationPane(HostServices host, HostLaunch launch, Path origin) throws Exception {
    super(6);
    this.host = host;
    this.origin = origin;
    workflow =
        new DesignerWorkflow(
            host,
            launch.configuration(),
            launch.context(),
            launch.maven(),
            launch.tools(),
            s -> {});
    setId("view-generation");
    fields.setId("generate-fields");
    fields.setPrefHeight(130);
    include.setId("generate-include");
    control.setId("generate-control");
    direction.setId("generate-direction");
    component.setId("generate-component");
    converter.setId("generate-converter");
    columns.setId("generate-columns");
    columns.setPromptText("Table Columns: attribute | header | optional width (one per line)");
    columns.setPrefRowCount(2);
    control.getItems().setAll(Control.values());
    direction.getItems().setAll("both", "view", "model");
    component.setEditable(true);
    converter.setEditable(true);
    preview.setId("generate-preview");
    preview.setEditable(false);
    preview.setPrefRowCount(5);
    choices.setId("generate-choices");
    choices.setEditable(false);
    choices.setPrefRowCount(3);
    status.setId("generate-status");
    status.setWrapText(true);
    layoutPreview.setId("generate-layout");
    layoutPreview.setHgap(12);
    layoutPreview.setVgap(10);
    create.setId("generate-create");
    create.setDisable(true);
    create.setOnAction(e -> create());
    destination.setText("NewView.fxml");
    getChildren()
        .addAll(
            new Label("Generate a new editable View (existing files are never replaced)"),
            new HBox(6, model, controller, button("Load Model fields", this::discover)),
            fields,
            new HBox(6, include, label, control, direction),
            new HBox(
                6,
                new Label("Component / Row"),
                component,
                new Label("Converter"),
                converter,
                button("Discover field choices", this::choices),
                button("Open selected Component / Row", this::openComponent)),
            columns,
            new HBox(
                6,
                button("Move field up", () -> move(-1)),
                button("Move field down", () -> move(1))),
            choices,
            destination,
            button("Review generated View", this::review),
            new Label("Layout preview (structure only; Components run in target previews)"),
            layoutPreview,
            preview,
            status,
            create);
    fields.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> show(b));
    for (var t : List.of(model, controller, destination))
      t.textProperty().addListener((o, a, b) -> invalidate());
    label.textProperty().addListener((o, a, b) -> edit());
    columns.textProperty().addListener((o, a, b) -> edit());
    include.selectedProperty().addListener((o, a, b) -> edit());
    control
        .valueProperty()
        .addListener(
            (o, a, b) -> {
              if (!loading && b == Control.Label) direction.setValue("view");
              configureEditors();
              edit();
            });
    direction.valueProperty().addListener((o, a, b) -> edit());
    for (var box : List.of(component, converter)) {
      box.valueProperty()
          .addListener(
              (o, a, b) -> {
                if (!loading && b != null) box.getEditor().setText(b);
                edit();
              });
      box.getEditor().textProperty().addListener((o, a, b) -> edit());
    }
    Path reactor = launch.configuration().getParent().toRealPath();
    changes =
        host.documents()
            .onChange(
                uri -> {
                  if (Path.of(uri).startsWith(reactor)) fx(this::invalidate);
                });
    snapshot()
        .thenAccept(
            d ->
                fx(
                    () -> {
                      if (!model.getText().isBlank()) return;
                      var m =
                          java.util.regex.Pattern.compile("<\\?neitzel-model\\s+([^?\\s]+)\\s*\\?>")
                              .matcher(d.text());
                      if (m.find()) model.setText(m.group(1));
                    }));
  }

  /**
   * Captures the inputs used to review a generation request.
   *
   * @return stage completed with the document revision after the host operation
   */
  private CompletionStage<DocumentSnapshot> snapshot() {
    return host.documents()
        .open(origin.toUri())
        .thenCompose(d -> d.snapshot().whenComplete((s, e) -> d.close()));
  }

  /**
   * Returns the current proposed field configuration.
   *
   * @param base base location or type for the resolution
   * @param xml FXML source to inspect or edit
   * @return candidate value to validate before committing it
   */
  private static DocumentSnapshot proposed(DocumentSnapshot base, String xml) {
    return new DocumentSnapshot(base.document(), base.revision(), xml, true, true);
  }

  /** Prepares editing controls for the proposed view fields. */
  private void configureEditors() {
    var c = control.getValue();
    boolean collection = c == Control.Repeat || c == Control.Table;
    direction.setDisable(collection);
    converter.setDisable(collection || c == Control.Component);
    component.setDisable(!collection && c != Control.Component);
    columns.setDisable(c != Control.Table);
  }

  /** Navigates to the selected component through host services. */
  private void openComponent() {
    workflow
        .componentSource(component.getEditor().getText().trim())
        .thenCompose(uri -> host.navigation().open(new HostServices.Location(uri, 0)))
        .whenComplete(
            (v, e) -> {
              if (e != null) fx(() -> fail(e));
            });
  }

  /**
   * Displays the generated view proposal in the review pane.
   *
   * @param f field
   */
  private void show(Field f) {
    if (loading || f == null) return;
    loading = true;
    try {
      include.setSelected(f.included());
      label.setText(f.label());
      control.setValue(f.control());
      direction.setValue(f.direction());
      component.getEditor().setText(f.component());
      converter.getEditor().setText(f.converter());
      columns.setText(
          String.join(
              "\n",
              f.columns().stream()
                  .map(c -> c.attribute() + " | " + c.header() + " | " + c.width())
                  .toList()));
    } finally {
      loading = false;
      configureEditors();
    }
  }

  /**
   * Reads the ordered columns selected for a generated table.
   *
   * @return ordered column declarations
   */
  private List<Column> columns() {
    return columns
        .getText()
        .lines()
        .filter(s -> !s.isBlank())
        .map(
            line -> {
              var p = line.split("\\|", 3);
              return new Column(
                  p[0].trim(),
                  p.length > 1 ? p[1].trim() : p[0].trim(),
                  p.length > 2 ? p[2].trim() : "");
            })
        .toList();
  }

  /** Applies a change to the proposed field configuration. */
  private void edit() {
    if (loading) return;
    int index = fields.getSelectionModel().getSelectedIndex();
    if (index < 0 || control.getValue() == null || direction.getValue() == null) return;
    var old = fields.getItems().get(index);
    var next =
        new Field(
            old.path(),
            label.getText(),
            control.getValue(),
            direction.getValue(),
            converter.getEditor().getText().trim(),
            component.getEditor().getText().trim(),
            columns(),
            include.isSelected());
    loading = true;
    try {
      fields.getItems().set(index, next);
      fields.getSelectionModel().select(index);
    } finally {
      loading = false;
    }
    invalidate();
  }

  /**
   * Moves a selected field within the proposed order.
   *
   * @param delta relative change from the current position
   */
  private void move(int delta) {
    int from = fields.getSelectionModel().getSelectedIndex(), to = from + delta;
    if (from < 0 || to < 0 || to >= fields.getItems().size()) return;
    Collections.swap(fields.getItems(), from, to);
    fields.getSelectionModel().select(to);
    invalidate();
  }

  /** Requests the application metadata required for generating a view. */
  private void discover() {
    try {
      String seed = ViewGeneration.seed(model.getText().trim(), controller.getText().trim());
      long ticket = ++version;
      reviewed = null;
      create.setDisable(true);
      status.setText("Discovering Model fields…");
      snapshot()
          .thenCompose(d -> workflow.bindings(false, proposed(d, seed), "", "both"))
          .whenComplete(
              (m, e) ->
                  fx(
                      () -> {
                        if (ticket != version) return;
                        if (e != null) {
                          fail(e);
                          return;
                        }
                        fields.getItems().setAll(ViewGeneration.propose(m));
                        if (!fields.getItems().isEmpty()) fields.getSelectionModel().selectFirst();
                        status.setText(
                            "Discovered "
                                + fields.getItems().size()
                                + " fields. Nested Models need a Component; numeric text needs a"
                                + " Converter.\n"
                                + String.join("\n", m.diagnostics()));
                      }));
    } catch (Exception e) {
      fail(e);
    }
  }

  /** Populates the available generation choices from discovery metadata. */
  private void choices() {
    int index = fields.getSelectionModel().getSelectedIndex();
    if (index < 0) return;
    var field = fields.getItems().get(index);
    String xml;
    try {
      var only = new ArrayList<Field>();
      for (int i = 0; i < fields.getItems().size(); i++) {
        var f = fields.getItems().get(i);
        only.add(
            new Field(
                f.path(),
                f.label(),
                f.control(),
                f.direction(),
                f.converter(),
                f.component(),
                f.columns(),
                i == index));
      }
      xml = ViewGeneration.generate(model.getText().trim(), controller.getText().trim(), only);
    } catch (Exception ignored) {
      try {
        xml = ViewGeneration.seed(model.getText().trim(), controller.getText().trim());
      } catch (Exception error) {
        fail(error);
        return;
      }
    }
    String proposal = xml;
    long ticket = version;
    snapshot()
        .thenCompose(
            d ->
                workflow.bindingDetails(
                    false,
                    proposed(d, proposal),
                    field.path(),
                    field.direction(),
                    ViewGeneration.id(index),
                    field.control().property()))
        .whenComplete(
            (m, e) ->
                fx(
                    () -> {
                      if (ticket != version) return;
                      if (e != null) {
                        fail(e);
                        return;
                      }
                      loading = true;
                      try {
                        String selected = component.getEditor().getText(),
                            converted = converter.getEditor().getText();
                        var candidates =
                            field.control() == Control.Table ? m.tableRows() : m.components();
                        component
                            .getItems()
                            .setAll(
                                candidates.stream()
                                    .map(BindingMetadata.RepeatOption::name)
                                    .toList());
                        converter
                            .getItems()
                            .setAll(
                                m.converters().stream()
                                    .map(BindingMetadata.Converter::name)
                                    .toList());
                        component.getEditor().setText(selected);
                        converter.getEditor().setText(converted);
                        choices.setText(
                            String.join("\n", candidates.stream().map(Object::toString).toList())
                                + "\n"
                                + String.join(
                                    "\n", m.converters().stream().map(Object::toString).toList())
                                + "\nColumns: "
                                + m.tableColumns());
                      } finally {
                        loading = false;
                      }
                    }));
  }

  /**
   * Derives the filename for the generated view.
   *
   * @return name for the generated source file
   */
  private String filename() {
    String name = destination.getText().trim();
    if (!name.matches("[A-Za-z_][A-Za-z0-9_.-]*\\.fxml"))
      throw new IllegalArgumentException("Choose a new sibling .fxml filename (no directories)");
    return name;
  }

  /** Builds the proposed FXML for user review. */
  private void review() {
    reviewed = null;
    create.setDisable(true);
    try {
      String name = filename();
      var selected = List.copyOf(fields.getItems());
      if (selected.stream().noneMatch(Field::included))
        throw new IllegalArgumentException("Include at least one Attribute");
      String xml =
          ViewGeneration.generate(model.getText().trim(), controller.getText().trim(), selected);
      preview.setText(xml);
      layoutPreview.getChildren().clear();
      int row = 0;
      for (var f : selected)
        if (f.included()) {
          boolean section =
              Set.of(Control.Component, Control.Repeat, Control.Table, Control.ListView)
                  .contains(f.control());
          layoutPreview.add(new Label(f.label()), 0, row, section ? 2 : 1, 1);
          javafx.scene.Node sample =
              switch (f.control()) {
                case TextField -> {
                  var value = new TextField();
                  value.setPromptText(f.path());
                  value.setEditable(false);
                  yield value;
                }
                case CheckBox -> {
                  var value = new CheckBox();
                  value.setMouseTransparent(true);
                  yield value;
                }
                default ->
                    new Label(
                        "["
                            + f.control()
                            + (f.component().isBlank() ? "" : " · " + f.component())
                            + "]");
              };
          layoutPreview.add(sample, section ? 0 : 1, section ? ++row : row, section ? 2 : 1, 1);
          row++;
        }
      long ticket = ++version;
      status.setText("Validating proposed FXML in target runtime…");
      snapshot()
          .thenCompose(
              d ->
                  workflow
                      .currentBuildId(d.document())
                      .thenCompose(
                          build ->
                              workflow
                                  .bindings(false, proposed(d, xml), "", "both")
                                  .thenCompose(
                                      m ->
                                          workflow
                                              .currentBuildId(d.document())
                                              .thenApply(
                                                  now -> {
                                                    if (!build.equals(now))
                                                      throw new CancellationException(
                                                          "Build changed during review");
                                                    return new CheckedReview(
                                                        new Review(
                                                            xml, name, build, d.revision(), ticket),
                                                        m);
                                                  }))))
          .whenComplete(
              (result, e) ->
                  fx(
                      () -> {
                        if (ticket != version) return;
                        if (e != null) {
                          fail(e);
                          return;
                        }
                        var m = result.metadata();
                        boolean invalid =
                            m.problems().stream().anyMatch(p -> p.severity().equals("ERROR"));
                        status.setText(
                            (invalid ? "Review blocked" : "Review ready")
                                + "\n"
                                + String.join(
                                    "\n",
                                    m.problems().stream()
                                        .map(p -> p.severity() + ": " + p.message())
                                        .toList()));
                        if (!invalid) {
                          reviewed = result.review();
                          create.setDisable(false);
                        }
                      }));
    } catch (Exception e) {
      fail(e);
    }
  }

  /** Writes the approved FXML through the host document service. */
  private void create() {
    var accepted = reviewed;
    if (accepted == null || accepted.version() != version) return;
    create.setDisable(true);
    snapshot()
        .thenCompose(
            d -> {
              if (d.revision() != accepted.revision())
                return CompletableFuture.<String>failedFuture(
                    new CancellationException("Source changed; review again"));
              return workflow.currentBuildId(d.document());
            })
        .whenComplete(
            (build, e) ->
                fx(
                    () -> {
                      if (accepted.version() != version) return;
                      if (e != null) {
                        fail(e);
                        return;
                      }
                      if (!accepted.build().equals(build)) {
                        invalidate();
                        status.setText("Build changed; review again");
                        return;
                      }
                      var uri = origin.resolveSibling(accepted.filename()).toUri();
                      setDisable(true);
                      host.documents()
                          .create(uri, accepted.text())
                          .thenCompose(
                              d -> {
                                d.close();
                                return host.navigation().open(new HostServices.Location(uri, 0));
                              })
                          .whenComplete(
                              (v, error) ->
                                  fx(
                                      () -> {
                                        setDisable(false);
                                        reviewed = null;
                                        version++;
                                        create.setDisable(true);
                                        if (error != null) fail(error);
                                        else
                                          status.setText(
                                              "Created and opened "
                                                  + accepted.filename()
                                                  + ". Further changes use the normal editor; Build"
                                                  + " and Refresh before target preview.");
                                      }));
                    }));
  }

  /** Releases resources owned by this instance. */
  public void close() {
    closed = true;
    workflow.close();
    try {
      changes.close();
    } catch (Exception ignored) {
    }
  }
}
