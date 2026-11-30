package de.neitzel.fxdesigner.intellij;

import com.intellij.openapi.application.*;
import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.command.undo.UndoManager;
import com.intellij.openapi.editor.*;
import com.intellij.openapi.editor.event.*;
import com.intellij.openapi.fileEditor.*;
import com.intellij.openapi.fileEditor.impl.text.TextEditorProvider;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Disposer;
import com.intellij.openapi.vfs.*;
import de.neitzel.fxdesigner.contracts.*;
import de.neitzel.fxdesigner.host.*;
import java.net.URI;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Adapts actual IntelliJ Documents and native commands/history; never creates a competing undo
 * store.
 */
public final class IntellijDocuments implements HostServices.Documents, AutoCloseable {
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

  /** Project owning the resources. */
  private final Project project;
  /** Scope that releases resources when the host editor closes. */
  private final com.intellij.openapi.Disposable lifetime;
  /** States retained for IntelliJ documents. */
  private final Map<Path, State> states = new HashMap<>();
  /** Handles retained for IntelliJ documents. */
  private final Set<Handle> handles = new HashSet<>();
  /** Whether closed applies. */
  private boolean closed;

  /** State for IntelliJ documents. */
  private static final class State {

    /** Creates an instance of {@code State}. */
    private State() {}

    /** File read or updated by the operation. */
    VirtualFile file;
    /** Source document involved in the operation. */
    Document document;
    /** Last observed on-disk source used to detect external changes. */
    String disk;
    /** Document revision against which the operation is applied. */
    AtomicLong revision = new AtomicLong();
  }

  /**
   * Initializes IntelliJ documents with project.
   *
   * @param project project owning the resources
   */
  public IntellijDocuments(Project project) {
    this.project = Objects.requireNonNull(project);
    lifetime = this::disposeResources;
    Disposer.register(project, lifetime);
    ApplicationManager.getApplication()
        .getMessageBus()
        .connect(lifetime)
        .subscribe(
            com.intellij.openapi.fileEditor.FileDocumentManagerListener.TOPIC,
            new com.intellij.openapi.fileEditor.FileDocumentManagerListener() {
              public void afterDocumentSaved(Document document) {
                // A native save can queue physical I/O. Record the accepted version now;
                // subsequent NIO reads must flush that file before comparing disk contents.
                for (var state : states.values())
                  if (state.document == document) state.disk = document.getText();
                var file = FileDocumentManager.getInstance().getFile(document);
                if (file != null && file.isInLocalFileSystem())
                  saves.forEach(listener -> listener.accept(canonicalUri(file)));
              }
            });
    EditorFactory.getInstance()
        .getEventMulticaster()
        .addDocumentListener(
            new DocumentListener() {
              public void documentChanged(DocumentEvent event) {
                var file = FileDocumentManager.getInstance().getFile(event.getDocument());
                if (file != null && file.isInLocalFileSystem())
                  changes.forEach(listener -> listener.accept(canonicalUri(file)));
              }
            },
            lifetime);
  }

  /**
   * Runs the supplied operation on the IntelliJ event dispatch thread.
   *
   * @param <T> type of value produced or consumed
   * @param action operation to execute on the required thread
   * @return stage completed with the work result, or exceptionally if cancelled or superseded
   */
  private <T> CompletionStage<T> edt(Callable<T> action) {
    var future = new CompletableFuture<T>();
    Runnable task =
        () ->
            WriteIntentReadAction.run(
                () -> {
                  try {
                    if (closed || project.isDisposed() || Disposer.isDisposed(lifetime))
                      throw new IllegalStateException("Designer host disposed");
                    future.complete(action.call());
                  } catch (Throwable e) {
                    future.completeExceptionally(e);
                  }
                });
    if (ApplicationManager.getApplication().isDispatchThread()) task.run();
    else ApplicationManager.getApplication().invokeLater(task, ModalityState.nonModal());
    return future;
  }

