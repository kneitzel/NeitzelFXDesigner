package de.neitzel.fxdesigner.intellij;

import static org.junit.Assert.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class ProjectLaunchTest {
  @Rule public final TemporaryFolder temporary = new TemporaryFolder();

  @Test
  public void usesLocalSettingsForEachApplicationInAWorkspace() throws Exception {
    Path workspace = temporary.getRoot().toPath();
    Path first = configure(workspace.resolve("first"));
    Path second = configure(workspace.resolve("second"));

    assertEquals(first, ProjectLaunch.load(workspace, view(first), null).configuration().getParent());
    assertEquals(second, ProjectLaunch.load(workspace, view(second), null).configuration().getParent());
  }

  @Test
  public void missingSettingsReportApplicationPathEvenWithWorkspaceSettings() throws Exception {
    Path workspace = configure(temporary.getRoot().toPath());
    Path app = configure(workspace.resolve("app"));
    Path settings = app.resolve(".neitzel-fx-designer/host.properties");
    Files.delete(settings);
    Path document = view(app);

    var error = assertThrows(IOException.class, () -> ProjectLaunch.load(workspace, document, null));
    assertTrue(error.getMessage(), error.getMessage().contains(settings.toString()));
  }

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

  private static Path view(Path root) throws IOException {
    Path resources = Files.createDirectories(root.resolve("src/main/resources"));
    return Files.createFile(resources.resolve("View.fxml"));
  }
}
