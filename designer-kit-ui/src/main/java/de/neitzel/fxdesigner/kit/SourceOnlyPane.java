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
  /** Text area used to display source. */
  private final TextArea source = new TextArea();
  /** Label used to display status. */
  private final Label status = new Label();
  /** Source document involved in the operation. */
  private DocumentSession document;
  /** State captured before applying the change. */
  private DocumentSnapshot baseline;
  /** Whether closed applies. */
  private boolean closed;

  /**
   * Creates source only pane from host, file and reason.
   *
   * @param host adapter providing document, navigation and diagnostic services
   * @param file file read or updated by the operation
   * @param reason human-readable explanation of the outcome
   */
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

  /**
   * Commits edits made while the visual designer is unavailable.
   *
   * @param save whether save applies
   * @return stage completed with the document revision after the host operation
   */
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

  /**
   * Writes the current draft through its document owner.
   *
   * @return stage completed when the host operation finishes
   */
  public CompletionStage<Void> save() {
    return apply(true).thenApply(value -> null);
  }

  /**
   * Determines whether edits remain unsaved.
   *
   * @return whether the dirty condition holds
   */
  public boolean dirty() {
    return baseline != null && (baseline.dirty() || !source.getText().equals(baseline.text()));
  }

  /**
   * Refreshes the source editor from the current document snapshot.
   *
   * @param result host operation whose completed snapshot updates the source and saved-state indicator
   */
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

  /** Releases resources owned by this instance. */
  public void close() {
    closed = true;
    if (document != null) document.close();
  }
}
