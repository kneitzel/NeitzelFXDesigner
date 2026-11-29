package de.neitzel.fxdesigner.workflow;

import com.fasterxml.jackson.databind.ObjectMapper;
import de.neitzel.fxdesigner.config.ConfigurationFiles;
import de.neitzel.fxdesigner.config.DesignerConfiguration.Context;
import de.neitzel.fxdesigner.config.LocalSettings;
import de.neitzel.fxdesigner.host.HostServices.RuntimeInstallation;
import java.io.File;
import java.io.IOException;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CancellationException;

/** Creates missing machine-local setup from the checked-in project configuration. */
public final class ProjectSetup {
  /** Configuration identifier {@code neitzel-fx-designer.json}. */
  public static final String CONFIGURATION = "neitzel-fx-designer.json";
  /** Filesystem location of host file. */
  public static final Path HOST_FILE = Path.of(".neitzel-fx-designer", "host.properties");
  /** Tools version identifier {@code 0.1.2-SNAPSHOT}. */
  private static final String TOOLS_VERSION = "0.1.2-SNAPSHOT";
  /** Tools Java used by project setup. */
  private static final int TOOLS_JAVA = 25;

  /** Prevents instantiation of the static project setup helpers. */
  private ProjectSetup() {}

  /**
   * Defaults for project setup carrying tools directory, project JDK and known jdks.
   *
   * @param toolsDirectory directory containing the three preview worker JARs
   * @param projectJdk path to project JDK
   * @param knownJdks known jdks in declaration order
   */
  public record Defaults(Path toolsDirectory, Path projectJdk, List<Path> knownJdks) {
    /**
     * Creates defaults from tools directory, project JDK and known jdks.
     *
     * @param toolsDirectory directory containing the three preview worker JARs
     * @param projectJdk path to project JDK
     * @param knownJdks known jdks in declaration order
     */
    public Defaults {
      knownJdks = List.copyOf(knownJdks);
    }
  }

  /** Choice contract for project setup. */
  @FunctionalInterface
  public interface Choice {
    /**
     * Returns the selected or entered value, or null if setup is cancelled.
     *
     * @param question setup decision presented to the user before opening the project
     * @param candidates eligible alternatives in the current selection
     * @return candidate selected by the user, or null when the host cancels
     * @throws Exception if the host cannot present the question or obtain a selection
     */
    String ask(String question, List<String> candidates) throws Exception;
  }

  /**
   * Opens the selected project setup and supplies missing local settings.
   *
   * @param document source document involved in the operation
   * @param hostFile path to host file
   * @param configuration shared project configuration
   * @param defaults local setup values offered when no explicit mapping exists
   * @param choice host callback that asks the user to resolve an ambiguous project setup choice
   * @return opened host launch
   * @throws Exception if the project configuration cannot be resolved or required local setup cannot be established
   */
  public static HostLaunch open(
      Path document, Path hostFile, Path configuration, Defaults defaults, Choice choice)
      throws Exception {
    return open(document, hostFile, configuration, defaults, choice, null);
  }

  /**
   * Constructs the setup draft for the selected application module and FXML document.
   *
   * @param document source document involved in the operation
   * @param workspace path to workspace
   * @param expected expected filesystem path for the verification
   * @param existingHost path to existing host
   * @param defaults local setup values offered when no explicit mapping exists
   * @param choice host callback that asks the user to resolve an ambiguous project setup choice
   * @param review host callback that obtains consent before writing proposed project files
   * @return the setup draft for the selected application module and FXML document
   * @throws Exception if the source cannot be associated with a usable Maven context or the setup choice fails
   */
  public static HostLaunch openDraft(
      Path document, Path workspace, Path expected, Path existingHost, Defaults defaults,
      Choice choice, ConfigurationDraft.Review review) throws Exception {
    var draft = ConfigurationDraft.discover(document, workspace, choice);
    Path configuration = draft.configuration();
    if (expected != null) {
      Path selected = expected.toAbsolutePath().normalize();
      if (!Files.isSameFile(selected.getParent(), configuration.getParent())
          || !selected.getFileName().equals(configuration.getFileName()))
        throw new IOException("Designer project configuration belongs at " + configuration);
    }
    Path host = existingHost == null ? configuration.getParent().resolve(HOST_FILE) : existingHost;
    if (Files.exists(configuration)) return open(document, host, configuration, defaults, choice);
    if (!review.confirm(draft)) throw new CancellationException("Designer setup cancelled");
    return open(document, host, configuration, defaults, choice, draft);
  }

