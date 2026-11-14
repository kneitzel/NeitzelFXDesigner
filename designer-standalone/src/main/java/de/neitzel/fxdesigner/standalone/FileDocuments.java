package de.neitzel.fxdesigner.standalone;

import de.neitzel.fxdesigner.contracts.*;
import de.neitzel.fxdesigner.host.*;
import java.net.URI;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;

/**
 * Standalone draft store with shared per-file history; all IO/history operations are serialized off
 * UI threads.
 */
public final class FileDocuments implements HostServices.Documents, AutoCloseable {
  private final ExecutorService executor =
      Executors.newSingleThreadExecutor(Thread.ofVirtual().factory());
  private final java.util.concurrent.CopyOnWriteArrayList<java.util.function.Consumer<URI>>
      changes = new java.util.concurrent.CopyOnWriteArrayList<>();

  private final java.util.List<java.util.function.Consumer<URI>> saves =
      new java.util.concurrent.CopyOnWriteArrayList<>();

  public AutoCloseable onSave(java.util.function.Consumer<URI> listener) {
    saves.add(listener);
    return () -> saves.remove(listener);
  }

  public AutoCloseable onChange(java.util.function.Consumer<URI> listener) {
    changes.add(listener);
    return () -> changes.remove(listener);
  }

  private final Map<Path, State> documents = new HashMap<>();

  private static final class State {
    Path file;
    String text, saved;
    long revision;
    ArrayDeque<String> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
  }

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

  public CompletionStage<DocumentSession> create(URI uri, String text) {
    return submit(
            () -> {
              Files.writeString(
                  Path.of(uri), text, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
              return uri;
            })
        .thenCompose(this::open);
  }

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

  public CompletionStage<List<DocumentSnapshot>> snapshots() {
    return submit(
        () -> {
          for (State s : documents.values()) refresh(s);
          return documents.values().stream().map(FileDocuments::snapshot).toList();
        });
  }

  public CompletionStage<List<DocumentSnapshot>> unsaved() {
    return submit(
        () ->
            documents.values().stream()
                .map(FileDocuments::snapshot)
                .filter(DocumentSnapshot::dirty)
                .toList());
  }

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

  private static DocumentSnapshot snapshot(State s) {
    return new DocumentSnapshot(
        s.file.toUri(), s.revision, s.text, Files.isWritable(s.file), !s.text.equals(s.saved));
  }

  @RequiredArgsConstructor(access = AccessLevel.PACKAGE)
  private final class Handle implements DocumentSession {
    private final State s;
    private volatile boolean closed;

    private <T> CompletionStage<T> run(Callable<T> action) {
      return submit(
          () -> {
            if (closed) throw new IllegalStateException("Document handle closed");
            return action.call();
          });
    }

    public CompletionStage<DocumentSnapshot> snapshot() {
      return run(
          () -> {
            refresh(s);
            return FileDocuments.snapshot(s);
          });
    }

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

    public CompletionStage<DocumentSnapshot> undo() {
      return history(s.undo, s.redo);
    }

    public CompletionStage<DocumentSnapshot> redo() {
      return history(s.redo, s.undo);
    }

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

    public void close() {
      closed = true;
    }
  }

  public void close() {
    executor.shutdown();
  }
}
