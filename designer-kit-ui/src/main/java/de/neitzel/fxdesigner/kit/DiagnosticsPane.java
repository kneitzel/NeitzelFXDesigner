package de.neitzel.fxdesigner.kit;

import de.neitzel.fxdesigner.host.HostServices.Diagnostic;
import java.util.List;
import java.util.function.Consumer;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.VBox;

/** One shared, navigable diagnostic list for both hosts. */
final class DiagnosticsPane extends VBox {
  private final ListView<Diagnostic> problems = new ListView<>();
  private final Label state = new Label("Target validation not run");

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
    var check = new Button("Validate View");
    check.setOnAction(e -> validate.run());
    var go = new Button("Go to FXML");
    go.setOnAction(e -> open.run());
    go.disableProperty().bind(problems.getSelectionModel().selectedItemProperty().isNull());
    getChildren().addAll(new javafx.scene.layout.HBox(6, check, go), state, problems);
  }

  void show(List<Diagnostic> diagnostics, String context) {
    problems.getItems().setAll(diagnostics);
    state.setText(context + " · " + diagnostics.size() + " diagnostics");
  }
}
