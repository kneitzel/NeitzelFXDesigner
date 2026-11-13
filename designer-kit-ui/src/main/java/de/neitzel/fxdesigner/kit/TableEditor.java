package de.neitzel.fxdesigner.kit;

import de.neitzel.fxdesigner.contracts.EditBatch.Replacement;
import java.util.List;
import java.util.function.Consumer;
import javafx.scene.control.*;
import javafx.scene.layout.*;

/** Shared Table and ordered Column form. Applying an intent is always a host document command. */
final class TableEditor extends VBox {
  record Intent(String source, String label, List<Replacement> edits) {}

  private final ListView<TableDocument.Table> tables = new ListView<>();
  private final ListView<TableDocument.Column> columns = new ListView<>();
  private final TextField collection = field("collection"),
      row = field("row"),
      attribute = field("attribute"),
      header = field("header"),
      width = field("width");
  private final Label status = new Label();
  private final Consumer<Intent> edit;
  private String source = "";
  private TableDocument document;
  private boolean loading;
  private Integer table, column;

  TableEditor(Consumer<Intent> edit, Consumer<String> navigate) {
    super(5);
    this.edit = edit;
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

  private TextField field(String name) {
    var f = new TextField();
    f.setId("table-" + name);
    return f;
  }

  private Button button(String text, Runnable action) {
    var b = new Button(text);
    b.setOnAction(e -> action.run());
    return b;
  }

  private int requireTable() {
    if (table == null) throw new IllegalArgumentException("Select a Table");
    return table;
  }

  private int requireColumn() {
    if (column == null) throw new IllegalArgumentException("Select a Column");
    return column;
  }

  private void change(String label, java.util.concurrent.Callable<List<Replacement>> operation) {
    try {
      var edits = operation.call();
      if (!edits.isEmpty()) edit.accept(new Intent(source, label, edits));
    } catch (Exception e) {
      error(e.getMessage());
    }
  }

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

  void selectControl(String id) {
    if (id == null || id.isEmpty()) return;
    tables.getItems().stream()
        .filter(t -> id.equals(t.id()))
        .findFirst()
        .ifPresent(t -> tables.getSelectionModel().select(t));
  }

  void load(String text, boolean writable) {
    setDisable(!writable);
    if (source.equals(text)) return;
    source = text;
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

  void error(String message) {
    status.setText(message);
  }
}
