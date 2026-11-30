package de.neitzel.fxdesigner.intellij;

import com.intellij.ide.plugins.PluginManagerCore;
import com.intellij.openapi.application.ReadAction;
import com.intellij.openapi.extensions.PluginId;
import com.intellij.openapi.module.ModuleUtilCore;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.projectRoots.ProjectJdkTable;
import com.intellij.openapi.projectRoots.Sdk;
import com.intellij.openapi.roots.ModuleRootManager;
import com.intellij.openapi.roots.ProjectRootManager;
import com.intellij.openapi.vfs.VirtualFile;
import de.neitzel.fxdesigner.workflow.ConfigurationDraft;
import de.neitzel.fxdesigner.workflow.HostLaunch;
import de.neitzel.fxdesigner.workflow.ProjectSetup;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/** Resolves local launch settings for the application that owns the opened FXML. */
final class ProjectLaunch {

  /** Creates an instance of {@code ProjectLaunch}. */
  ProjectLaunch() {}

  /** Setup locks retained for project launch. */
  private static final ConcurrentHashMap<Path, Object> SETUP_LOCKS = new ConcurrentHashMap<>();

  /**
   * Builds the launch configuration for the project's selected context.
   *
   * @param project project owning the resources
   * @param file IntelliJ virtual file backing the editor
   * @param choice host callback that asks the user to resolve an ambiguous project setup choice
   * @param review host callback that obtains consent before writing proposed project files
   * @return loaded host launch
   * @throws Exception if the IDE project cannot be associated with a context, local runtime or worker-tool installation
   */
  static HostLaunch load(Project project, VirtualFile file, ProjectSetup.Choice choice,
      ConfigurationDraft.Review review) throws Exception {
    var defaults = ReadAction.compute(() -> {
      var module = ModuleUtilCore.findModuleForFile(file, project);
      Sdk sdk = module == null ? null : ModuleRootManager.getInstance(module).getSdk();
      if (sdk == null) sdk = ProjectRootManager.getInstance(project).getProjectSdk();
      var jdks = Arrays.stream(ProjectJdkTable.getInstance(project).getAllJdks())
          .map(ProjectLaunch::home).filter(Objects::nonNull).toList();
      return new ProjectSetup.Defaults(toolsDirectory(), home(sdk), jdks);
    });
    return load(Path.of(project.getBasePath()), Path.of(file.getPath()),
        System.getProperty("neitzel.designer.launch"), defaults, choice, review);
  }

  /**
   * Builds the launch configuration for the project's selected context.
   *
   * @param project project owning the resources
   * @param document source document involved in the operation
   * @param explicit value selected explicitly in the launch configuration
   * @param defaults local setup values offered when no explicit mapping exists
   * @param choice host callback that asks the user to resolve an ambiguous project setup choice
   * @return loaded host launch
   * @throws Exception if the IDE project cannot be associated with a context, local runtime or worker-tool installation
   */
  static HostLaunch load(
      Path project, Path document, String explicit, ProjectSetup.Defaults defaults, ProjectSetup.Choice choice)
      throws Exception {
    return load(project, document, explicit, defaults, choice, draft -> false);
  }

  /**
   * Builds the launch configuration for the project's selected context.
   *
   * @param project project owning the resources
   * @param document source document involved in the operation
   * @param explicit value selected explicitly in the launch configuration
   * @param defaults local setup values offered when no explicit mapping exists
   * @param choice host callback that asks the user to resolve an ambiguous project setup choice
   * @param review host callback that obtains consent before writing proposed project files
   * @return loaded host launch
   * @throws Exception if the IDE project cannot be associated with a context, local runtime or worker-tool installation
   */
  static HostLaunch load(
      Path project, Path document, String explicit, ProjectSetup.Defaults defaults, ProjectSetup.Choice choice,
      ConfigurationDraft.Review review) throws Exception {
    Path workspace = project.toRealPath();
    synchronized (SETUP_LOCKS.computeIfAbsent(workspace, ignored -> new Object())) {
      Path root = applicationRoot(workspace, document.toRealPath().getParent());
      Path settings = root.resolve(ProjectSetup.HOST_FILE);
      Path configuration = root.resolve(ProjectSetup.CONFIGURATION);
      if (explicit != null) {
        Path override = Path.of(explicit).toAbsolutePath();
        var declared = HostLaunch.configurationPath(override);
        if (declared.getParent().toRealPath().equals(root)) settings = override;
      }
      boolean explicitHost = Files.isRegularFile(settings);
      if (explicitHost) configuration = HostLaunch.configurationPath(settings);
      if (Files.exists(configuration)) return ProjectSetup.open(document, settings, configuration, defaults, choice);
      return ProjectSetup.openDraft(document, workspace, explicitHost ? configuration : null,
          explicitHost ? settings : null, defaults, choice, review);
    }
  }

  /**
   * Finds the application project root associated with the opened file.
   *
   * @param project project owning the resources
   * @param directory filesystem directory used by this operation
   * @return the application project root associated with the opened file
   */
  private static Path applicationRoot(Path project, Path directory) {
    for (Path candidate = directory; candidate != null && candidate.startsWith(project); candidate = candidate.getParent()) {
      if (Files.isRegularFile(candidate.resolve(ProjectSetup.CONFIGURATION))
          || Files.isRegularFile(candidate.resolve(ProjectSetup.HOST_FILE))) return candidate;
    }
    return project;
  }

  /**
   * Resolves the local Java installation for an IDE runtime.
   *
   * @param sdk IDE or project SDK selected for the runtime lookup
   * @return local installation or fixture-model home address
   */
  private static Path home(Sdk sdk) {
    return sdk == null || sdk.getHomePath() == null ? null : Path.of(sdk.getHomePath());
  }

  /**
   * Locates the worker JARs bundled outside the plugin host classpath.
   *
   * @return directory containing the worker tools for this host
   */
  private static Path toolsDirectory() {
    var plugin = PluginManagerCore.getPlugin(PluginId.getId("de.neitzel.fxdesigner"));
    return plugin == null ? null : plugin.getPluginPath().resolve("tools");
  }
}
