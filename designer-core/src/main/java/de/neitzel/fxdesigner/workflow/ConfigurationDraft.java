package de.neitzel.fxdesigner.workflow;

import com.fasterxml.jackson.databind.ObjectMapper;
import de.neitzel.fxdesigner.build.DesignerVersion;
import de.neitzel.fxdesigner.config.ConfigurationFiles;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.regex.Pattern;

/**
 * Proposed shared configuration and optional provider templates, before any project files change.
 *
 * @param configuration shared project configuration
 * @param json JSON input to parse or validate
 * @param scaffold proposed source files required for project setup
 */
public record ConfigurationDraft(Path configuration, String json, Map<Path, String> scaffold) {
  /** Java type used by configuration draft. */
  private static final Pattern JAVA_TYPE = Pattern.compile("[A-Za-z_$][\\w$]*(?:\\.[A-Za-z_$][\\w$]*)+");
  /** Scaffold provider identifier {@code designer.preview.DesignerPreviewProvider}. */
  private static final String SCAFFOLD_PROVIDER = "designer.preview.DesignerPreviewProvider";

  /**
   * Creates configuration draft from configuration, JSON and scaffold.
   *
   * @param configuration shared project configuration
   * @param json JSON input to parse or validate
   * @param scaffold proposed source files required for project setup
   */
  public ConfigurationDraft {
    scaffold = Map.copyOf(scaffold);
  }

  /** Review contract for configuration draft. */
  @FunctionalInterface
  public interface Review {
    /**
     * Asks the host to review the proposed configuration before publication.
     *
     * @param proposal proposed setup that the user may accept or dismiss
     * @return whether the confirm condition holds
     * @throws Exception if the review cannot be completed or the approved files cannot be published
     */
    boolean confirm(ConfigurationDraft proposal) throws Exception;
  }

  /**
   * Formats the proposed changes for the host's confirmation dialog.
   *
   * @return formatted text
   */
  public String reviewText() {
    if (scaffold.isEmpty()) return configuration + "\n\n" + json;
    return configuration + "\n\n" + json
        + "\n\nProvider scaffold files:\n" + String.join("\n", scaffold.keySet().stream().sorted().map(Path::toString).toList())
        + "\n\nComplete the provider with sample data and services before using the preview. The Maven POM stays as it is.";
  }

  /**
   * Writes the approved scaffolding and configuration for a new project.
   *
   * @return resolved location for configuration draft
   * @throws IOException if reading or writing the required data fails
   */
  Path publish() throws IOException {
    if (Files.exists(configuration)) return configuration;
    Path root = configuration.getParent();
    for (var entry : new TreeMap<>(scaffold).entrySet())
      ProjectSetup.writeMissing(root, entry.getKey(), entry.getValue().getBytes(StandardCharsets.UTF_8));
    ProjectSetup.writeMissing(root, configuration, json.getBytes(StandardCharsets.UTF_8));
    return configuration;
  }

  /**
   * Provider for configuration draft carrying module, test and profiles.
   *
   * @param module Maven or Java module selected for the operation
   * @param test condition to await or fixture used for this check
   * @param profiles profile names affecting reactor contents
   * @param type declared type or category
   */
  private record Provider(MavenDraftInputs.Module module, boolean test, List<String> profiles, String type) {}

