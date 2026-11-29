package de.neitzel.fxdesigner.kit;

import de.neitzel.fxdesigner.contracts.EditBatch.Replacement;
import de.neitzel.fxdesigner.protocol.BindingMetadata;
import java.util.List;
import java.util.function.Consumer;
import javafx.scene.control.*;
import javafx.scene.layout.*;

/** Shared Table and ordered Column form. Applying an intent is always a host document command. */
final class TableEditor extends VBox {
  /**
   * Intent for table editor carrying source, label and edits.
   *
   * @param source FXML source containing the declaration
   * @param label label shown to the user
   * @param edits ordered source replacements for one host undo command
   */
  record Intent(String source, String label, List<Replacement> edits) {}

  /** List view used to display tables. */
  private final ListView<TableDocument.Table> tables = new ListView<>();
  /** List view used to display columns. */
  private final ListView<TableDocument.Column> columns = new ListView<>();
  /** Text field for collection bound to the repeated content ({@code collection}). */
  /** Text field for row to inspect or edit ({@code row}). */
  /** Text field for model attribute or XML attribute addressed by the operation ({@code attribute}). */
  /** Text field for text shown above the column ({@code header}). */
  /** Text field for horizontal extent in logical pixels ({@code width}). */
  private final TextField collection = field("collection"),
      row = field("row"),
      attribute = field("attribute"),
      header = field("header"),
      width = field("width");
  /** Label used to display status. */
  private final Label status = new Label();
  /** Change to submit to the source owner. */
  private final Consumer<Intent> edit;
  /** Input source for the operation. */
  private String source = "";
  /** Source document involved in the operation. */
  private TableDocument document;
  /** Whether loading applies. */
  /** Whether updating choices applies. */
  private boolean loading, updatingChoices;
  /** Combo box used to edit collection choices. */
  /** Combo box used to edit row choices. */
  /** Combo box used to edit column choices. */
  private final ComboBox<BindingMetadata.RepeatOption> collectionChoices = new ComboBox<>(),
      rowChoices = new ComboBox<>(),
      columnChoices = new ComboBox<>();
  /** Callback requesting fresh target metadata. */
  private final Consumer<BindingDocument.Values> discover;

  /**
   * Collects the settings currently entered in the form.
   *
   * @return values forming the operation's input
   */
  private BindingDocument.Values values() {
    return BindingDocument.Values.repeat("@table:" + table, row.getText(), collection.getText());
  }

  /** Table declaration currently selected. */
  /** Column to inspect or edit. */
  private Integer table, column;