  /**
   * Creates a new editable source through the IDE document service.
   *
   * @param uri document resource identifier
   * @param text text to read or replace
   * @return stage completed with the opened document session
   */
  public CompletionStage<DocumentSession> create(URI uri, String text) {
    return edt(() -> {
          Files.writeString(
              Path.of(uri), text, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
          return uri;
        })
        .thenCompose(this::open);
  }

  /**
   * Acquires a handle to a shared IntelliJ document.
   *
   * @param uri document resource identifier
   * @return stage completed with the opened document session
   */
  public CompletionStage<DocumentSession> open(URI uri) {
    return edt(
        () -> {
          Path supplied = Path.of(uri).toAbsolutePath().normalize();
          Path path = supplied.toRealPath();
          State state = states.get(path);
          if (state == null) {
            state = new State();
            state.file = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(supplied);
            if (state.file == null) throw new IllegalArgumentException("Missing file: " + path);
            state.document = FileDocumentManager.getInstance().getDocument(state.file);
            if (state.document == null) throw new IllegalArgumentException("Not a text document");
            com.intellij.openapi.vfs.newvfs.ManagingFS.getInstance()
                .flushPendingUpdates(state.file);
            state.disk = Files.readString(path);
            var observed = state;
            state.document.addDocumentListener(
                new DocumentListener() {
                  @Override
                  public void documentChanged(DocumentEvent e) {
                    observed.revision.incrementAndGet();
                  }
                },
                lifetime);
            states.put(path, state);
          }
          var handle = new Handle(state);
          handles.add(handle);
          return handle;
        });
  }

  /**
   * Collects the revisions currently owned by the host.
   *
   * @return stage completed with the snapshots observed by the host
   */
  public CompletionStage<List<DocumentSnapshot>> snapshots() {
    return edt(
        () -> {
          unsaved().toCompletableFuture().join();
          for (var file : FileEditorManager.getInstance(project).getOpenFiles())
            if (file.isInLocalFileSystem() && "fxml".equalsIgnoreCase(file.getExtension()))
              open(Path.of(file.getPath()).toUri()).toCompletableFuture().join().close();
          return states.values().stream().map(this::snapshot).toList();
        });
  }

  /**
   * Reports host-owned drafts with unsaved changes.
   *
   * @return stage completed with the snapshots observed by the host
   */
  public CompletionStage<List<DocumentSnapshot>> unsaved() {
    return edt(
        () -> {
          var result = new ArrayList<DocumentSnapshot>();
          var manager = FileDocumentManager.getInstance();
          for (var document : manager.getUnsavedDocuments()) {
            var file = manager.getFile(document);
            if (file == null || !file.isInLocalFileSystem()) continue;
            var handle =
                (Handle) open(Path.of(file.getPath()).toUri()).toCompletableFuture().join();
            try {
              result.add(snapshot(handle.s));
            } finally {
              handle.release();
            }
          }
          return List.copyOf(result);
        });
  }

  /**
   * Resolves a VirtualFile to the URI used as its document-session key.
   *
   * @param file IntelliJ virtual file backing the editor
   * @return a VirtualFile to the URI used as its document-session key
   */
  private static URI canonicalUri(VirtualFile file) {
    try {
      return Path.of(file.getPath()).toRealPath().toUri();
    } catch (java.io.IOException e) {
      return Path.of(file.getPath()).toAbsolutePath().normalize().toUri();
    }
  }

  /**
   * Reloads an externally changed source only while its IDE draft is clean.
   *
   * @param s document state shared by open handles
   * @throws java.io.IOException if the externally modified backing source cannot be reloaded
   */
  private void refreshClean(State s) throws java.io.IOException {
    var manager = FileDocumentManager.getInstance();
    if (manager.isDocumentUnsaved(s.document)) return;
    com.intellij.openapi.vfs.newvfs.ManagingFS.getInstance().flushPendingUpdates(s.file);
    String disk = Files.readString(Path.of(s.file.getPath()));
    if (disk.equals(s.document.getText())) {
      s.disk = disk; // Native autosave already persisted this revision; do not reload it.
      return;
    }
    if (!disk.equals(s.disk)) {
      s.file.refresh(false, false);
      manager.reloadFromDisk(s.document);
      s.disk = disk;
    }
  }

  /**
   * Reads the document text, revision and editability from the IDE.
   *
   * @param s document state shared by open handles
   * @return captured state used by this operation
   */
  private DocumentSnapshot snapshot(State s) {
    return new DocumentSnapshot(
        canonicalUri(s.file),
        s.revision.get(),
        s.document.getText(),
        s.document.isWritable() && s.file.isWritable(),
        FileDocumentManager.getInstance().isDocumentUnsaved(s.document));
  }

  /** One editor's handle to shared document state and history. */
  private final class Handle implements DocumentSession {

    /**
     * Opens one editor handle to the shared document state.
     *
     * @param s shared state of the IDE document
     */
    Handle(State s) {
      this.s = s;
    }

    /** S used by handle. */
    private final State s;
    /** Whether released applies. */
    private boolean released;
    /** Editor receiving the operation. */
    private Editor editor;

    /**
     * Dispatches document work through the appropriate IDE thread.
     *
     * @param <T> type of value produced or consumed
     * @param action operation to execute on the required thread
     * @return stage completed with the work result, or exceptionally if cancelled or superseded
     */
    private <T> CompletionStage<T> run(Callable<T> action) {
      return edt(
          () -> {
            if (released) throw new IllegalStateException("Document handle closed");
            return action.call();
          });
    }

    /**
     * Reads the document text, revision and editability from the IDE.
     *
     * @return stage completed with the document revision after the host operation
     */
    public CompletionStage<DocumentSnapshot> snapshot() {
      return run(
          () -> {
            refreshClean(s);
            return IntellijDocuments.this.snapshot(s);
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
            refreshClean(s);
            edits.applyTo(IntellijDocuments.this.snapshot(s));
            var ranges = new ArrayList<>(edits.replacements());
            ranges.sort(Comparator.comparingInt(EditBatch.Replacement::start));
            Collections.reverse(ranges);
            WriteCommandAction.runWriteCommandAction(
                project,
                edits.name(),
                java.util.UUID.randomUUID().toString(),
                () -> {
                  for (var range : ranges)
                    s.document.replaceString(range.start(), range.end(), range.text());
                });
            return IntellijDocuments.this.snapshot(s);
          });
    }

    /**
     * Restores the previous host document revision.
     *
     * @return stage completed with the document revision after the host operation
     */
    public CompletionStage<DocumentSnapshot> undo() {
      return history(false);
    }

    /**
     * Reapplies the document edit most recently undone.
     *
     * @return stage completed with the document revision after the host operation
     */
    public CompletionStage<DocumentSnapshot> redo() {
      return history(true);
    }

    /**
     * Moves the host document through its undo or redo history.
     *
     * @param redo whether redo applies
     * @return stage completed with the document revision restored from history
     */
    private CompletionStage<DocumentSnapshot> history(boolean redo) {
      return run(
          () -> {
            if (!s.document.isWritable() || !s.file.isWritable())
              throw new IllegalStateException("Read-only document");
            if (editor == null)
              editor = EditorFactory.getInstance().createEditor(s.document, project);
            var textEditor = TextEditorProvider.getInstance().getTextEditor(editor);
            var undo = UndoManager.getInstance(project);
            if (redo) {
              if (undo.isRedoAvailable(textEditor)) undo.redo(textEditor);
            } else if (undo.isUndoAvailable(textEditor)) undo.undo(textEditor);
            return IntellijDocuments.this.snapshot(s);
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
            if (s.revision.get() != revision)
              throw new ConcurrentModificationException("Stale save");
            if (!s.document.isWritable() || !s.file.isWritable())
              throw new IllegalStateException("Read-only document");
            Path file = Path.of(s.file.getPath());
            com.intellij.openapi.vfs.newvfs.ManagingFS.getInstance().flushPendingUpdates(s.file);
            String onDisk = Files.readString(file);
            if (!FileDocumentManager.getInstance().isDocumentUnsaved(s.document)
                && onDisk.equals(s.document.getText())) {
              s.disk = onDisk;
              return IntellijDocuments.this.snapshot(s);
            }
            if (!onDisk.equals(s.disk))
              throw new ConcurrentModificationException("External change; draft retained");
            FileDocumentManager.getInstance().saveDocument(s.document);
            if (FileDocumentManager.getInstance().isDocumentUnsaved(s.document))
              throw new IllegalStateException("IDE did not save document");
            // FileDocumentManager may mark the Document clean before its asynchronous
            // VFS write reaches disk. Our completion promises persistence to NIO consumers.
            com.intellij.openapi.vfs.newvfs.ManagingFS.getInstance().flushPendingUpdates(s.file);
            s.disk = Files.readString(file);
            return IntellijDocuments.this.snapshot(s);
          });
    }

    /** Releases one handle to the IDE-owned draft. */
    private void release() {
      if (released) return;
      released = true;
      if (editor != null) EditorFactory.getInstance().releaseEditor(editor);
      handles.remove(this);
    }

    /** Releases resources owned by this instance. */
    public void close() {
      edt(
          () -> {
            release();
            return null;
          });
    }
  }

  /** Releases the resources owned by this document or project. */
  private void disposeResources() {
    for (var h : List.copyOf(handles)) h.release();
    closed = true;
    states.clear();
  }

  /** Releases resources owned by this instance. */
  public void close() {
    edt(
        () -> {
          Disposer.dispose(lifetime);
          return null;
        });
  }
}
