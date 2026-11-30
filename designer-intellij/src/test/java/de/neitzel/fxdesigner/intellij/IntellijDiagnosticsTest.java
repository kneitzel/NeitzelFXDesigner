package de.neitzel.fxdesigner.intellij;

import com.intellij.analysis.problemsView.*;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import de.neitzel.fxdesigner.contracts.DocumentSnapshot;
import de.neitzel.fxdesigner.host.HostServices.*;
import java.nio.file.*;
import java.util.*;

/** Verifies IntelliJ diagnostics behavior in the IntelliJ host. */
public final class IntellijDiagnosticsTest extends BasePlatformTestCase {

  /** Creates the IntellijDiagnosticsTest fixture. */
  public IntellijDiagnosticsTest() {}

  /**
   * Waits until the IDE publishes the expected diagnostic state.
   *
   * @param ready readiness state or notification to observe
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private void until(java.util.function.BooleanSupplier ready) throws Exception {
    long end = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(10);
    while (!ready.getAsBoolean() && System.nanoTime() < end) {
      com.intellij.testFramework.PlatformTestUtil.dispatchAllEventsInIdeEventQueue();
      Thread.sleep(10);
    }
    assertTrue(ready.getAsBoolean());
  }

  /**
   * Verifies that test replacement isolation stale rejection and close.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  public void testReplacementIsolationStaleRejectionAndClose() throws Exception {
    Path path = Files.createTempFile("designer-problems-", ".fxml");
    Files.writeString(path, "<VBox>\n<Label/>\n</VBox>");
    com.intellij.openapi.vfs.newvfs.impl.VfsRootAccess.allowRootAccess(
        getTestRootDisposable(), path.toRealPath().toString());
    var file = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(path);
    var collector = ProblemsCollector.getInstance(getProject());
    var publisher = new IntellijDiagnostics(getProject(), d -> {});
    try {
      var source = new DocumentSnapshot(path.toUri(), 1, Files.readString(path), true, false);
      var error =
          new Diagnostic(
              "Bindings", Severity.ERROR, "test error", Optional.of(new Location(path.toUri(), 7)));
      publisher.replace("one", source, "current", List.of(error));
      until(() -> collector.getFileProblemCount(file) == 1);
      var problem = (FileProblem) collector.getFileProblems(file).iterator().next();
      assertEquals(1, problem.getLine());
      assertEquals(0, problem.getColumn());
      publisher.replace("one", source, "current", List.of(error));
      until(() -> collector.getFileProblemCount(file) == 1);
      publisher.replace("two", source, "current", List.of(error));
      until(() -> collector.getFileProblemCount(file) == 2);
      publisher.clear("one");
      until(() -> collector.getFileProblemCount(file) == 1);
      publisher.replace(
          "one",
          new DocumentSnapshot(path.toUri(), 0, "old source", true, false),
          "stale",
          List.of(error));
      com.intellij.testFramework.PlatformTestUtil.dispatchAllEventsInIdeEventQueue();
      assertEquals(1, collector.getFileProblemCount(file));
      publisher.close();
      until(() -> collector.getFileProblemCount(file) == 0);
      publisher.replace("one", source, "late result", List.of(error));
      com.intellij.testFramework.PlatformTestUtil.dispatchAllEventsInIdeEventQueue();
      assertEquals(0, collector.getFileProblemCount(file));
    } finally {
      publisher.close();
      Files.deleteIfExists(path);
    }
  }
}
