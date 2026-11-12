package de.neitzel.fxdesigner.workflow;

import de.neitzel.fxdesigner.config.LocalSettings;
import java.nio.file.*;
import java.util.*;

/** Explicit machine-local launch setup, independent of application configuration. */
public record HostLaunch(
    Path configuration, String context, Path maven, List<Path> tools, LocalSettings runtimes) {
  public static HostLaunch load(Path file) throws Exception {
    var p = new Properties();
    try (var reader = Files.newBufferedReader(file)) {
      p.load(reader);
    }
    Path base = file.toAbsolutePath().getParent();
    Path config = resolve(base, p.getProperty("configuration"));
    var contexts = de.neitzel.fxdesigner.config.ConfigurationFiles.load(config).contexts();
    String context = p.getProperty("context");
    if (context == null && contexts.size() == 1) context = contexts.keySet().iterator().next();
    if (context == null || !contexts.containsKey(context))
      throw new IllegalArgumentException("Select a configured context in " + file);
    var tools = new ArrayList<Path>();
    for (String item : p.getProperty("tools", "").split(java.io.File.pathSeparator)) {
      Path path = resolve(base, item);
      if (!Files.isRegularFile(path))
        throw new IllegalArgumentException("Target tooling JAR missing: " + path);
      tools.add(path);
    }
    return new HostLaunch(
        config,
        context,
        p.containsKey("maven") ? resolve(base, p.getProperty("maven")) : null,
        List.copyOf(tools),
        LocalSettings.load(resolve(base, p.getProperty("settings"))));
  }

  private static Path resolve(Path base, String value) {
    if (value == null || value.isBlank())
      throw new IllegalArgumentException("Incomplete local designer launch settings");
    return base.resolve(value).normalize().toAbsolutePath();
  }
}
