package de.neitzel.fxdesigner.kit;

import de.neitzel.fxdesigner.contracts.*;
import de.neitzel.fxdesigner.host.*;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.layout.*;

/** Source editing stays available when standalone configuration cannot enable the designer. */
public final class SourceOnlyPane extends BorderPane implements AutoCloseable {
  private final TextArea source = new TextArea();
  private final Label status = new Label();
  private DocumentSession document;
  private DocumentSnapshot baseline;
  private boolean closed;

  public SourceOnlyPane(HostServices host, Path file, String reason) {
    setTop(new Label("Designer unavailable: " + reason + " — correct local setup and reopen"));
    setCenter(source);
    var apply = new Button("Apply source");
    var save = new Button("Save");
    var undo = new Button("Undo");
    var redo = new Button("Redo");
    setBottom(new VBox(new ToolBar(apply, save, undo, redo), status));
    source.setEditable(false);
    apply.setOnAction(e -> apply(false));
    save.setOnAction(e -> apply(true));
    undo.setOnAction(
        e -> {
          if (document != null) update(document.undo());
        });
    redo.setOnAction(
        e -> {
          if (document != null) update(document.redo());
        });
    host.documents()
        .open(file.toUri())
        .whenComplete(
            (d, error) ->
                Platform.runLater(
                    () -> {
                      if (error != null) {
                        status.setText(error.getMessage());
                        return;
                      }
                      if (closed) {
                        d.close();
                        return;
                      }
                      document = d;
                      update(d.snapshot());
                    }));
  }

  private CompletionStage<DocumentSnapshot> apply(boolean save) {
    if (document == null || baseline == null)
      return CompletableFuture.failedFuture(new IllegalStateException("Document not ready"));
    source.setEditable(false);
    var result =
        source.getText().equals(baseline.text())
            ? document.snapshot()
            : document.apply(
                new EditBatch(
                    baseline.revision(),
                    "Edit FXML source",
                    List.of(
                        new EditBatch.Replacement(0, baseline.text().length(), source.getText()))));
    if (save) result = result.thenCompose(value -> document.save(value.revision()));
    update(result);
    return result;
  }

  public CompletionStage<Void> save() {
    return apply(true).thenApply(value -> null);
  }

  public boolean dirty() {
    return baseline != null && (baseline.dirty() || !source.getText().equals(baseline.text()));
  }

  private void update(CompletionStage<DocumentSnapshot> result) {
    result.whenComplete(
        (value, error) ->
            Platform.runLater(
                () -> {
                  if (closed) return;
                  if (error != null) status.setText(String.valueOf(error.getMessage()));
                  else {
                    baseline = value;
                    source.setText(value.text());
                    status.setText(value.dirty() ? "Unsaved draft" : "Saved");
                  }
                  source.setEditable(baseline != null && baseline.writable());
                }));
  }

  public void close() {
    closed = true;
    if (document != null) document.close();
  }
}
