package de.neitzel.fxdesigner.config;

import de.neitzel.fxdesigner.host.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** Machine-local mappings. Probes JDK release metadata without executing application code. */
public final class LocalSettings implements HostServices.Runtimes {
  /** Local installations indexed by logical runtime name. */
  private final Map<ConfiguredRuntimes.Key, Path> homes;
  /** User choice retained from an earlier selection. */
  private final Map<String, String> remembered;

  /**
   * Initializes local settings with homes and remembered.
   *
   * @param homes local installations indexed by logical runtime name
   * @param remembered user choice retained from an earlier selection
   */
  private LocalSettings(Map<ConfiguredRuntimes.Key, Path> homes, Map<String, String> remembered) {
    this.homes = Map.copyOf(homes);
    this.remembered = Map.copyOf(remembered);
  }

  /**
   * Reads machine-local runtime mappings and remembered context choices.
   *
   * @param file file read or updated by the operation
   * @return loaded local settings
   */
  public static LocalSettings load(Path file) {
    var root = ConfigurationFiles.read(file, "local-settings");
    var homes = new HashMap<ConfiguredRuntimes.Key, Path>();
    root.get("runtimes")
        .fields()
        .forEachRemaining(
            e -> {
              for (var role : HostServices.RuntimeRole.values()) {
                var value = e.getValue().get(role.name().toLowerCase(Locale.ROOT));
                if (value != null) {
                  Path p = Path.of(value.asText());
                  if (!p.isAbsolute())
                    throw new ConfigurationException(
                        "RUNTIME_PATH", "Local JDK paths must be absolute");
                  homes.put(new ConfiguredRuntimes.Key(e.getKey(), role), p);
                }
              }
            });
    var remembered = new HashMap<String, String>();
    root.path("rememberedContexts")
        .fields()
        .forEachRemaining(e -> remembered.put(e.getKey(), e.getValue().asText()));
    return new LocalSettings(homes, remembered);
  }

  /**
   * Looks up the machine-local context choice for the opened source.
   *
   * @param configuration shared project configuration
   * @return user choice retained from an earlier selection
   */
  public Optional<String> remembered(Path configuration) {
    try {
      return Optional.ofNullable(remembered.get(configuration.toRealPath().toUri().toString()));
    } catch (IOException e) {
      return Optional.empty();
    }
  }

  /**
   * Atomically persist a choice locally; callers reload settings after this explicit action.
   *
   * @param settingsFile path to settings file
   * @param configuration shared project configuration
   * @param context designer configuration context
   * @throws IOException if reading or writing the required data fails
   */
  public static void remember(Path settingsFile, Path configuration, String context)
      throws IOException {
    if (!context.matches("[A-Za-z_][A-Za-z0-9_.-]{0,127}"))
      throw new IllegalArgumentException("Invalid context name");
    var root =
        (com.fasterxml.jackson.databind.node.ObjectNode)
            ConfigurationFiles.read(settingsFile, "local-settings");
    var choices = root.withObject("/rememberedContexts");
    choices.put(configuration.toRealPath().toUri().toString(), context);
    byte[] bytes = root.toPrettyString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
    ConfigurationFiles.validate(bytes, "local-settings");
    Path file = settingsFile.toRealPath();
    Path temporary = Files.createTempFile(file.getParent(), "designer-settings-", ".json");
    try {
      Files.write(temporary, bytes);
      if (Files.getFileAttributeView(file, java.nio.file.attribute.PosixFileAttributeView.class)
          != null) Files.setPosixFilePermissions(temporary, Files.getPosixFilePermissions(file));
      Files.move(
          temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    } finally {
      Files.deleteIfExists(temporary);
    }
  }

  /**
   * Maps an explicitly configured runtime role to its local installation.
   *
   * @param name name used for lookup or display
   * @param role purpose for which the runtime is selected
   * @return stage completed with the resulting runtime installation
   */
  public CompletionStage<HostServices.RuntimeInstallation> resolve(
      String name, HostServices.RuntimeRole role) {
    return CompletableFuture.supplyAsync(
        () -> {
          Path home = homes.get(new ConfiguredRuntimes.Key(name, role));
          if (home == null)
            throw new ConfigurationException(
                "RUNTIME_MISSING", "Configure " + role + " runtime: " + name);
          try {
            return inspectJdk(home);
          } catch (IOException | IllegalArgumentException e) {
            throw new ConfigurationException(
                "RUNTIME_INVALID", "Invalid JDK installation for " + role + ": " + name);
          }
        });
  }

  /**
   * Reads the installation's release metadata to determine its Java feature version.
   *
   * @param home local installation or fixture-model home address
   * @return installation details read from the JDK release metadata
   * @throws IOException if reading or writing the required data fails
   */
  public static HostServices.RuntimeInstallation inspectJdk(Path home) throws IOException {
    home = home.toRealPath();
    String suffix = System.getProperty("os.name").startsWith("Windows") ? ".exe" : "";
    if (!Files.isExecutable(home.resolve("bin/java" + suffix))
        || !Files.isExecutable(home.resolve("bin/javac" + suffix))) throw new IOException("Full JDK required");
    Properties release = new Properties();
    try (var reader = Files.newBufferedReader(home.resolve("release"))) {
      release.load(reader);
    }
    String version = release.getProperty("JAVA_VERSION", "").replace("\"", "");
    return new HostServices.RuntimeInstallation(home, Runtime.Version.parse(version).feature());
  }
}