  /**
   * Opens the selected project setup and supplies missing local settings.
   *
   * @param document source document involved in the operation
   * @param hostFile path to host file
   * @param configuration shared project configuration
   * @param defaults local setup values offered when no explicit mapping exists
   * @param choice host callback that asks the user to resolve an ambiguous project setup choice
   * @param draft in-memory source before saving
   * @return opened host launch
   * @throws Exception if the project configuration cannot be resolved or required local setup cannot be established
   */
  private static HostLaunch open(
      Path document, Path hostFile, Path configuration, Defaults defaults, Choice choice,
      ConfigurationDraft draft) throws Exception {
    var explicit = Files.exists(hostFile) ? HostLaunch.launchFiles(hostFile) : null;
    if (draft == null && explicit != null && Files.exists(explicit.settings())) return HostLaunch.load(hostFile);
    if (explicit != null) configuration = explicit.configuration();
    configuration = draft == null ? configuration.toRealPath() : configuration.toAbsolutePath().normalize();
    Path reactor = configuration.getParent();
    var contexts = (draft == null ? ConfigurationFiles.load(configuration)
        : ConfigurationFiles.loadDraft(draft.json().getBytes(StandardCharsets.UTF_8))).contexts();
    Path runtimeFile = explicit == null ? hostFile.resolveSibling("runtimes.json") : explicit.settings();
    LocalSettings existing = Files.exists(runtimeFile) ? LocalSettings.load(runtimeFile) : null;
    String context = explicit == null ? null : explicit.context();
    if (context == null && existing != null)
      context = existing.remembered(configuration).filter(contexts::containsKey).orElse(null);
    if (context == null) context = selectContext(document, reactor, contexts, choice);
    Context selected = contexts.get(context);
    if (selected == null) throw new IOException("Unknown Designer context: " + context);

    Properties launch = null;
    if (explicit == null) {
      Path maven = maven(reactor, choice);
      var tools = workerTools(defaults.toolsDirectory());
      if (tools.isEmpty()) {
        Path directory = Path.of(answer(choice, "Directory with Designer " + TOOLS_VERSION + " worker JARs", List.of()));
        tools = workerTools(directory);
        if (tools.isEmpty()) throw new IOException("Designer worker JARs missing in " + directory);
      }
      launch = new Properties();
      launch.setProperty("configuration", configuration.toString());
      launch.setProperty("context", context);
      launch.setProperty("settings", runtimeFile.getFileName().toString());
      if (maven != null) launch.setProperty("maven", maven.toString());
      launch.setProperty("tools", String.join(File.pathSeparator, tools.stream().map(Path::toString).toList()));
    }

    byte[] runtimeData = null;
    if (existing == null) {
      var jdks = availableJdks(defaults);
      int buildJava = Math.max(TOOLS_JAVA, selected.buildJava());
      int targetJava = Math.max(TOOLS_JAVA, selected.targetJava());
      Path build = selectJdk(defaults.projectJdk(), jdks, "Build JDK for " + selected.buildRuntime(), buildJava, choice);
      Path target = selected.buildRuntime().equals(selected.targetRuntime()) && buildJava == targetJava
          ? build
          : selectJdk(defaults.projectJdk(), jdks, "Preview JDK for " + selected.targetRuntime(), targetJava, choice);
      var json = new ObjectMapper().createObjectNode();
      json.put("schemaVersion", "1.0");
      var runtimes = json.putObject("runtimes");
      runtimes.withObject("/" + selected.buildRuntime()).put("build", build.toString());
      runtimes.withObject("/" + selected.targetRuntime()).put("target", target.toString());
      if (contexts.size() > 1)
        json.putObject("rememberedContexts").put(configuration.toRealPath().toUri().toString(), context);
      runtimeData = json.toPrettyString().getBytes(StandardCharsets.UTF_8);
      ConfigurationFiles.validate(runtimeData, "local-settings");
    }
    if (draft != null) {
      draft.publish();
      if (!draft.json().equals(Files.readString(configuration)))
        return open(document, hostFile, configuration, defaults, choice);
    }
    if (runtimeData != null) writeMissing(reactor, runtimeFile, runtimeData);
    if (launch != null) {
      var writer = new StringWriter();
      launch.store(writer, "Local Neitzel FX Designer settings");
      writeMissing(reactor, hostFile, writer.toString().getBytes(StandardCharsets.UTF_8));
    }
    return HostLaunch.load(hostFile);
  }