  /**
   * Initializes table editor with edit and discover.
   *
   * @param edit change to submit to the source owner
   * @param navigate callback used to open a source location
   * @param discover callback requesting fresh target metadata
   */
  TableEditor(
      Consumer<Intent> edit, Consumer<String> navigate, Consumer<BindingDocument.Values> discover) {
    super(5);
    this.edit = edit;
    this.discover = discover;
    collectionChoices.setId("table-collections");
    rowChoices.setId("table-rows");
    columnChoices.setId("table-attributes");
    for (var c : List.of(collectionChoices, rowChoices, columnChoices)) c.setPrefWidth(360);
    collectionChoices.setOnAction(
        e -> {
          var v = collectionChoices.getValue();
          if (v != null && !updatingChoices) {
            collection.setText(v.name());
            discover.accept(values());
          }
        });
    rowChoices.setOnAction(
        e -> {
          var v = rowChoices.getValue();
          if (v != null && !updatingChoices) row.setText(v.name());
        });
    columnChoices.setOnAction(
        e -> {
          var v = columnChoices.getValue();
          if (v != null && !updatingChoices) attribute.setText(v.name());
        });
    collection.textProperty().addListener((o, a, b) -> invalidateDiscovery());

    setId("table-editor");
    tables.setId("table-bindings");
    columns.setId("table-columns");
    status.setId("table-status");
    status.setWrapText(true);
    tables.setPrefHeight(65);
    columns.setPrefHeight(65);
    tables
        .getSelectionModel()
        .selectedItemProperty()
        .addListener(
            (o, a, b) -> {
              if (!loading && b != null) select(b);
            });
    columns
        .getSelectionModel()
        .selectedItemProperty()
        .addListener(
            (o, a, b) -> {
              if (!loading && b != null) {
                column = b.index();
                attribute.setText(b.attribute());
                header.setText(b.header());
                width.setText(b.width());
              }
            });
    var tableFields =
        new HBox(6, new Label("Collection"), collection, new Label("Row Component"), row);
    var columnFields =
        new HBox(
            6,
            new Label("Attribute"),
            attribute,
            new Label("Header"),
            header,
            new Label("Width (optional)"),
            width);
    getChildren()
        .addAll(
            tables,
            tableFields,
            new HBox(
                6,
                button("Discover / Validate Table", () -> discover.accept(values())),
                collectionChoices,
                rowChoices),
            new HBox(
                6,
                button(
                    "New Table",
                    () -> {
                      tables.getSelectionModel().clearSelection();
                      table = null;
                      column = null;
                      columns.getItems().clear();
                      collection.clear();
                      row.clear();
                    }),
                button(
                    "Apply Table",
                    () ->
                        change(
                            "Edit Table",
                            () ->
                                table == null
                                    ? document.create(collection.getText(), row.getText())
                                    : document.configure(
                                        table, collection.getText(), row.getText()))),
                button(
                    "Remove Table",
                    () -> change("Remove Table", () -> document.removeTable(requireTable()))),
                button(
                    "Open selected Row Component",
                    () -> {
                      if (!row.getText().isBlank()) navigate.accept(row.getText());
                    })),
            columns,
            columnFields,
            columnChoices,
            new HBox(
                6,
                button(
                    "New Column",
                    () -> {
                      column = null;
                      columns.getSelectionModel().clearSelection();
                      attribute.clear();
                      header.clear();
                      width.clear();
                    }),
                button(
                    "Apply Column",
                    () ->
                        change(
                            "Edit Column",
                            () ->
                                document.writeColumn(
                                    requireTable(),
                                    column,
                                    attribute.getText(),
                                    header.getText(),
                                    width.getText()))),
                button(
                    "Remove Column",
                    () ->
                        change(
                            "Remove Column",
                            () -> document.removeColumn(requireTable(), requireColumn()))),
                button(
                    "Column up",
                    () ->
                        change(
                            "Move Column",
                            () -> document.moveColumn(requireTable(), requireColumn(), -1))),
                button(
                    "Column down",
                    () ->
                        change(
                            "Move Column",
                            () -> document.moveColumn(requireTable(), requireColumn(), 1)))),
            status);
  }

  /**
   * Creates a named text field for a table or column attribute.
   *
   * @param name name used for lookup or display
   * @return field selected for the current inspection
   */
  private TextField field(String name) {
    var f = new TextField();
    f.setId("table-" + name);
    return f;
  }

  /**
   * Creates or finds the button used for the indicated action.
   *
   * @param text text to read or replace
   * @param action operation to execute on the required thread
   * @return action control or its lookup identifier
   */
  private Button button(String text, Runnable action) {
    var b = new Button(text);
    b.setOnAction(e -> action.run());
    return b;
  }

  /**
   * Requires a selected table before editing its source.
   *
   * @return position or count calculated for table editor
   */
  private int requireTable() {
    if (table == null) throw new IllegalArgumentException("Select a Table");
    return table;
  }

  /**
   * Requires a selected column before editing its source.
   *
   * @return position or count calculated for table editor
   */
  private int requireColumn() {
    if (column == null) throw new IllegalArgumentException("Select a Column");
    return column;
  }

  /**
   * Submits the current table edit as a host document command.
   *
   * @param label label shown to the user
   * @param operation requested protocol operation
   */
  private void change(String label, java.util.concurrent.Callable<List<Replacement>> operation) {
    try {
      var edits = operation.call();
      if (!edits.isEmpty()) edit.accept(new Intent(source, label, edits));
    } catch (Exception e) {
      error(e.getMessage());
    }
  }

