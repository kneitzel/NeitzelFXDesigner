package de.neitzel.fxdesigner.intellij;

import de.neitzel.fxdesigner.build.DesignerVersion;
import static org.junit.Assert.*;

import de.neitzel.fxdesigner.workflow.ProjectSetup;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** Verifies project launch behavior in the IntelliJ host. */
public class ProjectLaunchTest {

  /** Creates the ProjectLaunchTest fixture. */
  public ProjectLaunchTest() {}

  /** Temporary used by project launch test. */
  @Rule public final TemporaryFolder temporary = new TemporaryFolder();

  /**
   * Verifies that project launch uses local settings for each application in a workspace.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  public void usesLocalSettingsForEachApplicationInAWorkspace() throws Exception {
    Path workspace = temporary.getRoot().toPath();
    Path first = configure(workspace.resolve("first"));
    Path second = configure(workspace.resolve("second"));

    assertEquals(first, load(workspace, view(first), null).configuration().getParent());
    assertEquals(second, load(workspace, view(second), null).configuration().getParent());
  }

  /**
   * Verifies that project launch creates setup in the nested application even with workspace settings.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  public void createsSetupInTheNestedApplicationEvenWithWorkspaceSettings() throws Exception {
    Path workspace = configure(temporary.getRoot().toPath());
    Path app = configure(workspace.resolve("app"));
    Path settings = app.resolve(".neitzel-fx-designer/host.properties");
    Files.delete(settings);
    Path tools = Files.createDirectory(app.resolve("tools"));
    for (String module : List.of("target-tools", "contracts", "preview-api"))
      Files.createFile(tools.resolve("designer-" + module + "-" + DesignerVersion.value() + ".jar"));
    Path wrapper = Files.createFile(app.resolve("mvnw"));
    assertTrue(wrapper.toFile().setExecutable(true));
    Path document = view(app);

    assertEquals(app, load(workspace, document, tools).configuration().getParent());
    assertTrue(Files.readString(settings).contains(DesignerVersion.value() + ".jar"));
  }

  /**
   * Opens the temporary project's launch settings.
   *
   * @param workspace path to workspace
   * @param document source document involved in the operation
   * @param tools worker tool artifacts supplied to the target JVM
   * @return loaded host launch
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static de.neitzel.fxdesigner.workflow.HostLaunch load(Path workspace, Path document, Path tools)
      throws Exception {
    return ProjectLaunch.load(workspace, document, null, new ProjectSetup.Defaults(tools, null, List.of()),
        (question, candidates) -> { throw new AssertionError(question); });
  }

  /**
   * Creates a project launch configuration for this test.
   *
   * @param root root from which the search begins
   * @return a project launch configuration for this test
   * @throws IOException if reading or writing the required data fails
   */
  private static Path configure(Path root) throws IOException {
    Path local = Files.createDirectories(root.resolve(".neitzel-fx-designer"));
    Files.writeString(root.resolve("neitzel-fx-designer.json"), """
        {"schemaVersion":"1.0","contexts":{"example":{
          "applicationModule":".","launchMode":"classpath",
          "buildRuntime":"java25","targetRuntime":"java25",
          "preview":{"sourceSet":"test","provider":"fixture.Examples","defaultExample":"standard"}
        }}}
        """);
    Files.writeString(local.resolve("runtimes.json"), """
        {"schemaVersion":"1.0","runtimes":{}}
        """);
    Files.createFile(local.resolve("worker.jar"));
    Files.writeString(local.resolve("host.properties"), """
        configuration=../neitzel-fx-designer.json
        settings=runtimes.json
        tools=worker.jar
        """);
    return root.toRealPath();
  }

  /**
   * Creates a test FXML view at the requested project location.
   *
   * @param root root from which the search begins
   * @return view being displayed or edited
   * @throws IOException if reading or writing the required data fails
   */
  private static Path view(Path root) throws IOException {
    Path resources = Files.createDirectories(root.resolve("src/main/resources"));
    return Files.createFile(resources.resolve("View.fxml"));
  }
}
