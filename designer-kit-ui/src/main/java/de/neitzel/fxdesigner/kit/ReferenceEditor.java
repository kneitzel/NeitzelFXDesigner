package de.neitzel.fxdesigner.kit;

import java.util.function.Consumer;
import javafx.scene.control.*;
import javafx.scene.layout.*;

/** Shared, explicitly binding-aware structural actions; clipboard owns immutable text only. */
final class ReferenceEditor extends VBox {
  record Intent(String source, String label, ReferenceDocument.Change change, boolean validate) {}

  private static ReferenceDocument.Clip clipboard;
  private final ListView<ReferenceDocument.Entry> nodes = new ListView<>();
  private final TextField name = new TextField();
  private final Label status = new Label();
  private final String origin;
  private final Consumer<Intent> edit;
  private ReferenceDocument document;
  private String source = "";
  private String actionStatus = "";
  private boolean loading;

  ReferenceEditor(String origin, Consumer<Intent> edit) {
    super(5);
    this.origin = origin;
    this.edit = edit;
    nodes.setId("structure-nodes");
    nodes.setPrefHeight(95);
    name.setId("structure-name");
    status.setId("structure-status");
    status.setWrapText(true);
    nodes
        .getSelectionModel()
        .selectedItemProperty()
        .addListener(
            (o, a, b) -> {
              if (!loading && b != null) name.setText(b.id());
            });
    getChildren()
        .addAll(
            new Label(
                "Select a source object or its canvas item. Paste adds children to the selected"
                    + " Pane or Menu."),
            nodes,
            new HBox(
                6,
                new Label("fx:id"),
                name,
                button(
                    "Rename identifier",
                    () ->
                        apply(
                            "Rename identifier",
                            false,
                            () -> document.rename(selected(), name.getText()))),
                button(
                    "Copy subtree",
                    () -> {
                      try {
                        clipboard = document.copy(selected(), origin);
                        actionStatus =
                            "Copied subtree and its associated bindings. Select a destination Pane"
                                + " or Menu in this or another View.";
                        status.setText(actionStatus);
                      } catch (Exception e) {
                        error(e.getMessage());
                      }
                    }),
                button(
                    "Paste subtree",
                    () ->
                        apply(
                            "Paste subtree with bindings",
                            true,
                            () -> document.paste(clipboard, selected(), origin))),
                button(
                    "Delete subtree",
                    () ->
                        apply(
                            "Delete subtree with bindings",
                            true,
                            () -> document.delete(selected())))),
            status);
  }

  private Button button(String text, Runnable action) {
    var b = new Button(text);
    b.setOnAction(e -> action.run());
    return b;
  }

  private int selected() {
    var n = nodes.getSelectionModel().getSelectedItem();
    if (n == null) throw new IllegalArgumentException("Select a source object");
    return n.index();
  }

  private void apply(
      String label,
      boolean validate,
      java.util.concurrent.Callable<ReferenceDocument.Change> action) {
    try {
      var change = action.call();
      if (!change.edits().isEmpty()) {
        actionStatus = String.join("\n", change.notes());
        status.setText(actionStatus);
        edit.accept(new Intent(source, label, change, validate));
      }
    } catch (Exception e) {
      error(e.getMessage());
    }
  }

  void selectIndex(Integer index) {
    if (index != null)
      nodes.getItems().stream()
          .filter(e -> e.index() == index)
          .findFirst()
          .ifPresent(e -> nodes.getSelectionModel().select(e));
  }

  void load(String text, boolean writable) {
    setDisable(!writable);
    if (source.equals(text)) return;
    source = text;
    loading = true;
    try {
      var current = nodes.getSelectionModel().getSelectedItem();
      document = new ReferenceDocument(text);
      nodes.getItems().setAll(document.entries);
      var same =
          current == null
              ? null
              : document.entries.stream()
                  .filter(e -> !current.id().isEmpty() && e.id().equals(current.id()))
                  .findFirst()
                  .orElse(null);
      nodes.getSelectionModel().select(same);
      name.setText(same == null ? "" : same.id());
      var errors = document.referenceErrors();
      status.setText(errors.isEmpty() ? actionStatus : String.join("\n", errors));
    } catch (Exception e) {
      document = null;
      nodes.getItems().clear();
      error("Structural actions unavailable: " + e.getMessage());
    } finally {
      loading = false;
    }
  }

  void error(String message) {
    status.setText(message);
  }
}