  /**
   * Selects a table or column in the inspector.
   *
   * @param value value supplied to the operation
   */
  private void select(TableDocument.Table value) {
    table = value.index();
    collection.setText(value.collection());
    row.setText(value.row());
    column = null;
    attribute.clear();
    header.clear();
    width.clear();
    try {
      columns.getItems().setAll(document.columns(table));
    } catch (Exception e) {
      columns.getItems().clear();
      error(e.getMessage());
    }
  }

  /**
   * Selects the control identified in the source.
   *
   * @param id identifier used to locate the requested entry
   */
  void selectControl(String id) {
    if (id == null || id.isEmpty()) return;
    tables.getItems().stream()
        .filter(t -> id.equals(t.id()))
        .findFirst()
        .ifPresent(t -> tables.getSelectionModel().select(t));
  }

  /**
   * Refreshes the table inspector from an FXML revision.
   *
   * @param text text to read or replace
   * @param writable whether a value can be written through the declared property
   */
  void load(String text, boolean writable) {
    setDisable(!writable);
    if (source.equals(text)) return;
    source = text;
    invalidateDiscovery();
    loading = true;
    try {
      document = new TableDocument(text);
      tables.getItems().setAll(document.tables);
      var selected =
          document.tables.stream()
              .filter(t -> table != null && t.index() == table)
              .findFirst()
              .orElse(null);
      tables.getSelectionModel().select(selected);
      columns.getItems().clear();
      column = null;
      if (selected != null) select(selected);
      else {
        table = null;
        collection.clear();
        row.clear();
        attribute.clear();
        header.clear();
        width.clear();
      }
      var errors = document.errors();
      status.setText(
          (errors.isEmpty() ? "No structural Table/Column errors." : String.join("\n", errors))
              + "\n"
              + "Column/Row alignment and type compatibility are unverified. Open Row Component to"
              + " review its positional fields; Column edits never rearrange the shared Row"
              + " layout.");
    } catch (Exception e) {
      document = null;
      tables.getItems().clear();
      columns.getItems().clear();
      table = null;
      column = null;
      error("Table editor unavailable: " + e.getMessage());
    } finally {
      loading = false;
    }
  }

  /** Drops cached discovery results for the previous source or build. */
  void invalidateDiscovery() {
    updatingChoices = true;
    try {
      collectionChoices.getItems().clear();
      rowChoices.getItems().clear();
      columnChoices.getItems().clear();
    } finally {
      updatingChoices = false;
    }
    status.setText(
        "Document/build or collection changed; Discover / Validate Table again. Row alignment"
            + " unverified.");
  }

  /**
   * Updates the inspector choices with target discovery results.
   *
   * @param metadata metadata obtained without constructing application objects
   * @param requested value or operation requested by the caller
   * @param provenance source of the evidence shown for the declaration
   */
  void metadata(BindingMetadata metadata, BindingDocument.Values requested, String provenance) {
    var messages = new java.util.ArrayList<String>();
    if (document != null) messages.addAll(document.errors());
    for (var p : metadata.problems())
      if (java.util.Set.of("collection", "row", "columns", "alignment", "Table")
          .contains(p.property()))
        messages.add(p.severity() + " " + p.control() + ": " + p.message());
    status.setText(
        provenance
            + "\n"
            + (messages.isEmpty()
                ? "No Table compatibility errors found."
                : String.join("\n", messages))
            + "\n"
            + "Diagnostics describe the current document. Choices compare the requested collection."
            + " Open Row Component to resolve alignment warnings; its layout is never changed"
            + " automatically.");
    if (requested != null && requested.equals(values())) {
      updatingChoices = true;
      try {
        collectionChoices.getItems().setAll(metadata.tableCollections());
        rowChoices.getItems().setAll(metadata.tableRows());
        columnChoices.getItems().setAll(metadata.tableColumns());
      } finally {
        updatingChoices = false;
      }
    }
  }

  /**
   * Shows why the table intent could not be applied.
   *
   * @param message message delivered to the caller
   */
  void error(String message) {
    status.setText(message);
  }
}