  /**
   * Inspects the reactor for candidate application resources and preview providers.
   *
   * @param document source document involved in the operation
   * @param workspace path to workspace
   * @param choice host callback that asks the user to resolve an ambiguous project setup choice
   * @return callback requesting fresh target metadata
   * @throws Exception if the application's Maven reactor, resources or example-provider declarations cannot be read
   */
  public static ConfigurationDraft discover(Path document, Path workspace, ProjectSetup.Choice choice) throws Exception {
    Path file = document.toRealPath();
    var reactor = MavenDraftInputs.read(file, workspace);
    var owner = reactor.modules().stream().filter(module -> module.path().equals(reactor.owner())).findFirst().orElseThrow();
    var applications = new TreeMap<String, MavenDraftInputs.Module>();
    if (!owner.application()) {
      for (var module : reactor.modules())
        if (module.application() && module.dependsOn(owner)) applications.put(relative(reactor.root(), module.path()), module);
    }
    MavenDraftInputs.Module application = applications.isEmpty() ? owner
        : applications.get(select(choice, "Application module for " + file.getFileName(), applications.keySet()));
    var paths = new TreeMap<String, List<List<String>>>();
    for (var module : reactor.modules()) {
      if (!module.path().equals(owner.path())) continue;
      for (var root : module.resources()) {
        if (file.startsWith(root.directory()))
          paths.computeIfAbsent(relative(root.directory(), file), key -> new ArrayList<>()).add(root.profiles());
      }
    }
    String resource = select(choice, "FXML resource path for " + file.getFileName(), paths.keySet());
    if (resource.startsWith("/") || resource.contains("\\") || Arrays.asList(resource.split("/")).contains(".."))
      throw new IOException("Use a classpath-relative FXML resource path");
    var examples = examplesFor(reactor, application, resource);
    Provider provider = null;
    String defaultExample = null;
    Map<Path, String> scaffold = Map.of();
    if (examples.isEmpty()) {
      provider = new Provider(application, true, application.profiles(), SCAFFOLD_PROVIDER);
      defaultExample = "sample";
      scaffold = providerScaffold(application.path(), file, resource);
    } else {
      var labels = new TreeMap<String, Provider>();
      for (Provider possible : examples.keySet()) {
        String label = possible.type() + " · " + relative(reactor.root(), possible.module().path())
            + " · " + (possible.test() ? "test sources" : "main sources")
            + (possible.profiles().isEmpty() ? "" : " · " + String.join(", ", possible.profiles()));
        labels.put(label, possible);
      }
      provider = labels.get(select(choice, "Preview provider for " + file.getFileName(), labels.keySet()));
      if (examples.get(provider).size() == 1) defaultExample = examples.get(provider).iterator().next();
    }

    var profiles = new TreeSet<>(application.profiles());
    profiles.addAll(provider.profiles());
    addResourceProfiles(profiles, paths.getOrDefault(resource, List.of()), choice);
    String appModule = application.moduleName();
    String previewModule = provider.test() ? null : provider.module().moduleName();
    String entryModule = previewModule == null ? appModule : previewModule;
    String launchMode = entryModule == null ? "classpath" : "module-path";
    var declaredModes = application.launchModes(profiles);
    if (!declaredModes.isEmpty())
      launchMode = select(choice, "Preview launch mode for " + file.getFileName(), declaredModes);
    else if (entryModule != null && (appModule == null || previewModule == null))
      launchMode = select(choice, "Preview launch mode for " + file.getFileName(), List.of("classpath", "module-path"));
    if (launchMode.equals("module-path") && entryModule == null)
      entryModule = select(choice, "Entry module for the preview", List.of());
    var root = new ObjectMapper().createObjectNode();
    root.put("schemaVersion", "1.0");
    String contextName = Optional.ofNullable(application.name()).orElse("application").replaceAll("[^A-Za-z0-9_.-]", "-");
    if (!contextName.matches("^[A-Za-z_].*")) contextName = "app-" + contextName;
    var context = root.putObject("contexts").putObject(contextName.substring(0, Math.min(128, contextName.length())));
    context.put("applicationModule", relative(reactor.root(), application.path()));
    if (!profiles.isEmpty()) profiles.forEach(context.putArray("mavenProfiles")::add);
    context.put("launchMode", launchMode);
    int java = Math.max(application.javaFeature(), provider.module().javaFeature());
    for (var module : reactor.modules())
      if (application.path().startsWith(module.path()) || provider.module().path().startsWith(module.path()))
        java = Math.max(java, module.javaFeature());
    context.put("buildRuntime", "java" + java).put("targetRuntime", "java" + java)
        .put("buildJava", java).put("targetJava", java);
    var preview = context.putObject("preview");
    preview.put("sourceSet", provider.test() ? "test" : "module");
    if (!provider.test()) preview.put("module", relative(reactor.root(), provider.module().path()));
    preview.put("provider", provider.type());
    if (defaultExample != null) preview.put("defaultExample", defaultExample);
    if (launchMode.equals("module-path")) context.putObject("modulePath").put("entryModule", entryModule);
    String json = root.toPrettyString() + "\n";
    ConfigurationFiles.validate(json.getBytes(StandardCharsets.UTF_8), "configuration");
    return new ConfigurationDraft(reactor.root().resolve(ProjectSetup.CONFIGURATION), json, scaffold);
  }

