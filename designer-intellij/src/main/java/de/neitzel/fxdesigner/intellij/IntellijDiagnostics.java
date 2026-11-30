package de.neitzel.fxdesigner.intellij;

import com.intellij.analysis.problemsView.*;
import com.intellij.openapi.application.*;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.*;
import de.neitzel.fxdesigner.contracts.DocumentSnapshot;
import de.neitzel.fxdesigner.host.HostServices;
import java.nio.file.Path;
import java.util.*;
import lombok.Getter;

/** Publishes only current FXML evidence to the IDE's existing Problems collector. */
final class IntellijDiagnostics
    implements HostServices.Diagnostics, ProblemsProvider, AutoCloseable {

  /**
   * Publishes diagnostics for one IntelliJ project.
   *
   * @param project IntelliJ project owning the Problems provider
   * @param output host sink receiving the same reports
   */
  IntellijDiagnostics(Project project, HostServices.Diagnostics output) {
    this.project = project;
    this.output = output;
  }

  /** IntelliJ project that owns this Problems provider. */
  @Getter
  private final Project project;
  /** Host diagnostics sink receiving the same evidence as the IntelliJ Problems collector. */
  private final HostServices.Diagnostics output;
  /** Currently published problems per producer, accessed on the IntelliJ event dispatch thread. */
  private final Map<String, List<Problem>> owned = new HashMap<>(); // EDT only
  /** Set when the editor releases this provider and further updates must be ignored. */
  private volatile boolean closed;

  /** {@inheritDoc} */
  @Override
  public void report(HostServices.Diagnostic d) {
    output.report(d);
  }

  /**
   * Runs the supplied operation on the IntelliJ event dispatch thread.
   *
   * @param action operation to execute on the required thread
   */
  private void edt(Runnable action) {
    ApplicationManager.getApplication()
        .invokeLater(
            () -> {
              if (!project.isDisposed()) WriteIntentReadAction.run(action);
            });
  }

  /** {@inheritDoc} */
  @Override
  public void replace(
      String owner,
      DocumentSnapshot source,
      String context,
      List<HostServices.Diagnostic> diagnostics) {
    replace(owner, source, context, diagnostics, fix -> {});
  }

  /** {@inheritDoc} */
  @Override
  public void replace(
      String owner,
      DocumentSnapshot source,
      String context,
      List<HostServices.Diagnostic> diagnostics,
      java.util.function.Consumer<HostServices.QuickFix> apply) {
    var captured = List.copyOf(diagnostics);
    edt(
        () -> {
          remove(owner);
          if (closed) return;
          var file =
              LocalFileSystem.getInstance().refreshAndFindFileByNioFile(Path.of(source.document()));
          if (file == null) return;
          var document = FileDocumentManager.getInstance().getDocument(file);
          if (document == null || !document.getText().equals(source.text())) return;
          var entries = new ArrayList<Problem>();
          for (var d : captured) {
            if (d.location().isEmpty() || !d.location().get().document().equals(source.document()))
              continue;
            int offset = Math.min(d.location().get().offset(), document.getTextLength());
            int line = document.getLineNumber(offset),
                column = offset - document.getLineStartOffset(line);
            var p = new Entry(this, owner, file, line, column, d, context);
            entries.add(p);
            ProblemsCollector.getInstance(project).problemAppeared(p);
          }
          owned.put(owner, entries);
          DiagnosticAnnotations.get(project).replace(owner, file, document, captured, apply);
        });
  }

  /** {@inheritDoc} */
  @Override
  public void clear(String owner) {
    edt(() -> remove(owner));
  }

  /**
   * Withdraws diagnostics no longer owned by the editor.
   *
   * @param owner object responsible for the associated state
   */
  private void remove(String owner) {
    DiagnosticAnnotations.get(project).clear(owner);
    var old = owned.remove(owner);
    if (old != null) old.forEach(ProblemsCollector.getInstance(project)::problemDisappeared);
  }

  /** {@inheritDoc} */
  @Override
  public void close() {
    closed = true;
    edt(() -> new ArrayList<>(owned.keySet()).forEach(this::remove));
  }

  /** {@inheritDoc} */
  @Override
  public void dispose() {
    close();
  }

  /**
   * One model entry displayed in the Spring fixture's book view.
   *
   * @param provider preview provider selected for the application
   * @param owner object responsible for the associated state
   * @param file IntelliJ virtual file backing the editor
   * @param line output line emitted by the running process
   * @param column column to inspect or edit
   * @param diagnostic problem and source location reported to the user
   * @param context designer configuration context
   */
  private record Entry(
      ProblemsProvider provider,
      String owner,
      VirtualFile file,
      int line,
      int column,
      HostServices.Diagnostic diagnostic,
      String context)
      implements FileProblem {
    /** {@inheritDoc} */
    @Override
    public ProblemsProvider getProvider() {
      return provider;
    }

    /** {@inheritDoc} */
    @Override
    public VirtualFile getFile() {
      return file;
    }

    /** {@inheritDoc} */
    @Override
    public int getLine() {
      return line;
    }

    /** {@inheritDoc} */
    @Override
    public int getColumn() {
      return column;
    }

    /** {@inheritDoc} */
    @Override
    public String getText() {
      return diagnostic.severity() + ": " + diagnostic.message();
    }

    /** {@inheritDoc} */
    @Override
    public String getGroup() {
      return "Neitzel FX Designer";
    }

    /** {@inheritDoc} */
    @Override
    public String getDescription() {
      return diagnostic.operation() + " · " + context;
    }

    /** {@inheritDoc} */
    @Override
    public javax.swing.Icon getIcon() {
      return switch (diagnostic.severity()) {
        case ERROR -> com.intellij.icons.AllIcons.General.Error;
        case WARNING -> com.intellij.icons.AllIcons.General.Warning;
        case INFO -> com.intellij.icons.AllIcons.General.Information;
      };
    }
  }
}
