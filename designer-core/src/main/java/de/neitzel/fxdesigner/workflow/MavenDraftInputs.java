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
  static final String EXAMPLES = "META-INF/neitzel-fx-designer/examples.properties";
  private static final Pattern MODULE_NAME =
      Pattern.compile("(?m)^\\s*(?:open\\s+)?module\\s+([\\w.$]+)\\s*\\{");

  record Module(Path path, Element pom, List<String> profiles) {
    String name() { return text(pom, "artifactId"); }
    String group() { return Optional.ofNullable(text(pom, "groupId")).orElse(text(pom, "parent", "groupId")); }
    boolean application() {
      return java.util.stream.Stream.concat(nodes(pom, "build", "plugins", "plugin").stream(),
          nodes(pom, "profiles", "profile").stream().flatMap(p -> nodes(p, "build", "plugins", "plugin").stream()))
          .anyMatch(plugin -> "javafx-maven-plugin".equals(text(plugin, "artifactId")));
    }
    boolean dependsOn(Module other) {
      return nodes(pom, "dependencies", "dependency").stream()
          .anyMatch(dep -> Objects.equals(other.name(), text(dep, "artifactId"))
              && Objects.equals(other.group(), text(dep, "groupId")));
    }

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

    private boolean previewApi(Element scope) {
      return nodes(scope, "dependencies", "dependency").stream()
          .anyMatch(dep -> "designer-preview-api".equals(text(dep, "artifactId")));
    }

    int javaFeature() {
      return java.util.stream.Stream.of(text(pom, "properties", "maven.compiler.release"),
              text(pom, "properties", "maven.compiler.target"), text(pom, "properties", "java.version"))
          .filter(Objects::nonNull).filter(value -> value.matches("[0-9]{1,2}"))
          .mapToInt(Integer::parseInt).reduce(25, Math::max);
    }

    List<String> launchModes(Set<String> active) {
      var selected = nodes(pom, "profiles", "profile").stream()
          .filter(profile -> active.contains(text(profile, "id")))
          .map(Module::launchMode).filter(Objects::nonNull).distinct().toList();
      if (!selected.isEmpty()) return selected;
      String mode = launchMode(pom);
      return mode == null ? List.of() : List.of(mode);
    }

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

    private void addResource(List<Resources> roots, String directory, boolean test, List<String> active) {
      Path resolved = resolve(path, directory);
      if (resolved != null) roots.add(new Resources(resolved, test, active));
    }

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

  record Resources(Path directory, boolean test, List<String> profiles) {}
  record Reactor(Path root, Path owner, List<Module> modules) {}
  private record Link(Path path, String profile) {}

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

  private static boolean inside(Path directory, Path boundary) {
    return boundary == null || directory.startsWith(boundary);
  }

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

  private static List<Link> links(Path base, Element pom) {
    var links = new ArrayList<Link>();
    for (Element module : nodes(pom, "modules", "module")) addLink(links, base, module, null);
    for (Element profile : nodes(pom, "profiles", "profile"))
      for (Element module : nodes(profile, "modules", "module"))
        addLink(links, base, module, text(profile, "id"));
    return links.stream().distinct().toList();
  }

  private static void addLink(List<Link> links, Path base, Element module, String profile) {
    Path path = resolve(base, module.getTextContent().strip());
    if (path != null) links.add(new Link(path, profile));
  }

  private static Path resolve(Path base, String path) {
    if (path == null) return null;
    String expanded = path.replace("${project.basedir}", base.toString()).replace("${basedir}", base.toString());
    if (expanded.contains("${")) return null;
    return base.resolve(expanded).normalize();
  }

  private static List<String> withProfile(List<String> profiles, String profile) {
    if (profile == null || profiles.contains(profile)) return profiles;
    var selected = new ArrayList<>(profiles);
    selected.add(profile);
    return List.copyOf(selected);
  }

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

  static String readText(Path file) throws IOException {
    try (var input = Files.newInputStream(file)) {
      byte[] bytes = input.readNBytes(1024 * 1024 + 1);
      if (bytes.length > 1024 * 1024) throw new IOException("Project metadata exceeds 1 MiB: " + file);
      return new String(bytes, StandardCharsets.UTF_8);
    }
  }

  private static String text(Element parent, String... path) {
    var matches = nodes(parent, path);
    return matches.isEmpty() ? null : matches.getFirst().getTextContent().strip();
  }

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
