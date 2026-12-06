package de.neitzel.fxdesigner.workflow;

import de.neitzel.fxdesigner.build.DesignerVersion;
import de.neitzel.fxdesigner.config.LocalSettings;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/**
 * Explicit machine-local launch setup, independent of application configuration.
 *
 * @param configuration shared project configuration
 * @param context designer configuration context
 * @param maven path to Maven
 * @param tools worker tool artifacts supplied to the target JVM
 * @param runtimes configured runtime installations
 */
public record HostLaunch(
    Path configuration, String context, Path maven, List<Path> tools, LocalSettings runtimes) {
  /**
   * Names the three release-matched worker artifacts expected in a tools directory.
   *
   * @param directory directory containing the worker tools
   * @return absolute paths for the target tools, contracts and preview API JARs
   */
  public static List<Path> workerToolPaths(Path directory) {
    String suffix = "-" + DesignerVersion.value() + ".jar";
    return List.of("designer-target-tools", "designer-contracts", "designer-preview-api").stream()
        .map(name -> directory.resolve(name + suffix).toAbsolutePath())
        .toList();
  }

  /**
   * Launch files for host launch carrying configuration, context and Maven.
   *
   * @param configuration shared project configuration
   * @param context designer configuration context
   * @param maven path to Maven
   * @param tools worker tool artifacts supplied to the target JVM
   * @param settings machine-local runtime and tool settings
   */
  record LaunchFiles(Path configuration, String context, Path maven, List<Path> tools, Path settings) {}

  /**
   * Reads the host launch settings and associated project configuration.
   *
   * @param file file read or updated by the operation
   * @return loaded host launch
   * @throws Exception if the launch settings cannot be read or a referenced path or context cannot be resolved
   */
  public static HostLaunch load(Path file) throws Exception {
    var launch = launchFiles(file);
    var contexts = de.neitzel.fxdesigner.config.ConfigurationFiles.load(launch.configuration()).contexts();
    var runtimes = LocalSettings.load(launch.settings());
    String context = launch.context();
    if (context == null) {
      context = runtimes.remembered(launch.configuration()).filter(contexts::containsKey).orElse(null);
      if (context == null && contexts.size() == 1) context = contexts.keySet().iterator().next();
    }
    if (context == null || !contexts.containsKey(context))
      throw new IllegalArgumentException("Select a configured context in " + file);
    return new HostLaunch(launch.configuration(), context, launch.maven(), launch.tools(), runtimes);
  }

  /**
   * Resolves the shared configuration named by a host launch file.
   *
   * @param file file read or updated by the operation
   * @return location of the shared designer configuration
   * @throws IOException if reading or writing the required data fails
   */
  public static Path configurationPath(Path file) throws IOException {
    return resolve(file.toAbsolutePath().getParent(), properties(file).getProperty("configuration"));
  }

  /**
   * Parses the named fields in the host launch settings.
   *
   * @param file file read or updated by the operation
   * @return named values used to describe the declaration
   * @throws IOException if reading or writing the required data fails
   */
  private static Properties properties(Path file) throws IOException {
    var p = new Properties();
    try (var reader = Files.newBufferedReader(file)) {
      p.load(reader);
    }
    return p;
  }

  /**
   * Collects the launch inputs and resolves relative paths.
   *
   * @param file file read or updated by the operation
   * @return the launch inputs and resolves relative paths
   * @throws IOException if reading or writing the required data fails
   */
  static LaunchFiles launchFiles(Path file) throws IOException {
    var p = properties(file);
    Path base = file.toAbsolutePath().getParent();
    Path config = resolve(base, p.getProperty("configuration"));
    var tools = new ArrayList<Path>();
    for (String item : p.getProperty("tools", "").split(java.io.File.pathSeparator)) {
      Path path = resolve(base, item);
      if (!Files.isRegularFile(path))
        throw new IllegalArgumentException("Target tooling JAR missing: " + path);
      tools.add(path);
    }
    return new LaunchFiles(
        config,
        p.getProperty("context"),
        p.containsKey("maven") ? resolve(base, p.getProperty("maven")) : null,
        List.copyOf(tools),
        resolve(base, p.getProperty("settings")));
  }

  /**
   * Resolves an input path relative to the owning launch file.
   *
   * @param base base location or type for the resolution
   * @param value value supplied to the operation
   * @return resolved filesystem path
   */
  private static Path resolve(Path base, String value) {
    if (value == null || value.isBlank())
      throw new IllegalArgumentException("Incomplete local designer launch settings");
    return base.resolve(value).normalize().toAbsolutePath();
  }
}
