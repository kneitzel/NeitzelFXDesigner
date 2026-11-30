package de.neitzel.fxdesigner.intellij;

import com.intellij.codeInsight.intention.IntentionAction;
import com.intellij.lang.annotation.*;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.TextRange;
import com.intellij.psi.*;
import de.neitzel.fxdesigner.host.HostServices.*;

/** Native XML error highlighting and Alt+Enter actions from shared diagnostics. */
public final class DiagnosticAnnotator implements Annotator {

  /** Creates an instance of {@code DiagnosticAnnotator}. */
  public DiagnosticAnnotator() {}

  /** {@inheritDoc} */
  @Override
  public void annotate(PsiElement element, AnnotationHolder holder) {
    if (!(element instanceof PsiFile file) || !file.getName().endsWith(".fxml")) return;
    var store = DiagnosticAnnotations.get(file.getProject());
    for (var publication : store.current(file))
      for (var d : publication.diagnostics()) {
        if (d.range().isEmpty() || d.location().isEmpty()) continue;
        var r = d.range().get();
        if (r.end() > file.getTextLength()) continue;
        var severity =
            switch (d.severity()) {
              case ERROR -> HighlightSeverity.ERROR;
              case WARNING -> HighlightSeverity.WARNING;
              case INFO -> HighlightSeverity.INFORMATION;
            };
        var builder =
            holder.newAnnotation(severity, d.message()).range(new TextRange(r.start(), r.end()));
        for (var fix : d.fixes()) builder.withFix(new Fix(store, publication, fix));
        builder.create();
      }
  }

  /**
   * Fix for diagnostic annotator carrying store, publication and fix.
   *
   * @param store storage service retaining the captured state
   * @param publication diagnostics published for one document revision
   * @param fix quick fix
   */
  private record Fix(
      DiagnosticAnnotations store, DiagnosticAnnotations.Publication publication, QuickFix fix)
      implements IntentionAction {
    /** {@inheritDoc} */
    @Override
    public String getText() {
      return fix.label();
    }

    /** {@inheritDoc} */
    @Override
    public String getFamilyName() {
      return "Neitzel FX Designer diagnostic fixes";
    }

    /** {@inheritDoc} */
    @Override
    public boolean isAvailable(Project project, Editor editor, PsiFile file) {
      return !project.isDisposed()
          && file != null
          && publication.file().equals(file.getVirtualFile())
          && store.available(publication, fix);
    }

    /** {@inheritDoc} */
    @Override
    public void invoke(Project project, Editor editor, PsiFile file) {
      if (isAvailable(project, editor, file)) publication.apply().accept(fix);
    }

    /** {@inheritDoc} */
    @Override
    public boolean startInWriteAction() {
      return false;
    }
  }
}
