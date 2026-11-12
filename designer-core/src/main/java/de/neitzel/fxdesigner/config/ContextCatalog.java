package de.neitzel.fxdesigner.config;

import de.neitzel.fxdesigner.config.DesignerConfiguration.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/**
 * Context selection over an explicit effective Maven reactor model supplied by build integration.
 */
public final class ContextCatalog {
  public record MavenModule(Path directory, List<Path> sourceRoots, Set<Path> dependencies) {
    public MavenModule {
      if (!directory.isAbsolute()
          || sourceRoots.stream().anyMatch(p -> !p.isAbsolute())
          || dependencies.stream().anyMatch(p -> !p.isAbsolute()))
        throw failure("REACTOR_PATH", "Effective Maven paths must be absolute");
      sourceRoots = List.copyOf(sourceRoots);
      dependencies = Set.copyOf(dependencies);
    }
  }

  public record ReactorView(List<String> profiles, Collection<MavenModule> modules) {
    public ReactorView {
      profiles = List.copyOf(profiles);
      modules = List.copyOf(modules);
    }
  }

  public record Selection(Optional<String> selected, List<String> candidates) {
    public Selection {
      candidates = List.copyOf(candidates);
    }
  }

  private final Path configuration;
  private final DesignerConfiguration settings;
  private final Map<String, Set<Path>> roots = new TreeMap<>();

  /**
   * Convenience for a single unprofiled effective reactor. Profiled contexts require explicit
   * views.
   */
  public ContextCatalog(
      Path configuration, DesignerConfiguration settings, Collection<MavenModule> reactor) {
    this(configuration, settings, unprofiled(settings, reactor));
  }

  private static Map<String, ReactorView> unprofiled(
      DesignerConfiguration settings, Collection<MavenModule> reactor) {
    var views = new HashMap<String, ReactorView>();
    settings
        .contexts()
        .forEach(
            (name, c) -> {
              if (!c.mavenProfiles().isEmpty())
                throw failure(
                    "REACTOR_PROFILES", "Supply a profile-qualified effective reactor view");
              views.put(name, new ReactorView(List.of(), reactor));
            });
    return views;
  }

  public ContextCatalog(
      Path configuration, DesignerConfiguration settings, Map<String, ReactorView> views) {
    this.configuration = real(configuration);
    this.settings = settings;
    Path root = this.configuration.getParent();
    for (var entry : settings.contexts().entrySet()) {
      var c = entry.getValue();
      var view = views.get(entry.getKey());
      if (view == null || !view.profiles().equals(c.mavenProfiles()))
        throw failure(
            "REACTOR_PROFILES",
            "Missing or mismatched effective reactor profiles for " + entry.getKey());
      var modules = new HashMap<Path, MavenModule>();
      for (var m : view.modules()) {
        Path dir = real(m.directory());
        if (!dir.startsWith(root) || !Files.isRegularFile(dir.resolve("pom.xml")))
          throw failure("REACTOR_MODULE", "Invalid reactor module: " + dir);
        if (modules.put(dir, m) != null)
          throw failure("REACTOR_MODULE", "Duplicate reactor module");
      }
      if (!modules.containsKey(root))
        throw failure("REACTOR_ROOT", "Configuration must live at the effective reactor root");
      Path app = module(root, c.applicationModule(), modules);
      var collected = new HashSet<Path>();
      collect(app, modules, new HashSet<>(), collected);
      if (c.preview().sourceSet().equals("module"))
        collect(module(root, c.preview().module(), modules), modules, new HashSet<>(), collected);
      validateAccess(c.modulePath());
      roots.put(entry.getKey(), Set.copyOf(collected));
    }
  }

  private static void validateAccess(ModulePath m) {
    if (m == null) return;
    String qualified = "[A-Za-z_$][A-Za-z0-9_$]*(?:[.][A-Za-z_$][A-Za-z0-9_$]*)*";
    String targets = "(?:" + qualified + "|ALL-UNNAMED)(?:,(?:" + qualified + "|ALL-UNNAMED))*";
    if (!m.entryModule().matches(qualified)) throw failure("MODULE_ACCESS", "Invalid entry module");
    for (String s : m.addReads())
      if (!s.matches(qualified + "=" + targets))
        throw failure("MODULE_ACCESS", "Invalid addReads declaration");
    for (String s : m.addOpens())
      if (!s.matches(qualified + "/" + qualified + "=" + targets))
        throw failure("MODULE_ACCESS", "Invalid addOpens declaration");
  }

  private static Path module(Path root, String name, Map<Path, MavenModule> modules) {
    Path relative = Path.of(name);
    if (relative.isAbsolute()) throw failure("MODULE_PATH", "Module path must be relative");
    Path p = real(root.resolve(relative));
    if (!p.startsWith(root) || !modules.containsKey(p))
      throw failure("MODULE_PATH", "Module is not in the effective reactor: " + name);
    return p;
  }

  private static void collect(
      Path dir, Map<Path, MavenModule> modules, Set<Path> visited, Set<Path> result) {
    if (!visited.add(dir)) return;
    var m = modules.get(dir);
    if (m == null) throw failure("REACTOR_DEPENDENCY", "Dependency missing from reactor model");
    for (Path s : m.sourceRoots()) {
      Path p = real(s);
      if (!p.startsWith(dir)) throw failure("SOURCE_PATH", "Source root outside module: " + p);
      result.add(p);
    }
    for (Path d : m.dependencies()) collect(real(d), modules, visited, result);
  }

  private static Path real(Path path) {
    try {
      return path.toRealPath();
    } catch (IOException e) {
      throw failure("PATH_MISSING", "Path does not exist: " + path);
    }
  }

  private static ConfigurationException failure(String c, String m) {
    return new ConfigurationException(c, m);
  }

  public Path configuration() {
    return configuration;
  }

  public Context context(String name) {
    var c = settings.contexts().get(name);
    if (c == null) throw failure("CONTEXT_UNKNOWN", "Unknown context: " + name);
    return c;
  }

  /**
   * Inherited context is explicit parent ownership, even for a Component outside the parent's
   * roots.
   */
  public Selection select(Path document, Optional<String> inherited, Optional<String> remembered) {
    real(document);
    if (inherited.isPresent()) {
      context(inherited.get());
      return new Selection(inherited, List.of(inherited.get()));
    }
    Path file = real(document);
    List<String> matches =
        roots.entrySet().stream()
            .filter(e -> e.getValue().stream().anyMatch(file::startsWith))
            .map(Map.Entry::getKey)
            .toList();
    if (matches.size() == 1) return new Selection(Optional.of(matches.getFirst()), matches);
    if (remembered.isPresent() && matches.contains(remembered.get()))
      return new Selection(remembered, matches);
    return new Selection(Optional.empty(), matches);
  }
}
