package de.neitzel.fxdesigner.workflow;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;
import org.xml.sax.SAXException;

/** Reads the Maven declarations relevant to setup without building or loading application classes. */
final class MavenDraftInputs {

  /** Creates an instance of {@code MavenDraftInputs}. */
  MavenDraftInputs() {}

  /** Examples identifier {@code META-INF/neitzel-fx-designer/examples.properties}. */
  static final String EXAMPLES = "META-INF/neitzel-fx-designer/examples.properties";
  /** Module name used by Maven draft inputs. */
  private static final Pattern MODULE_NAME =
      Pattern.compile("(?m)^\\s*(?:open\\s+)?module\\s+([\\w.$]+)\\s*\\{");

  /**
   * Module for Maven draft inputs carrying path, pom and profiles.
   *
   * @param path filesystem path used for Maven draft inputs
   * @param pom XML element
   * @param profiles profile names affecting reactor contents
   */
  record Module(Path path, Element pom, List<String> profiles) {
    /**
     * Reads the Maven module or artifact name used in the draft.
     *
     * @return name used for lookup or display
     */
    String name() { return text(pom, "artifactId"); }
    /**
     * Resolves the declared or inherited group identifier.
     *
     * @return group that owns the item
     */
    String group() { return Optional.ofNullable(text(pom, "groupId")).orElse(text(pom, "parent", "groupId")); }
    /**
     * Checks whether the candidate module supplies application resources.
     *
     * @return whether the application condition holds
     */
    boolean application() {
      return java.util.stream.Stream.concat(nodes(pom, "build", "plugins", "plugin").stream(),
          nodes(pom, "profiles", "profile").stream().flatMap(p -> nodes(p, "build", "plugins", "plugin").stream()))
          .anyMatch(plugin -> "javafx-maven-plugin".equals(text(plugin, "artifactId")));
    }
    /**
     * Checks declared Maven dependencies for the requested artifact.
     *
     * @param other second candidate involved in the comparison
     * @return whether the depends on condition holds
     */
    boolean dependsOn(Module other) {
      return nodes(pom, "dependencies", "dependency").stream()
          .anyMatch(dep -> Objects.equals(other.name(), text(dep, "artifactId"))
              && Objects.equals(other.group(), text(dep, "groupId")));
    }

    /**
     * Finds source-set resource directories containing project views.
     *
     * @return resources included in the current context
     */
    List<Resources> resources() {
      var roots = new ArrayList<Resources>();
      roots.add(new Resources(path.resolve("src/main/resources"), false, profiles));
      roots.add(new Resources(path.resolve("src/test/resources"), true, profiles));
      addResources(roots, pom, profiles);
      boolean apiInBase = previewApi(pom);
      for (Element profile : nodes(pom, "profiles", "profile")) {
        String id = text(profile, "id");
        if (id == null) continue;
        var active = withProfile(profiles, id);
        addResources(roots, profile, active);
        if (previewApi(profile) && !apiInBase) {
          roots.remove(new Resources(path.resolve("src/test/resources"), true, profiles));
          roots.add(new Resources(path.resolve("src/test/resources"), true, active));
        }
      }
      return roots.stream().distinct().toList();
    }

    /**
     * Finds the declared preview API dependency.
     *
     * @param scope scope in which declarations or resources are resolved
     * @return whether the preview API condition holds
     */
    private boolean previewApi(Element scope) {
      return nodes(scope, "dependencies", "dependency").stream()
          .anyMatch(dep -> "designer-preview-api".equals(text(dep, "artifactId")));
    }

    /**
     * Reads the Java feature version declared for application compilation.
     *
     * @return major Java version required or detected
     */
    int javaFeature() {
      return java.util.stream.Stream.of(text(pom, "properties", "maven.compiler.release"),
              text(pom, "properties", "maven.compiler.target"), text(pom, "properties", "java.version"))
          .filter(Objects::nonNull).filter(value -> value.matches("[0-9]{1,2}"))
          .mapToInt(Integer::parseInt).reduce(25, Math::max);
    }

    /**
     * Lists the launch arrangements supported by the prospective configuration.
     *
     * @param active active in the selected set
     * @return the launch arrangements supported by the prospective configuration
     */
    List<String> launchModes(Set<String> active) {
      var selected = nodes(pom, "profiles", "profile").stream()
          .filter(profile -> active.contains(text(profile, "id")))
          .map(Module::launchMode).filter(Objects::nonNull).distinct().toList();
      if (!selected.isEmpty()) return selected;
      String mode = launchMode(pom);
      return mode == null ? List.of() : List.of(mode);
    }

    /**
     * Identifies classpath or module-path operation for a Maven module.
     *
     * @param scope scope in which declarations or resources are resolved
     * @return classpath or module-path launch arrangement
     */
    private static String launchMode(Element scope) {
      String value = nodes(scope, "build", "plugins", "plugin").stream()
          .filter(plugin -> "javafx-maven-plugin".equals(text(plugin, "artifactId")))
          .map(plugin -> text(plugin, "configuration", "runtimePathOption"))
          .filter(Objects::nonNull).findFirst().orElse(text(scope, "properties", "javafx.runtimePathOption"));
      return switch (value == null ? "" : value) {
        case "CLASSPATH" -> "classpath";
        case "MODULEPATH" -> "module-path";
        default -> null;
      };
    }

