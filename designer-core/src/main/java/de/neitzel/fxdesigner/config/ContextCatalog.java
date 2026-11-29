package de.neitzel.fxdesigner.config;

import de.neitzel.fxdesigner.config.DesignerConfiguration.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/**
 * Context selection over an explicit effective Maven reactor model supplied by build integration.
 */
public final class ContextCatalog {
  /**
   * Maven module for context catalog carrying directory, source roots and dependencies.
   *
   * @param directory filesystem directory used by this operation
   * @param sourceRoots directories included in this module's sources
   * @param dependencies application dependencies available through the preview context
   */
  public record MavenModule(Path directory, List<Path> sourceRoots, Set<Path> dependencies) {
    /**
     * Creates Maven module from directory, source roots and dependencies.
     *
     * @param directory filesystem directory used by this operation
     * @param sourceRoots directories included in this module's sources
     * @param dependencies application dependencies available through the preview context
     */
    public MavenModule {
      if (!directory.isAbsolute()
          || sourceRoots.stream().anyMatch(p -> !p.isAbsolute())
          || dependencies.stream().anyMatch(p -> !p.isAbsolute()))
        throw failure("REACTOR_PATH", "Effective Maven paths must be absolute");
      sourceRoots = List.copyOf(sourceRoots);
      dependencies = Set.copyOf(dependencies);
    }
  }

  /**
   * Reactor view for context catalog carrying profiles and modules.
   *
   * @param profiles profile names affecting reactor contents
   * @param modules modules participating in the selected reactor
   */
  public record ReactorView(List<String> profiles, Collection<MavenModule> modules) {
    /**
     * Creates reactor view from profiles and modules.
     *
     * @param profiles profile names affecting reactor contents
     * @param modules modules participating in the selected reactor
     */
    public ReactorView {
      profiles = List.copyOf(profiles);
      modules = List.copyOf(modules);
    }
  }

  /**
   * Selection for context catalog carrying selected and candidates.
   *
   * @param selected entry or state selected by the caller
   * @param candidates eligible alternatives in the current selection
   */
  public record Selection(Optional<String> selected, List<String> candidates) {
    /**
     * Creates selection from selected and candidates.
     *
     * @param selected entry or state selected by the caller
     * @param candidates eligible alternatives in the current selection
     */
    public Selection {
      candidates = List.copyOf(candidates);
    }
  }

  /** Shared project configuration. */
  private final Path configuration;
  /** Machine-local runtime and tool settings. */
  private final DesignerConfiguration settings;
  /** Roots retained for context catalog. */
  private final Map<String, Set<Path>> roots = new TreeMap<>();

  /**
   * Convenience for a single unprofiled effective reactor. Profiled contexts require explicit
   * views.
   * @param configuration shared project configuration
   * @param settings machine-local runtime and tool settings
   * @param reactor effective Maven reactor for this selection
   */
  public ContextCatalog(
      Path configuration, DesignerConfiguration settings, Collection<MavenModule> reactor) {
    this(configuration, settings, unprofiled(settings, reactor));
  }

  /**
   * Creates a reactor view for a project without selected Maven profiles.
   *
   * @param settings machine-local runtime and tool settings
   * @param reactor effective Maven reactor for this selection
   * @return a reactor view for a project without selected Maven profiles
   */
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

  /**
   * Initializes context catalog with configuration and settings.
   *
   * @param configuration shared project configuration
   * @param settings machine-local runtime and tool settings
   * @param views views available for this configuration
   */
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

  /**
   * Checks module access against the effective reactor and the selected launch mode.
   *
   * @param m instance of {@code ModulePath} used for validate access
   */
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

  /**
   * Finds the module for a configured path in the effective reactor.
   *
   * @param root root from which the search begins
   * @param name name used for lookup or display
   * @param modules modules participating in the selected reactor
   * @return Maven or Java module selected for the operation
   */
  private static Path module(Path root, String name, Map<Path, MavenModule> modules) {
    Path relative = Path.of(name);
    if (relative.isAbsolute()) throw failure("MODULE_PATH", "Module path must be relative");
    Path p = real(root.resolve(relative));
    if (!p.startsWith(root) || !modules.containsKey(p))
      throw failure("MODULE_PATH", "Module is not in the effective reactor: " + name);
    return p;
  }

  /**
   * Accumulates the modules and resources relevant to context selection.
   *
   * @param dir working directory
   * @param modules modules participating in the selected reactor
   * @param visited canonical module directories already visited during dependency traversal
   * @param result set receiving canonical source roots from this module and its transitive reactor dependencies
   */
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

  /**
   * Resolves a path against its actual filesystem location.
   *
   * @param path filesystem path used for context catalog
   * @return a path against its actual filesystem location
   */
  private static Path real(Path path) {
    try {
      return path.toRealPath();
    } catch (IOException e) {
      throw failure("PATH_MISSING", "Path does not exist: " + path);
    }
  }

  /**
   * Describes a configuration selection failure for the host.
   *
   * @param c instance of {@code String} used for failure
   * @param m instance of {@code String} used for failure
   * @return failure reported by the operation
   */
  private static ConfigurationException failure(String c, String m) {
    return new ConfigurationException(c, m);
  }

  /**
   * Returns shared project configuration.
   *
   * @return shared project configuration
   */
  public Path configuration() {
    return configuration;
  }

  /**
   * Looks up a named designer context in the loaded configuration.
   *
   * @param name name used for lookup or display
   * @return designer configuration context
   */
  public Context context(String name) {
    var c = settings.contexts().get(name);
    if (c == null) throw failure("CONTEXT_UNKNOWN", "Unknown context: " + name);
    return c;
  }

  /**
   * Inherited context is explicit parent ownership, even for a Component outside the parent's
   * roots.
   * @param document source document involved in the operation
   * @param inherited configuration inherited from the enclosing project
   * @param remembered user choice retained from an earlier selection
   * @return selected selection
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
