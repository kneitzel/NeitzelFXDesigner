package qualification;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.startup.StartupActivity;
import com.intellij.openapi.vfs.LocalFileSystem;
import de.neitzel.fxdesigner.kit.SpringPreviewHostChecks;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;

import static qualification.WorkflowProbe.edt;
import static qualification.WorkflowProbe.openDesigner;
import static qualification.WorkflowProbe.output;

/** Observes spring workflow in the running IntelliJ host. */
public final class SpringWorkflowProbe implements StartupActivity.DumbAware {

  /** Creates an instance of {@code SpringWorkflowProbe}. */
  public SpringWorkflowProbe() {}
  /**
   * Starts the verification when IntelliJ opens the fixture project.
   *
   * @param project project owning the resources
   */
  public void runActivity(Project project) {
    if (!WorkflowProbe.started.compareAndSet(false, true)) return;
    ApplicationManager.getApplication().executeOnPooledThread(() -> {
      try {
        var path = Path.of(project.getBasePath(), "app/src/main/resources/fixture/spring/ui");
        verify(project, path.resolve("Book.fxml"), "Spring contact book", true);
        verify(project, path.resolve("EntryCard.fxml"), "Spring entry", false);
        Files.writeString(output.resolve("SUCCESS.txt"),
            "PASS Spring canvas, form and interactive previews in the registered IntelliJ editor");
      } catch (Throwable failure) {
        var trace = new StringWriter();
        failure.printStackTrace(new PrintWriter(trace));
        try {
          Files.writeString(output.resolve("FAILURE.txt"), trace.toString());
        } catch (Exception writeFailure) {
          failure.addSuppressed(writeFailure);
          failure.printStackTrace();
        }
      }
    });
  }

  /**
   * Exercises the spring scenario and checks its observable results.
   *
   * @param project project owning the resources
   * @param path filesystem path used for spring workflow probe
   * @param label label shown to the user
   * @param book contact book displayed or persisted
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static void verify(Project project, Path path, String label, boolean book) throws Exception {
    var file = edt(() -> LocalFileSystem.getInstance().refreshAndFindFileByNioFile(path));
    SpringPreviewHostChecks.verify(openDesigner(project, file), label, book, output);
  }
}
