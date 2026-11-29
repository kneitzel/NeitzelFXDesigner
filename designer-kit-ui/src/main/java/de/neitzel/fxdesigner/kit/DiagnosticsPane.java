package de.neitzel.fxdesigner.kit;

import de.neitzel.fxdesigner.host.HostServices.Diagnostic;
import de.neitzel.fxdesigner.host.HostServices.QuickFix;
import java.util.List;
import java.util.function.Consumer;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.VBox;

/** One shared, navigable diagnostic list for both hosts. */
final class DiagnosticsPane extends VBox {
  /** List view used to display problems. */
  private final ListView<Diagnostic> problems = new ListView<>();
  /** Combo box used to edit fixes. */
  private final ComboBox<QuickFix> fixes = new ComboBox<>();
  /** Callback that commits an accepted change. */
  private Consumer<QuickFix> apply = f -> {};
  /** Label for state associated with the current operation ({@code Target validation not run}). */
  private final Label state = new Label("Target validation not run");

  /**
   * Creates diagnostics pane from validate and navigate.
   *
   * @param validate callback for validate
   * @param navigate callback used to open a source location
   */
  DiagnosticsPane(Runnable validate, Consumer<Diagnostic> navigate) {
    super(5);
    problems.setId("diagnostics-list");
    problems.setPrefHeight(110);
    state.setId("diagnostics-state");
    state.setWrapText(true);
    problems.setCellFactory(
        v ->
            new ListCell<>() {
              @Override
              protected void updateItem(Diagnostic d, boolean empty) {
                super.updateItem(d, empty);
                setText(
                    empty || d == null
                        ? null
                        : d.severity() + " · " + d.operation() + " · " + d.message());
              }
            });
    Runnable open =
        () -> {
          var d = problems.getSelectionModel().getSelectedItem();
          if (d != null) navigate.accept(d);
        };
    problems.setOnMouseClicked(
        e -> {
          if (e.getClickCount() == 2) open.run();
        });
    problems.setOnKeyPressed(
        e -> {
          if (e.getCode() == KeyCode.ENTER) {
            open.run();
            e.consume();
          }
        });
    fixes.setId("diagnostic-fixes");
    fixes.setPromptText("Choose a fix");
    fixes.setPrefWidth(280);
    problems
        .getSelectionModel()
        .selectedItemProperty()
        .addListener(
            (o, a, b) -> {
              fixes.getSelectionModel().clearSelection();
              fixes.getItems().setAll(b == null ? List.of() : b.fixes());
            });
    var fix = new Button("Apply diagnostic fix");
    fix.disableProperty().bind(fixes.getSelectionModel().selectedItemProperty().isNull());
    fix.setOnAction(
        e -> {
          var selected = fixes.getValue();
          if (selected != null) apply.accept(selected);
        });
    var check = new Button("Validate View");
    check.setOnAction(e -> validate.run());
    var go = new Button("Go to FXML");
    go.setOnAction(e -> open.run());
    go.disableProperty().bind(problems.getSelectionModel().selectedItemProperty().isNull());
    getChildren().addAll(new javafx.scene.layout.HBox(6, check, go, fixes, fix), state, problems);
  }

  /**
   * Displays the current navigable diagnostics.
   *
   * @param diagnostics problems available for display or navigation
   * @param context designer configuration context
   */
  void show(List<Diagnostic> diagnostics, String context) {
    show(diagnostics, context, f -> {});
  }

  /**
   * Displays the current navigable diagnostics.
   *
   * @param diagnostics problems available for display or navigation
   * @param context designer configuration context
   * @param action operation to execute
   */
  void show(List<Diagnostic> diagnostics, String context, Consumer<QuickFix> action) {
    apply = action;
    fixes.getSelectionModel().clearSelection();
    fixes.getItems().clear();
    problems.getItems().setAll(diagnostics);
    state.setText(context + " · " + diagnostics.size() + " diagnostics");
  }
}