  /**
   * Adds the profiles needed to include the selected FXML resources.
   *
   * @param selected entry or state selected by the caller
   * @param alternatives alternatives in declaration order
   * @param choice host callback that asks the user to resolve an ambiguous project setup choice
   * @throws Exception if the Maven declarations for the selected resource cannot be resolved
   */
  private static void addResourceProfiles(Set<String> selected, List<List<String>> alternatives,
      ProjectSetup.Choice choice) throws Exception {
    var options = new TreeMap<String, Set<String>>();
    for (var required : alternatives) {
      var extra = new TreeSet<>(required);
      extra.removeAll(selected);
      if (extra.isEmpty()) return;
      options.put(String.join(", ", extra), extra);
    }
    if (!options.isEmpty()) selected.addAll(options.get(select(choice, "Maven profiles for the FXML resource", options.keySet())));
  }

  /**
   * Locates preview examples associated with the opened view.
   *
   * @param reactor effective Maven reactor for this selection
   * @param application application project or model selected for this operation
   * @param resource resource name or location to resolve
   * @return preview examples associated with the opened view
   * @throws IOException if reading or writing the required data fails
   */
  private static Map<Provider, Set<String>> examplesFor(MavenDraftInputs.Reactor reactor,
      MavenDraftInputs.Module application, String resource) throws IOException {
    var examples = new LinkedHashMap<Provider, Set<String>>();
    for (var module : reactor.modules()) {
      for (var root : module.resources()) {
        if (root.test() && !module.path().equals(application.path())) continue;
        Path descriptor = root.directory().resolve(MavenDraftInputs.EXAMPLES);
        if (!Files.isRegularFile(descriptor) || !descriptor.toRealPath().startsWith(reactor.root())) continue;
        var properties = new Properties();
        properties.load(new StringReader(MavenDraftInputs.readText(descriptor)));
        int count = Integer.parseInt(properties.getProperty("count", "0"));
        if (!"1".equals(properties.getProperty("format")) || count < 1 || count > 1024)
          throw new IOException("Invalid preview description in " + descriptor);
        for (int i = 0; i < count; i++) {
          String prefix = "example." + i + ".";
          if (!resource.equals(properties.getProperty(prefix + "viewResource"))) continue;
          String provider = properties.getProperty(prefix + "providerClass", "");
          String id = properties.getProperty(prefix + "id", "");
          if (!JAVA_TYPE.matcher(provider).matches() || id.isBlank())
            throw new IOException("Invalid preview provider or example ID in " + descriptor);
          var candidate = new Provider(module, root.test(), root.profiles(), provider);
          examples.computeIfAbsent(candidate, key -> new TreeSet<>()).add(id);
        }
      }
    }
    return examples;
  }