  /**
   * Resolves the matching context or requests an explicit choice when ambiguous.
   *
   * @param document source document involved in the operation
   * @param reactor effective Maven reactor for this selection
   * @param contexts configured designer contexts
   * @param choice host callback that asks the user to resolve an ambiguous project setup choice
   * @return the matching context or requests an explicit choice when ambiguous
   * @throws Exception if no valid context can be selected for the opened file
   */
  private static String selectContext(
      Path document, Path reactor, Map<String, Context> contexts, Choice choice) throws Exception {
    Path file = document.toRealPath();
    var candidates = contexts.entrySet().stream()
        .filter(entry -> inModule(file, reactor, entry.getValue().applicationModule())
            || inModule(file, reactor, entry.getValue().preview().module()))
        .map(Map.Entry::getKey).sorted().toList();
    if (candidates.isEmpty()) candidates = contexts.keySet().stream().sorted().toList();
    if (candidates.size() == 1) return candidates.getFirst();
    String context = answer(choice, "Designer context for " + file.getFileName(), candidates);
    if (!candidates.contains(context)) throw new IOException("Unknown Designer context: " + context);
    return context;
  }

  /**
   * Checks whether the opened resource belongs to a configured module.
   *
   * @param document source document involved in the operation
   * @param reactor effective Maven reactor for this selection
   * @param module Maven or Java module selected for the operation
   * @return whether the file lies inside the selected module
   */
  private static boolean inModule(Path document, Path reactor, String module) {
    return module != null && document.startsWith(reactor.resolve(module).normalize());
  }

  /**
   * Finds the project wrapper or configured Maven executable.
   *
   * @param reactor effective Maven reactor for this selection
   * @param choice host callback that asks the user to resolve an ambiguous project setup choice
   * @return the project wrapper or configured Maven executable
   * @throws Exception if no usable Maven executable can be resolved for the selected project
   */
  private static Path maven(Path reactor, Choice choice) throws Exception {
    boolean windows = System.getProperty("os.name").startsWith("Windows");
    if (isExecutable(reactor.resolve(windows ? "mvnw.cmd" : "mvnw"))) return null;
    String executable = windows ? "mvn.cmd" : "mvn";
    String home = System.getenv("MAVEN_HOME");
    if (home != null) {
      Path maven = Path.of(home, "bin", executable);
      if (isExecutable(maven)) return maven.toAbsolutePath();
    }
    var path = onPath(executable);
    if (!path.isEmpty()) return path.getFirst();
    var common = List.of(Path.of("/opt/homebrew/bin/mvn"), Path.of("/usr/local/bin/mvn"), Path.of("/usr/bin/mvn"))
        .stream().filter(ProjectSetup::isExecutable).map(Path::toString).toList();
    if (common.size() == 1) return Path.of(common.getFirst());
    Path selected = Path.of(answer(choice, "Maven executable for " + reactor.getFileName(), common)).toAbsolutePath();
    if (!isExecutable(selected)) throw new IOException("Maven executable missing: " + selected);
    return selected;
  }

  /**
   * Checks whether the path identifies an executable file.
   *
   * @param file file read or updated by the operation
   * @return whether this path represents an executable file
   */
  private static boolean isExecutable(Path file) {
    return Files.isRegularFile(file) && Files.isExecutable(file);
  }

  /**
   * Searches executable directories for the requested command.
   *
   * @param executable command or tool executable selected for invocation
   * @return matching filesystem path entries for project setup
   */
  private static List<Path> onPath(String executable) {
    return Arrays.stream(System.getenv().getOrDefault("PATH", "").split(java.util.regex.Pattern.quote(File.pathSeparator)))
        .filter(s -> !s.isBlank()).map(Path::of).filter(Path::isAbsolute)
        .map(path -> path.resolve(executable)).filter(ProjectSetup::isExecutable).toList();
  }

  /**
   * Locates the target worker artifacts required by the launch.
   *
   * @param directory filesystem directory used by this operation
   * @return the target worker artifacts required by the launch
   */
  private static List<Path> workerTools(Path directory) {
    if (directory == null) return List.of();
    var paths = List.of("designer-target-tools", "designer-contracts", "designer-preview-api").stream()
        .map(name -> directory.resolve(name + "-" + TOOLS_VERSION + ".jar").toAbsolutePath()).toList();
    return paths.stream().allMatch(Files::isRegularFile) ? paths : List.of();
  }

