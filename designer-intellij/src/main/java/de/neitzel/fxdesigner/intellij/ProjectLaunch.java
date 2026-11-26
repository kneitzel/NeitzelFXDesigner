package de.neitzel.fxdesigner.intellij;

import de.neitzel.fxdesigner.workflow.HostLaunch;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Resolves local launch settings for the application that owns the opened FXML. */
final class ProjectLaunch {
  private static final String CONFIGURATION = "neitzel-fx-designer.json";
  private static final Path SETTINGS = Path.of(".neitzel-fx-designer", "host.properties");

  static HostLaunch load(Path project, Path document, String explicit) throws Exception {
    Path root = applicationRoot(project.toRealPath(), document.toRealPath().getParent());
    if (explicit != null) {
      var launch = HostLaunch.load(Path.of(explicit));
      if (launch.configuration().getParent().toRealPath().equals(root)) return launch;
    }
    Path settings = root.resolve(SETTINGS);
    if (Files.isRegularFile(settings)) return HostLaunch.load(settings);
    if (Files.isRegularFile(root.resolve(CONFIGURATION)))
      throw new IOException("Configure the local JDK, Maven and worker JARs in " + settings);
    throw new IOException("No Designer project configuration found for " + document);
  }

  private static Path applicationRoot(Path project, Path directory) {
    while (directory.startsWith(project)) {
      if (Files.isRegularFile(directory.resolve(CONFIGURATION))
          || Files.isRegularFile(directory.resolve(SETTINGS))) return directory;
      directory = directory.getParent();
      if (directory == null) break;
    }
    return project;
  }
}
