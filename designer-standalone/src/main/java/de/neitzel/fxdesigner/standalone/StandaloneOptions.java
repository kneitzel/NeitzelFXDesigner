package de.neitzel.fxdesigner.standalone;

import de.neitzel.fxdesigner.config.*;
import de.neitzel.fxdesigner.workflow.ConfigurationDraft;
import de.neitzel.fxdesigner.workflow.HostLaunch;
import de.neitzel.fxdesigner.workflow.ProjectSetup;
import java.nio.file.*;
import java.util.*;

/**
 * Standalone launch inputs; application runtimes remain explicitly configured.
 *
 * @param legacy path to legacy
 * @param configuration shared project configuration
 * @param settings machine-local runtime and tool settings
 * @param context designer configuration context
 * @param maven path to Maven
 * @param document source document involved in the operation
 */
public record StandaloneOptions(
    Path legacy, Path configuration, Path settings, String context, Path maven, Path document) {
  /** Usage used by standalone options. */
  public static final String USAGE =
      "Neitzel FX Designer\n"
          + "  [View.fxml]\n"
          + "  --configuration project/neitzel-fx-designer.json [--settings runtimes.json]\n"
          + "  [--context name] [--maven /path/to/mvnw] [View.fxml]\n"
          + "  --launch host.properties [View.fxml]\n"
          + "  --help | --version\n"
          + "Without View.fxml, select a document in the file chooser.";

  /**
   * Parses launcher options and rejects incompatible or incomplete arguments.
   *
   * @param args command-line arguments
   * @return parsed representation of the supplied input
   */
  public static StandaloneOptions parse(List<String> args) {
    if (args.size() == 2 && !args.get(0).startsWith("--"))
      return new StandaloneOptions(
          Path.of(args.get(0)), null, null, null, null, Path.of(args.get(1)));
    var values = new HashMap<String, String>();
    Path document = null;
    for (int i = 0; i < args.size(); i++) {
      String arg = args.get(i);
      if (arg.startsWith("--")) {
        if (!Set.of("--launch", "--configuration", "--settings", "--context", "--maven")
                .contains(arg)
            || i + 1 == args.size()
            || args.get(i + 1).startsWith("--")
            || values.containsKey(arg))
          throw new IllegalArgumentException("Unknown, duplicate or incomplete option: " + arg);
        values.put(arg, args.get(++i));
      } else {
        if (document != null)
          throw new IllegalArgumentException("Specify only one initial FXML document");
        document = Path.of(arg);
      }
    }
    if (values.containsKey("--launch")) {
      if (values.size() != 1)
        throw new IllegalArgumentException("--launch cannot be combined with project options");
    } else if (values.containsKey("--settings") && !values.containsKey("--configuration")) {
      throw new IllegalArgumentException("--settings requires --configuration");
    } else if (!values.containsKey("--settings")
        && (values.containsKey("--context") || values.containsKey("--maven"))) {
      throw new IllegalArgumentException("--context and --maven require --configuration and --settings");
    }
    return new StandaloneOptions(
        path(values, "--launch"),
        path(values, "--configuration"),
        path(values, "--settings"),
        values.get("--context"),
        path(values, "--maven"),
        document);
  }

  /**
   * Normalizes an optional command-line path to its absolute form.
   *
   * @param values values forming the operation's input
   * @param key lookup key
   * @return path resolved for the selected declaration
   */
  private static Path path(Map<String, String> values, String key) {
    return values.containsKey(key) ? Path.of(values.get(key)).toAbsolutePath().normalize() : null;
  }

  /**
   * Loads the selected context and resolves the worker tools for standalone use.
   *
   * @return loaded host launch
   * @throws Exception if the selected configuration or its local settings cannot be resolved, or the bundled worker tools are missing
   */
  public HostLaunch load() throws Exception {
    if (legacy != null) return HostLaunch.load(legacy);
    var contexts = ConfigurationFiles.load(configuration).contexts();
    String selected = context;
    if (selected == null && contexts.size() == 1) selected = contexts.keySet().iterator().next();
    if (selected == null || !contexts.containsKey(selected))
      throw new IllegalArgumentException(
          "Select --context from: " + String.join(", ", contexts.keySet()));
    Path directory = toolsDirectory();
    List<Path> tools;
    try (var entries = Files.list(directory)) {
      tools = entries.filter(p -> p.toString().endsWith(".jar")).sorted().toList();
    }
    if (tools.size() != 3)
      throw new IllegalArgumentException("Bundled target tools missing: " + directory);
    return new HostLaunch(configuration, selected, maven, tools, LocalSettings.load(settings));
  }

  /**
   * Loads the selected context and resolves the worker tools for standalone use.
   *
   * @param file file read or updated by the operation
   * @param choice host callback that asks the user to resolve an ambiguous project setup choice
   * @param review host callback that obtains consent before writing proposed project files
   * @return loaded host launch
   * @throws Exception if the selected configuration or its local settings cannot be resolved, or the bundled worker tools are missing
   */
  HostLaunch load(Path file, ProjectSetup.Choice choice, ConfigurationDraft.Review review) throws Exception {
    if (settings != null) return load();
    Path config = configuration;
    if (legacy != null && Files.isRegularFile(legacy)) config = HostLaunch.configurationPath(legacy);
    for (Path directory = file.toRealPath().getParent(); config == null && directory != null;
        directory = directory.getParent()) {
      Path candidate = directory.resolve(ProjectSetup.CONFIGURATION);
      if (Files.isRegularFile(candidate)) config = candidate;
    }
    var defaults = new ProjectSetup.Defaults(toolsDirectory(), null, List.of());
    if (config == null || !Files.exists(config))
      return ProjectSetup.openDraft(file, null, config, legacy, defaults, choice, review);
    Path hostFile = legacy == null ? config.toRealPath().getParent().resolve(ProjectSetup.HOST_FILE) : legacy;
    return ProjectSetup.open(file, hostFile, config, defaults, choice);
  }

  /**
   * Locates the worker tools next to packaged app content or development classes.
   *
   * @return directory containing the worker tools for this host
   * @throws java.net.URISyntaxException if the launcher's code-source URL cannot be converted to a filesystem URI
   */
  private static Path toolsDirectory() throws java.net.URISyntaxException {
    Path launcherDirectory = Path.of(StandaloneOptions.class.getProtectionDomain().getCodeSource().getLocation().toURI())
        .getParent();
    if (launcherDirectory.endsWith("app")) {
      Path bundleTools = launcherDirectory.resolveSibling("tools");
      if (Files.isDirectory(bundleTools)) return bundleTools;
    }
    return launcherDirectory.resolve("tools");
  }
}
