package de.neitzel.fxdesigner.standalone;

import de.neitzel.fxdesigner.contracts.*;
import de.neitzel.fxdesigner.host.*;
import java.net.URI;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * Standalone draft store with shared per-file history; all IO/history operations are serialized off
 * UI threads.
 */
public final class FileDocuments implements HostServices.Documents, AutoCloseable {

  /** Creates an instance of {@code FileDocuments}. */
  public FileDocuments() {}

  /** Executes blocking work outside the UI thread. */
  private final ExecutorService executor =
      Executors.newSingleThreadExecutor(Thread.ofVirtual().factory());
  /** Observed document or model changes used by the check. */
  private final java.util.concurrent.CopyOnWriteArrayList<java.util.function.Consumer<URI>>
      changes = new java.util.concurrent.CopyOnWriteArrayList<>();

  /** Observed save operations on the managed document. */
  private final java.util.List<java.util.function.Consumer<URI>> saves =
      new java.util.concurrent.CopyOnWriteArrayList<>();

  /**
   * Registers a callback for host document saves.
   *
   * @param listener callback notified when the observed state changes
   * @return registration that removes this save listener when closed
   */
  public AutoCloseable onSave(java.util.function.Consumer<URI> listener) {
    saves.add(listener);
    return () -> saves.remove(listener);
  }

  /**
   * Registers a callback for source changes.
   *
   * @param listener callback notified when the observed state changes
   * @return registration that removes this change listener when closed
   */
  public AutoCloseable onChange(java.util.function.Consumer<URI> listener) {
    changes.add(listener);
    return () -> changes.remove(listener);
  }

  /** Source documents involved in the operation. */
  private final Map<Path, State> documents = new HashMap<>();

  /** State for file documents. */
  private static final class State {

    /** Creates an instance of {@code State}. */
    private State() {}

    /** File read or updated by the operation. */
    Path file;
    /** Text to read or replace. */
    /** Persisted source used to verify the edit. */
    String text, saved;
    /** Document revision against which the operation is applied. */
    long revision;
    /** Document states available to restore through undo. */
    /** Document states available to restore through redo. */
    ArrayDeque<String> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
  }

  /**
   * Submits the source operation to the document owner.
   *
   * @param <T> type of value produced or consumed
   * @param action operation to execute on the required thread
   * @return stage completed with the work result, or exceptionally if cancelled or superseded
   */
  private <T> CompletionStage<T> submit(Callable<T> action) {
    var future = new CompletableFuture<T>();
    try {
      executor.submit(
          () -> {
            try {
              future.complete(action.call());
            } catch (Throwable e) {
              future.completeExceptionally(e);
            }
          });
    } catch (RejectedExecutionException e) {
      future.completeExceptionally(new IllegalStateException("Host closed", e));
    }
    return future;
  }