    /**
     * Collects resource roots declared by the selected Maven element.
     *
     * @param roots roots in declaration order
     * @param scope scope in which declarations or resources are resolved
     * @param active active in declaration order
     */
    private void addResources(List<Resources> roots, Element scope, List<String> active) {
      for (var resource : nodes(scope, "build", "resources", "resource"))
        addResource(roots, text(resource, "directory"), false, active);
      for (var resource : nodes(scope, "build", "testResources", "testResource"))
        addResource(roots, text(resource, "directory"), true, active);
      for (var plugin : nodes(scope, "build", "plugins", "plugin")) {
        if (!"build-helper-maven-plugin".equals(text(plugin, "artifactId"))) continue;
        for (var execution : nodes(plugin, "executions", "execution")) {
          var goals = nodes(execution, "goals", "goal").stream().map(Element::getTextContent).map(String::strip).toList();
          if (!goals.contains("add-test-resource") && !goals.contains("add-resource")) continue;
          for (var resource : nodes(execution, "configuration", "resources", "resource"))
            addResource(roots, text(resource, "directory"), goals.contains("add-test-resource"), active);
        }
      }
    }

    /**
     * Records a Maven resource directory in the prospective setup.
     *
     * @param roots roots in declaration order
     * @param directory filesystem directory used by this operation
     * @param test condition to await or fixture used for this check
     * @param active active in declaration order
     */
    private void addResource(List<Resources> roots, String directory, boolean test, List<String> active) {
      Path resolved = resolve(path, directory);
      if (resolved != null) roots.add(new Resources(resolved, test, active));
    }

    /**
     * Reads the named module declared in the module descriptor.
     *
     * @return the named module declared in the module descriptor
     * @throws IOException if reading or writing the required data fails
     */
    String moduleName() throws IOException {
      String source = text(pom, "build", "sourceDirectory");
      Path root = source == null ? path.resolve("src/main/java") : resolve(path, source);
      if (root == null) return null;
      Path file = root.resolve("module-info.java");
      if (!Files.isRegularFile(file)) return null;
      var matcher = MODULE_NAME.matcher(readText(file));
      return matcher.find() ? matcher.group(1) : null;
    }
  }

  /**
   * Resources for Maven draft inputs carrying directory, test and profiles.
   *
   * @param directory filesystem directory used by this operation
   * @param test condition to await or fixture used for this check
   * @param profiles profile names affecting reactor contents
   */
  record Resources(Path directory, boolean test, List<String> profiles) {}
  /**
   * Reactor for Maven draft inputs carrying root, owner and modules.
   *
   * @param root root from which the search begins
   * @param owner object responsible for the associated state
   * @param modules modules participating in the selected reactor
   */
  record Reactor(Path root, Path owner, List<Module> modules) {}
  /**
   * Link for Maven draft inputs carrying path and profile.
   *
   * @param path filesystem path used for Maven draft inputs
   * @param profile Maven profile selecting these inputs
   */
  private record Link(Path path, String profile) {}

  /**
   * Reads the reactor and module declarations relevant to the chosen view.
   *
   * @param document source document involved in the operation
   * @param boundary path to boundary
   * @return decoded reactor
   * @throws Exception if a reactor POM or its declared sources cannot be loaded for discovery
   */
  static Reactor read(Path document, Path boundary) throws Exception {
    Path directory = document.toRealPath().getParent();
    while (directory != null && inside(directory, boundary) && !Files.isRegularFile(directory.resolve("pom.xml")))
      directory = directory.getParent();
    if (directory == null || !inside(directory, boundary))
      throw new IOException("No Maven project found for " + document);
    Path owner = directory;
    Path root = owner;
    for (Path parent = root.getParent(); parent != null && inside(parent, boundary); parent = parent.getParent()) {
      Path pom = parent.resolve("pom.xml");
      if (Files.isRegularFile(pom)) {
        Path current = root;
        if (links(parent, parse(pom)).stream().anyMatch(link -> link.path().equals(current))) root = parent;
      }
    }
    var modules = new ArrayList<Module>();
    collect(root, root, List.of(), new HashSet<>(), modules);
    return new Reactor(root, owner, List.copyOf(modules));
  }

  /**
   * Checks whether a path belongs to a module.
   *
   * @param directory filesystem directory used by this operation
   * @param boundary path to boundary
   * @return whether the inside condition holds
   */
  private static boolean inside(Path directory, Path boundary) {
    return boundary == null || directory.startsWith(boundary);
  }

