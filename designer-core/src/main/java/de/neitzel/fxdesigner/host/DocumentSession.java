package de.neitzel.fxdesigner.host;

import de.neitzel.fxdesigner.contracts.*;
import java.util.concurrent.CompletionStage;

/**
 * Host draft/undo authority. Futures complete after host-thread work; never block its UI thread.
 */
public interface DocumentSession extends AutoCloseable {
  CompletionStage<DocumentSnapshot> snapshot();

  CompletionStage<DocumentSnapshot> apply(EditBatch edits);

  CompletionStage<DocumentSnapshot> undo();

  CompletionStage<DocumentSnapshot> redo();

  CompletionStage<DocumentSnapshot> save(long expectedRevision);

  /** Releases this handle; does not save, discard or close unrelated host documents. */
  @Override
  void close();
}
