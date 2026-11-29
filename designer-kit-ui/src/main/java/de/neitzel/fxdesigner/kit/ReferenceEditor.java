package de.neitzel.fxdesigner.kit;

import java.util.function.Consumer;
import javafx.scene.control.*;
import javafx.scene.layout.*;

/** Shared, explicitly binding-aware structural actions; clipboard owns immutable text only. */
final class ReferenceEditor extends VBox {
  /**
   * Intent for reference editor carrying source, label and change.
   *
   * @param source FXML source containing the declaration
   * @param label label shown to the user
   * @param change proposed edit and its associated revision
   * @param validate whether validate applies
   */
  record Intent(String source, String label, ReferenceDocument.Change change, boolean validate) {}

  /** Immutable source fragment retained for a structural paste. */
  private static ReferenceDocument.Clip clipboard;
  /** List view used to display nodes. */
  private final ListView<ReferenceDocument.Entry> nodes = new ListView<>();
  /** Text field used to edit name. */
  private final TextField name = new TextField();
  /** Label used to display status. */
  private final Label status = new Label();
  /** Location or declaration from which the value was obtained. */
  private final String origin;
  /** Change to submit to the source owner. */
  private final Consumer<Intent> edit;
  /** Source document involved in the operation. */
  private ReferenceDocument document;
  /** Input source for the operation. */
  private String source = "";
  /** Status text associated with the last structural action. */
  private String actionStatus = "";
  /** Whether loading applies. */
  private boolean loading;

  /**
   * Initializes reference editor with origin and edit.
   *
   * @param origin location or declaration from which the value was obtained
   * @param edit change to submit to the source owner
   */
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
   * Reads the reference entry chosen in the inspector.
   *
   * @return entry or state selected by the caller
   */
  private int selected() {
    var n = nodes.getSelectionModel().getSelectedItem();
    if (n == null) throw new IllegalArgumentException("Select a source object");
    return n.index();
  }

  /**
   * Commits the reviewed reference-aware structural edit.
   *
   * @param label label shown to the user
   * @param validate whether validate applies
   * @param action operation to execute on the required thread
   */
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

  /**
   * Makes the entry at the given index the current selection.
   *
   * @param index zero-based position in the selection
   */
  void selectIndex(Integer index) {
    if (index != null)
      nodes.getItems().stream()
          .filter(e -> e.index() == index)
          .findFirst()
          .ifPresent(e -> nodes.getSelectionModel().select(e));
  }

  /**
   * Reloads the reference index from the current source.
   *
   * @param text text to read or replace
   * @param writable whether a value can be written through the declared property
   */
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

  /**
   * Displays the reason a structural edit could not be applied.
   *
   * @param message message delivered to the caller
   */
  void error(String message) {
    status.setText(message);
  }
}
