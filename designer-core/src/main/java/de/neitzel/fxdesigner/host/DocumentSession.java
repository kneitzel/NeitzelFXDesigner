package de.neitzel.fxdesigner.host;

import de.neitzel.fxdesigner.contracts.*;
import java.util.concurrent.CompletionStage;

/**
 * Host draft/undo authority. Futures complete after host-thread work; never block its UI thread.
 */
public interface DocumentSession extends AutoCloseable {
  /**
   * Reads the host's current draft and its revision.
   *
   * @return captured state used by this operation
   */
  CompletionStage<DocumentSnapshot> snapshot();

  /**
   * Commits one revision-bound batch as an undoable host command.
   *
   * @param edits ordered source replacements for one host undo command
   * @return resulting completion stage
   */
  CompletionStage<DocumentSnapshot> apply(EditBatch edits);

  /**
   * Restores the draft preceding the most recent host command.
   *
   * @return undo (completion stage)
   */
  CompletionStage<DocumentSnapshot> undo();

  /**
   * Reapplies the last command undone by the host.
   *
   * @return redo (completion stage)
   */
  CompletionStage<DocumentSnapshot> redo();

  /**
   * Persists the current host-owned draft.
   *
   * @param expectedRevision draft revision required before applying the change
   * @return save (completion stage)
   */
  CompletionStage<DocumentSnapshot> save(long expectedRevision);

  /** Releases this handle; does not save, discard or close unrelated host documents. */
  @Override
  void close();
}
