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
  record Publication(
      String owner,
      VirtualFile file,
      Document document,
      long stamp,
      List<Diagnostic> diagnostics,
      Consumer<QuickFix> apply) {}

  private final Map<String, Publication> owners = new ConcurrentHashMap<>();
  private final Project project;

  public DiagnosticAnnotations(Project project) {
    this.project = project;
  }

  static DiagnosticAnnotations get(Project project) {
    return project.getService(DiagnosticAnnotations.class);
  }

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

  void clear(String owner) {
    var old = owners.remove(owner);
    if (old != null) restart(old.file());
  }

  private void restart(VirtualFile file) {
    if (project.isDisposed() || !file.isValid()) return;
    var psi = PsiManager.getInstance(project).findFile(file);
    if (psi != null) DaemonCodeAnalyzer.getInstance(project).restart(psi);
  }

  List<Publication> current(PsiFile file) {
    return owners.values().stream()
        .filter(p -> p.file().equals(file.getVirtualFile()) && current(p))
        .toList();
  }

  boolean current(Publication p) {
    return owners.get(p.owner()) == p
        && p.file().isValid()
        && p.document().getModificationStamp() == p.stamp();
  }

  boolean available(Publication p, QuickFix fix) {
    return current(p)
        && p.document().isWritable()
        && p.file().isWritable()
        && p.diagnostics().stream().anyMatch(d -> d.fixes().contains(fix));
  }
}