  /**
   * Creates a new source file and opens its editable document state.
   *
   * @param uri document resource identifier
   * @param text text to read or replace
   * @return stage completed with the opened document session
   */
  public CompletionStage<DocumentSession> create(URI uri, String text) {
    return submit(
            () -> {
              Files.writeString(
                  Path.of(uri), text, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
              return uri;
            })
        .thenCompose(this::open);
  }

  /**
   * Acquires a handle sharing the file's draft and history.
   *
   * @param uri document resource identifier
   * @return stage completed with the opened document session
   */
  public CompletionStage<DocumentSession> open(URI uri) {
    return submit(
        () -> {
          Path file = Path.of(uri).toRealPath();
          var state = documents.get(file);
          if (state == null) {
            state = new State();
            state.file = file;
            state.text = state.saved = Files.readString(file);
            documents.put(file, state);
          }
          return new Handle(state);
        });
  }

  /**
   * Collects the revisions currently owned by the host.
   *
   * @return stage completed with the snapshots observed by the host
   */
  public CompletionStage<List<DocumentSnapshot>> snapshots() {
    return submit(
        () -> {
          for (State s : documents.values()) refresh(s);
          return documents.values().stream().map(FileDocuments::snapshot).toList();
        });
  }

  /**
   * Reports host-owned drafts with unsaved changes.
   *
   * @return stage completed with the snapshots observed by the host
   */
  public CompletionStage<List<DocumentSnapshot>> unsaved() {
    return submit(
        () ->
            documents.values().stream()
                .map(FileDocuments::snapshot)
                .filter(DocumentSnapshot::dirty)
                .toList());
  }

  /**
   * Reloads external file changes when the draft is clean.
   *
   * @param s document state shared by open handles
   * @throws java.io.IOException if the source file cannot be read during synchronization with the clean document
   */
  private void refresh(State s) throws java.io.IOException {
    if (!s.text.equals(s.saved)) return; // Dirty draft belongs to the user; save detects conflict.
    String disk = Files.readString(s.file);
    if (!disk.equals(s.saved)) {
      s.text = s.saved = disk;
      s.undo.clear();
      s.redo.clear();
      s.revision++;
      changes.forEach(listener -> listener.accept(s.file.toUri()));
    }
  }

  /**
   * Captures the current text, revision and editability of the file.
   *
   * @param s document state shared by open handles
   * @return captured state used by this operation
   */
  private static DocumentSnapshot snapshot(State s) {
    return new DocumentSnapshot(
        s.file.toUri(), s.revision, s.text, Files.isWritable(s.file), !s.text.equals(s.saved));
  }

  /** One editor's handle to shared document state and history. */
  private final class Handle implements DocumentSession {

    /**
     * Opens one editor handle to the shared document state.
     *
     * @param s shared state of the local document
     */
    Handle(State s) {
      this.s = s;
    }

    /** S used by handle. */
    private final State s;
    /** Whether closed applies. */
    private volatile boolean closed;

    /**
     * Executes document work against the shared file state.
     *
     * @param <T> type of value produced or consumed
     * @param action operation to execute on the required thread
     * @return stage completed with the work result, or exceptionally if cancelled or superseded
     */
    private <T> CompletionStage<T> run(Callable<T> action) {
      return submit(
          () -> {
            if (closed) throw new IllegalStateException("Document handle closed");
            return action.call();
          });
    }

    /**
     * Captures the current text, revision and editability of the file.
     *
     * @return stage completed with the document revision after the host operation
     */
    public CompletionStage<DocumentSnapshot> snapshot() {
      return run(
          () -> {
            refresh(s);
            return FileDocuments.snapshot(s);
          });
    }

    /**
     * Applies the requested change to the current source revision.
     *
     * @param edits ordered source replacements for one host undo command
     * @return stage completed with the document revision after the host operation
     */
    public CompletionStage<DocumentSnapshot> apply(EditBatch edits) {
      return run(
          () -> {
            refresh(s);
            String updated = edits.applyTo(FileDocuments.snapshot(s));
            if (!updated.equals(s.text)) {
              s.undo.push(s.text);
              s.redo.clear();
              s.text = updated;
              s.revision++;
              changes.forEach(listener -> listener.accept(s.file.toUri()));
            }
            return FileDocuments.snapshot(s);
          });
    }

    /**
     * Restores the previous host document revision.
     *
     * @return stage completed with the document revision after the host operation
     */
    public CompletionStage<DocumentSnapshot> undo() {
      return history(s.undo, s.redo);
    }

    /**
     * Reapplies the document edit most recently undone.
     *
     * @return stage completed with the document revision after the host operation
     */
    public CompletionStage<DocumentSnapshot> redo() {
      return history(s.redo, s.undo);
    }

    /**
     * Moves the host document through its undo or redo history.
     *
     * @param from history stack containing the revision to restore
     * @param to history stack receiving the revision being replaced
     * @return stage completed with the document revision restored from history
     */
    private CompletionStage<DocumentSnapshot> history(
        ArrayDeque<String> from, ArrayDeque<String> to) {
      return run(
          () -> {
            if (!Files.isWritable(s.file)) throw new IllegalStateException("Read-only document");
            if (!from.isEmpty()) {
              to.push(s.text);
              s.text = from.pop();
              s.revision++;
              changes.forEach(listener -> listener.accept(s.file.toUri()));
            }
            return FileDocuments.snapshot(s);
          });
    }

    /**
     * Writes the current draft through its document owner.
     *
     * @param revision document revision against which the operation is applied
     * @return stage completed with the document revision after the host operation
     */
    public CompletionStage<DocumentSnapshot> save(long revision) {
      return run(
          () -> {
            if (s.revision != revision) throw new ConcurrentModificationException("Stale save");
            if (!Files.isWritable(s.file)) throw new IllegalStateException("Read-only document");
            if (!Files.readString(s.file).equals(s.saved))
              throw new ConcurrentModificationException("External change; draft retained");
            Path temp = Files.createTempFile(s.file.getParent(), "designer-save-", ".tmp");
            try {
              Files.writeString(temp, s.text);
              if (Files.getFileAttributeView(
                      s.file, java.nio.file.attribute.PosixFileAttributeView.class)
                  != null) {
                Files.setPosixFilePermissions(temp, Files.getPosixFilePermissions(s.file));
              }
              if (!Files.readString(s.file).equals(s.saved))
                throw new ConcurrentModificationException("External change; draft retained");
              Files.move(
                  temp,
                  s.file,
                  StandardCopyOption.ATOMIC_MOVE,
                  StandardCopyOption.REPLACE_EXISTING);
            } finally {
              Files.deleteIfExists(temp);
            }
            s.saved = s.text;
            saves.forEach(listener -> listener.accept(s.file.toUri()));
            return FileDocuments.snapshot(s);
          });
    }

    /** Releases resources owned by this instance. */
    public void close() {
      closed = true;
    }
  }

  /** Releases resources owned by this instance. */
  public void close() {
    executor.shutdown();
  }
}
