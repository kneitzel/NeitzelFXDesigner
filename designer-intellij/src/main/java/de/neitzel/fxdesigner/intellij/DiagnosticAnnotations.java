package de.neitzel.fxdesigner.intellij;

import com.intellij.codeInsight.daemon.DaemonCodeAnalyzer;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.*;
import de.neitzel.fxdesigner.host.HostServices.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** Current published evidence only; annotators never build or execute target application code. */
@Service(Service.Level.PROJECT)
public final class DiagnosticAnnotations {

  /**
   * Creates the annotation service for the supplied project.
   *
   * @param project IntelliJ project containing the annotated FXML
   */
  public DiagnosticAnnotations(Project project) {
    this.project = project;
  }

  /**
   * Revision-stamped IDE diagnostics owned by a particular editor.
   *
   * @param owner object responsible for the associated state
   * @param file IntelliJ virtual file backing the editor
   * @param document IDE document or parsed source used by this operation
   * @param stamp document modification stamp used to reject stale diagnostics
   * @param diagnostics problems available for display or navigation
   * @param apply callback that commits an accepted change
   */
  record Publication(
      String owner,
      VirtualFile file,
      Document document,
      long stamp,
      List<Diagnostic> diagnostics,
      Consumer<QuickFix> apply) {}

  /** Owners retained for diagnostic annotations. */
  private final Map<String, Publication> owners = new ConcurrentHashMap<>();
  /** Project owning the resources. */
  private final Project project;

  /**
   * Looks up the stored diagnostic publication for the requested file.
   *
   * @param project project owning the resources
   * @return resulting diagnostic annotations
   */
  static DiagnosticAnnotations get(Project project) {
    return project.getService(DiagnosticAnnotations.class);
  }

  /**
   * Replaces published diagnostics for the owning file and revision.
   *
   * @param owner object responsible for the associated state
   * @param file IntelliJ virtual file backing the editor
   * @param document IDE document or parsed source used by this operation
   * @param diagnostics problems available for display or navigation
   * @param apply callback that commits an accepted change
   */
  void replace(
      String owner,
      VirtualFile file,
      Document document,
      List<Diagnostic> diagnostics,
      Consumer<QuickFix> apply) {
    clear(owner);
    owners.put(
        owner,
        new Publication(
            owner,
            file,
            document,
            document.getModificationStamp(),
            List.copyOf(diagnostics),
            apply));
    restart(file);
  }

  /**
   * Withdraws annotations for the owning editor.
   *
   * @param owner object responsible for the associated state
   */
  void clear(String owner) {
    var old = owners.remove(owner);
    if (old != null) restart(old.file());
  }

  /**
   * Requests that the IDE daemon re-evaluate the file's annotations.
   *
   * @param file IntelliJ virtual file backing the editor
   */
  private void restart(VirtualFile file) {
    if (project.isDisposed() || !file.isValid()) return;
    var psi = PsiManager.getInstance(project).findFile(file);
    if (psi != null) DaemonCodeAnalyzer.getInstance(project).restart(psi);
  }

  /**
   * Checks that the publication still matches the IDE document revision.
   *
   * @param file file read or updated by the operation
   * @return state observed at the time of the operation
   */
  List<Publication> current(PsiFile file) {
    return owners.values().stream()
        .filter(p -> p.file().equals(file.getVirtualFile()) && current(p))
        .toList();
  }

  /**
   * Checks that the publication still matches the IDE document revision.
   *
   * @param p instance of {@code Publication} used for current
   * @return whether the current condition holds
   */
  boolean current(Publication p) {
    return owners.get(p.owner()) == p
        && p.file().isValid()
        && p.document().getModificationStamp() == p.stamp();
  }

  /**
   * Checks whether the published fix is still applicable to the current draft.
   *
   * @param p instance of {@code Publication} used for available
   * @param fix quick fix
   * @return whether the available condition holds
   */
  boolean available(Publication p, QuickFix fix) {
    return current(p)
        && p.document().isWritable()
        && p.file().isWritable()
        && p.diagnostics().stream().anyMatch(d -> d.fixes().contains(fix));
  }
}
