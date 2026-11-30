package de.neitzel.fxdesigner.intellij;

import com.intellij.codeInsight.daemon.impl.AnnotationHolderImpl;
import com.intellij.codeInsight.intention.IntentionAction;
import com.intellij.lang.annotation.AnnotationSession;
import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.psi.PsiDocumentManager;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import de.neitzel.fxdesigner.contracts.EditBatch.Replacement;
import de.neitzel.fxdesigner.host.HostServices.*;
import java.util.*;

/** Verifies diagnostic annotator behavior in the IntelliJ host. */
public final class DiagnosticAnnotatorTest extends BasePlatformTestCase {

  /** Creates the DiagnosticAnnotatorTest fixture. */
  public DiagnosticAnnotatorTest() {}

  /** Verifies that test ranges actions and stale or closed evidence. */
  public void testRangesActionsAndStaleOrClosedEvidence() {
    var file = myFixture.configureByText("View.fxml", "<VBox direction='bad'/>");
    var document = myFixture.getEditor().getDocument();
    var store = DiagnosticAnnotations.get(getProject());
    int at = document.getText().indexOf("bad");
    var fix = new QuickFix("Set direction", List.of(new Replacement(at, at + 3, "view")));
    var d =
        new Diagnostic(
            "FXML",
            Severity.ERROR,
            "Invalid direction",
            Optional.of(new Location(java.net.URI.create(file.getVirtualFile().getUrl()), at)),
            Optional.of(new SourceRange(at, at + 3)),
            List.of(fix));
    var invoked = new java.util.concurrent.atomic.AtomicInteger();
    store.replace(
        "one", file.getVirtualFile(), document, List.of(d), f -> invoked.incrementAndGet());
    var holder = new AnnotationHolderImpl(new AnnotationSession(file), false);
    holder.runAnnotatorWithContext(file, new DiagnosticAnnotator());
    assertEquals(1, holder.size());
    assertEquals(at, holder.getFirst().getStartOffset());
    assertEquals(at + 3, holder.getFirst().getEndOffset());
    IntentionAction action = holder.getFirst().getQuickFixes().getFirst().quickFix;
    assertTrue(action.isAvailable(getProject(), myFixture.getEditor(), file));
    action.invoke(getProject(), myFixture.getEditor(), file);
    assertEquals(1, invoked.get());
    WriteCommandAction.runWriteCommandAction(getProject(), () -> document.insertString(0, " "));
    PsiDocumentManager.getInstance(getProject()).commitAllDocuments();
    assertFalse(action.isAvailable(getProject(), myFixture.getEditor(), file));
    action.invoke(getProject(), myFixture.getEditor(), file);
    assertEquals(1, invoked.get());
    holder = new AnnotationHolderImpl(new AnnotationSession(file), false);
    holder.runAnnotatorWithContext(file, new DiagnosticAnnotator());
    assertTrue(holder.isEmpty());
    store.clear("one");
    assertFalse(action.isAvailable(getProject(), myFixture.getEditor(), file));
  }

  /** Verifies that test identical owners and read only actions are independent. */
  public void testIdenticalOwnersAndReadOnlyActionsAreIndependent() {
    var file = myFixture.configureByText("Other.fxml", "<VBox/>");
    var document = myFixture.getEditor().getDocument();
    var store = DiagnosticAnnotations.get(getProject());
    var fix = new QuickFix("Remove", List.of(new Replacement(0, 7, "")));
    var d =
        new Diagnostic(
            "FXML",
            Severity.WARNING,
            "warning",
            Optional.of(new Location(java.net.URI.create(file.getVirtualFile().getUrl()), 0)),
            Optional.of(new SourceRange(0, 7)),
            List.of(fix));
    store.replace("one", file.getVirtualFile(), document, List.of(d), f -> {});
    store.replace("two", file.getVirtualFile(), document, List.of(d), f -> {});
    store.clear("one");
    assertEquals(1, store.current(file).size());
    var p = store.current(file).getFirst();
    document.setReadOnly(true);
    assertFalse(store.available(p, fix));
    document.setReadOnly(false);
    store.clear("two");
    assertTrue(store.current(file).isEmpty());
  }
}