  /**
   * Collects the installations offered for explicit build and target selection.
   *
   * @param defaults local setup values offered when no explicit mapping exists
   * @return the installations offered for explicit build and target selection
   */
  private static List<RuntimeInstallation> availableJdks(Defaults defaults) {
    var homes = new LinkedHashSet<>(defaults.knownJdks());
    if (defaults.projectJdk() != null) homes.add(defaults.projectJdk());
    String javaHome = System.getenv("JAVA_HOME");
    if (javaHome != null && !javaHome.isBlank()) homes.add(Path.of(javaHome));
    Path home = Path.of(System.getProperty("user.home"));
    for (Path directory : List.of(Path.of("/Library/Java/JavaVirtualMachines"),
        home.resolve("Library/Java/JavaVirtualMachines"), Path.of("/usr/lib/jvm"), home.resolve(".sdkman/candidates/java"))) {
      if (!Files.isDirectory(directory)) continue;
      try (var children = Files.list(directory)) {
        children.forEach(path -> homes.add(Files.isDirectory(path.resolve("Contents/Home")) ? path.resolve("Contents/Home") : path));
      } catch (IOException ignored) {
        // The IDE SDK list and other discovery locations are still available.
      }
    }
    for (Path java : onPath(System.getProperty("os.name").startsWith("Windows") ? "java.exe" : "java")) {
      try {
        homes.add(java.toRealPath().getParent().getParent());
      } catch (IOException ignored) {
        // A stale PATH entry is not a JDK candidate.
      }
    }
    return homes.stream().map(ProjectSetup::inspect).filter(Objects::nonNull).distinct().toList();
  }

  /**
   * Examines a candidate local JDK for use in a runtime role.
   *
   * @param path filesystem path used for project setup
   * @return observed runtime installation
   */
  private static RuntimeInstallation inspect(Path path) {
    if (path == null) return null;
    try {
      return LocalSettings.inspectJdk(path);
    } catch (IOException | IllegalArgumentException ignored) {
      return null;
    }
  }

  /**
   * Chooses a JDK for the requested role using the available local mappings.
   *
   * @param preferred path to preferred
   * @param jdks jdks in declaration order
   * @param title title shown to the user
   * @param minimum lower bound required for accepting the value
   * @param choice host callback that asks the user to resolve an ambiguous project setup choice
   * @return a JDK for the requested role using the available local mappings
   * @throws Exception if a required JDK cannot be selected or its installation metadata cannot be read
   */
  private static Path selectJdk(Path preferred, List<RuntimeInstallation> jdks, String title, int minimum, Choice choice)
      throws Exception {
    var compatible = jdks.stream().filter(jdk -> jdk.javaFeature() >= minimum).toList();
    var exact = compatible.stream().filter(jdk -> jdk.javaFeature() == minimum).toList();
    var candidates = exact.isEmpty() ? compatible : exact;
    var project = inspect(preferred);
    if (project != null && candidates.contains(project)) return project.javaHome();
    String javaHome = System.getenv("JAVA_HOME");
    var environment = inspect(javaHome == null || javaHome.isBlank() ? null : Path.of(javaHome));
    if (environment != null && candidates.contains(environment)) return environment.javaHome();
    if (candidates.size() == 1) return candidates.getFirst().javaHome();
    Path selected = Path.of(answer(choice, title + " (Java " + minimum + " or newer)",
        candidates.stream().map(jdk -> jdk.javaHome().toString()).sorted().toList()));
    var jdk = inspect(selected);
    if (jdk == null || jdk.javaFeature() < minimum)
      throw new IOException("A full JDK, Java " + minimum + " or newer, is required: " + selected);
    return jdk.javaHome();
  }

  /**
   * Obtains an explicit answer to an ambiguous setup choice.
   *
   * @param choice host callback that asks the user to resolve an ambiguous project setup choice
   * @param question prompt explaining the setup choice to present to the user
   * @param candidates eligible alternatives in the current selection
   * @return an explicit answer to an ambiguous setup choice
   * @throws Exception if the host cannot provide a valid answer to the required setup choice
   */
  private static String answer(Choice choice, String question, List<String> candidates) throws Exception {
    String value = choice.ask(question, candidates);
    if (value == null || value.isBlank()) throw new CancellationException("Designer setup cancelled");
    return value.strip();
  }

  /**
   * Writes setup files that do not already exist.
   *
   * @param reactor effective Maven reactor for this selection
   * @param file file read or updated by the operation
   * @param content contents to capture, display or persist
   * @throws IOException if reading or writing the required data fails
   */
  static void writeMissing(Path reactor, Path file, byte[] content) throws IOException {
    Path normalized = file.toAbsolutePath().normalize();
    Path existing = normalized.getParent();
    while (!Files.exists(existing)) existing = existing.getParent();
    Path target = existing.toRealPath().resolve(existing.relativize(normalized));
    if (!target.startsWith(reactor))
      throw new IOException("Local Designer settings must be created inside " + reactor);
    Path parent = target.getParent();
    Files.createDirectories(parent);
    Path temporary = Files.createTempFile(parent, ".designer-setup-", ".tmp");
    try {
      Files.write(temporary, content);
      try {
        try {
          Files.createLink(target, temporary);
        } catch (UnsupportedOperationException unsupported) {
          Files.copy(temporary, target);
        }
      } catch (FileAlreadyExistsException ignored) {
        // A parallel editor already published this configuration file.
      }
    } finally {
      Files.deleteIfExists(temporary);
    }
  }
}