  /**
   * Selects a setup candidate or delegates an ambiguous choice to the host.
   *
   * @param choice host callback that asks the user to resolve an ambiguous project setup choice
   * @param question prompt explaining the setup choice to present to the user
   * @param candidates eligible alternatives in the current selection
   * @return selected text
   * @throws Exception if the host cannot resolve the ambiguous configuration choice
   */
  private static String select(ProjectSetup.Choice choice, String question, Collection<String> candidates)
      throws Exception {
    if (candidates.size() == 1) return candidates.iterator().next();
    String answer = choice.ask(question, List.copyOf(candidates));
    if (answer == null || answer.isBlank()) throw new CancellationException("Designer setup cancelled");
    if (!candidates.isEmpty() && !candidates.contains(answer.strip())) throw new IOException("Invalid selection: " + answer);
    return answer.strip();
  }

  /**
   * Expresses a path relative to the project root for portable configuration.
   *
   * @param base base location or type for the resolution
   * @param path filesystem path used for configuration draft
   * @return project-relative path for the shared configuration
   */
  private static String relative(Path base, Path path) {
    String relative = base.relativize(path).toString().replace(java.io.File.separatorChar, '/');
    return relative.isEmpty() ? "." : relative;
  }

  /**
   * Produces source for a proposed provider before the user approves writing it.
   *
   * @param application application project or model selected for this operation
   * @param document source document involved in the operation
   * @param resource resource name or location to resolve
   * @return proposed provider files and the source to write
   * @throws IOException if reading or writing the required data fails
   */
  private static Map<Path, String> providerScaffold(Path application, Path document, String resource) throws IOException {
    var model = Pattern.compile("<\\?neitzel-model\\s+([^?\\s]+)\\s*\\?>").matcher(MavenDraftInputs.readText(document));
    String type = model.find() && JAVA_TYPE.matcher(model.group(1)).matches() ? model.group(1) : "java.lang.Object";
    String componentPackage = resource.contains("/") ? resource.substring(0, resource.lastIndexOf('/')).replace('/', '.') : "designer.preview";
    if (!Pattern.matches("[A-Za-z_$][\\w$]*(?:\\.[A-Za-z_$][\\w$]*)*", componentPackage)) componentPackage = "designer.preview";
    Path folder = application.resolve("designer-preview-scaffold");
    return Map.of(
        folder.resolve("DesignerPreviewProvider.java.template"), """
            package designer.preview;

            import de.neitzel.fxdesigner.preview.PreviewProvider;
            import de.neitzel.fxdesigner.preview.PreviewSession;

            public final class DesignerPreviewProvider implements PreviewProvider<%1$s, Object> {
              public Class<%1$s> modelType() { return %1$s.class; }

              public PreviewSession<%1$s, Object> open(String exampleId) {
                // Build a fresh sample model and preview dependencies. Release them in close().
                throw new UnsupportedOperationException("Complete the application's preview provider");
              }
            }
            """.formatted(type),
        folder.resolve("examples.properties.template"), """
            format=1
            count=1
            example.0.id=sample
            example.0.label=Sample data
            example.0.modelType=%s
            example.0.providerClass=%s
            example.0.viewResource=%s
            example.0.componentPackage=%s
            """.formatted(type, SCAFFOLD_PROVIDER, resource, componentPackage),
        folder.resolve("README.md"), """
            # Designer preview provider

            Add `de.neitzel.fxdesigner:designer-preview-api:%s` with test scope in this application's Maven module. If you use an opt-in profile, add its ID to `mavenProfiles` in `neitzel-fx-designer.json`.

            Complete the provider's Model type and `open` method. Return a fresh sample Model and an isolated DI context for each session. Use `ViewDependencies` on the current FX API, or the legacy `ApplicationContext` when the application uses the legacy FX loader. Update `modelType` in the example description to match.

            Copy `DesignerPreviewProvider.java.template` to `src/test/java/designer/preview/DesignerPreviewProvider.java`. Add the example description to `src/test/resources/META-INF/neitzel-fx-designer/examples.properties`, merging it if a catalog already exists. Then open the View in the Designer and run **Build and Refresh**.
            """.formatted(DesignerVersion.value()));
  }
}
