package de.neitzel.fxdesigner.workflow;

import de.neitzel.fxdesigner.config.LocalSettings;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** Explicit machine-local launch setup, independent of application configuration. */
public record HostLaunch(
    Path configuration, String context, Path maven, List<Path> tools, LocalSettings runtimes) {
  record LaunchFiles(Path configuration, String context, Path maven, List<Path> tools, Path settings) {}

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

  public static Path configurationPath(Path file) throws IOException {
    return resolve(file.toAbsolutePath().getParent(), properties(file).getProperty("configuration"));
  }

  private static Properties properties(Path file) throws IOException {
    var p = new Properties();
    try (var reader = Files.newBufferedReader(file)) {
      p.load(reader);
    }
    return p;
  }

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

  private static Path resolve(Path base, String value) {
    if (value == null || value.isBlank())
      throw new IllegalArgumentException("Incomplete local designer launch settings");
    return base.resolve(value).normalize().toAbsolutePath();
  }
}