  /**
   * Visits reactor modules and collects their declared inputs.
   *
   * @param root root from which the search begins
   * @param directory filesystem directory used by this operation
   * @param profiles profile names affecting reactor contents
   * @param ancestors ancestors in the selected set
   * @param modules modules participating in the selected reactor
   * @throws Exception if a module path is invalid or a reactor POM cannot be read
   */
  private static void collect(Path root, Path directory, List<String> profiles, Set<Path> ancestors, List<Module> modules)
      throws Exception {
    Path pom = directory.resolve("pom.xml");
    if (!Files.isRegularFile(pom) || !directory.toRealPath().startsWith(root) || !ancestors.add(directory)) return;
    if (modules.size() >= 128) throw new IOException("Too many Maven modules for automatic Designer setup");
    Element model = parse(pom);
    modules.add(new Module(directory, model, profiles));
    for (var link : links(directory, model))
      if (link.path().startsWith(root))
        collect(root, link.path(), withProfile(profiles, link.profile()), ancestors, modules);
    ancestors.remove(directory);
  }

  /**
   * Finds Maven modules declared directly or through active profiles.
   *
   * @param base base location or type for the resolution
   * @param pom XML element
   * @return Maven modules declared directly or through active profiles
   */
  private static List<Link> links(Path base, Element pom) {
    var links = new ArrayList<Link>();
    for (Element module : nodes(pom, "modules", "module")) addLink(links, base, module, null);
    for (Element profile : nodes(pom, "profiles", "profile"))
      for (Element module : nodes(profile, "modules", "module"))
        addLink(links, base, module, text(profile, "id"));
    return links.stream().distinct().toList();
  }

  /**
   * Records a module link together with the profile that enables it.
   *
   * @param links links in declaration order
   * @param base base location or type for the resolution
   * @param module Maven or Java module selected for the operation
   * @param profile Maven profile selecting these inputs
   */
  private static void addLink(List<Link> links, Path base, Element module, String profile) {
    Path path = resolve(base, module.getTextContent().strip());
    if (path != null) links.add(new Link(path, profile));
  }

  /**
   * Resolves a Maven-relative path against the declaring project.
   *
   * @param base base location or type for the resolution
   * @param path location or property path to resolve
   * @return resolved filesystem path
   */
  private static Path resolve(Path base, String path) {
    if (path == null) return null;
    String expanded = path.replace("${project.basedir}", base.toString()).replace("${basedir}", base.toString());
    if (expanded.contains("${")) return null;
    return base.resolve(expanded).normalize();
  }

  /**
   * Associates an input with the profile required to activate it.
   *
   * @param profiles profile names affecting reactor contents
   * @param profile Maven profile selecting these inputs
   * @return matching text entries for Maven draft inputs
   */
  private static List<String> withProfile(List<String> profiles, String profile) {
    if (profile == null || profiles.contains(profile)) return profiles;
    var selected = new ArrayList<>(profiles);
    selected.add(profile);
    return List.copyOf(selected);
  }

  /**
   * Reads the project's POM as XML for setup discovery.
   *
   * @param pom filesystem path
   * @return parsed representation of the supplied input
   * @throws Exception if the POM cannot be read or its XML cannot be parsed
   */
  private static Element parse(Path pom) throws Exception {
    var factory = DocumentBuilderFactory.newInstance();
    factory.setNamespaceAware(true);
    factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
    factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
    factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
    var builder = factory.newDocumentBuilder();
    try {
      return builder.parse(new org.xml.sax.InputSource(new java.io.StringReader(readText(pom))))
          .getDocumentElement();
    } catch (SAXException error) {
      throw new IOException("Cannot read Maven project " + pom + ": " + error.getMessage(), error);
    }
  }

  /**
   * Reads the text content of the selected POM element.
   *
   * @param file file read or updated by the operation
   * @return the text content of the selected POM element
   * @throws IOException if reading or writing the required data fails
   */
  static String readText(Path file) throws IOException {
    try (var input = Files.newInputStream(file)) {
      byte[] bytes = input.readNBytes(1024 * 1024 + 1);
      if (bytes.length > 1024 * 1024) throw new IOException("Project metadata exceeds 1 MiB: " + file);
      return new String(bytes, StandardCharsets.UTF_8);
    }
  }

  /**
   * Extracts the named Maven value from its XML element.
   *
   * @param parent enclosing element or owner from which lookup begins
   * @param path location or property path to resolve
   * @return text to read or replace
   */
  private static String text(Element parent, String... path) {
    var matches = nodes(parent, path);
    return matches.isEmpty() ? null : matches.getFirst().getTextContent().strip();
  }

  /**
   * Selects the matching child elements in the Maven document.
   *
   * @param parent enclosing element or owner from which lookup begins
   * @param path location or property path to resolve
   * @return nodes participating in the current traversal
   */
  private static List<Element> nodes(Element parent, String... path) {
    List<Element> current = List.of(parent);
    for (String part : path) {
      var children = new ArrayList<Element>();
      for (var element : current)
        for (var child = element.getFirstChild(); child != null; child = child.getNextSibling())
          if (child instanceof Element e && part.equals(e.getLocalName())) children.add(e);
      current = children;
    }
    return current;
  }
}
