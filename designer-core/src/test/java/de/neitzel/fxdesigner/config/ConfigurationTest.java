package de.neitzel.fxdesigner.config;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import de.neitzel.fxdesigner.host.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

/** Verifies configuration behavior. */
class ConfigurationTest {

  /** Creates the ConfigurationTest fixture. */
  ConfigurationTest() {}

  /** Root from which the search begins. */
  @TempDir Path root;
  /** JSON input to parse or validate. */
  private final ObjectMapper json = new ObjectMapper();

  /**
   * Supplies a schema-valid project configuration to the fixture.
   *
   * @return predicate checked before accepting the result
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private ObjectNode valid() throws Exception {
    return (ObjectNode) json.readTree(ConfigurationHostContract.VALID);
  }

  /**
   * Constructs a configuration context for the selection tests.
   *
   * @param n instance of {@code ObjectNode} used for context
   * @return designer configuration context
   */
  private ObjectNode context(ObjectNode n) {
    return (ObjectNode) n.path("contexts").path("desktop");
  }

  /**
   * Runs the fixture configuration through schema validation.
   *
   * @param n instance of {@code ObjectNode} used for validate
   */
  private void validate(ObjectNode n) {
    ConfigurationFiles.validate(
        n.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8), "configuration");
  }

  /**
   * Verifies that preview deadlines are bounded and ordered.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void previewDeadlinesAreBoundedAndOrdered() throws Exception {
    var n = valid();
    var preview = (ObjectNode) context(n).get("preview");
    preview.put("requestTimeoutSeconds", 40).put("readinessTimeoutSeconds", 25);
    Path file = root.resolve("timeouts.json");
    Files.writeString(file, n.toString());
    assertEquals(
        40,
        ConfigurationFiles.load(file).contexts().get("desktop").preview().requestTimeoutSeconds());
    preview.put("requestTimeoutSeconds", 0);
    assertThrows(ConfigurationException.class, () -> validate(n));
    preview.put("requestTimeoutSeconds", 10);
    Files.writeString(file, n.toString());
    assertThrows(IllegalArgumentException.class, () -> ConfigurationFiles.load(file));
  }

  /**
   * Verifies that packaged fixtures validate.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void packagedFixturesValidate() throws Exception {
    for (String name : List.of("classpath-module", "module-path-test")) {
      try (var in = getClass().getResourceAsStream("/configuration/" + name + ".json")) {
        assertNotNull(in);
        ConfigurationFiles.validate(in.readAllBytes(), "configuration");
      }
    }
  }

  /**
   * Verifies that strict schema rejects versions unknown fields missing conditional fields and duplicate keys.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void strictSchemaRejectsVersionsUnknownFieldsMissingConditionalFieldsAndDuplicateKeys()
      throws Exception {
    validate(valid());
    var n = valid();
    n.put("schemaVersion", "2.0");
    assertThrows(ConfigurationException.class, () -> validate(n));
    var unknown = valid();
    context(unknown).put("typo", true);
    assertThrows(ConfigurationException.class, () -> validate(unknown));
    var module = valid();
    context(module).put("launchMode", "module-path");
    assertThrows(ConfigurationException.class, () -> validate(module));
    context(module).putObject("modulePath").put("entryModule", "app");
    validate(module);
    var preview = valid();
    ((ObjectNode) context(preview).get("preview")).put("sourceSet", "module");
    assertThrows(ConfigurationException.class, () -> validate(preview));
    ((ObjectNode) context(preview).get("preview")).put("module", "preview");
    validate(preview);
    assertThrows(
        ConfigurationException.class,
        () ->
            ConfigurationFiles.validate(
                "{\"schemaVersion\":\"1.0\",\"schemaVersion\":\"1.0\"}".getBytes(),
                "configuration"));
    assertThrows(
        ConfigurationException.class,
        () ->
            ConfigurationFiles.validate(
                (ConfigurationHostContract.VALID + " {}").getBytes(), "configuration"));
    assertThrows(
        ConfigurationException.class,
        () ->
            ConfigurationFiles.validate(
                new byte[ConfigurationFiles.MAX_BYTES + 1], "configuration"));
  }

  /** Verifies that empty null and over nested JSON fail as configuration errors. */
  @Test
  void emptyNullAndOverNestedJsonFailAsConfigurationErrors() {
    for (String value : List.of("", "null", "[".repeat(40) + "0" + "]".repeat(40)))
      assertThrows(
          ConfigurationException.class,
          () -> ConfigurationFiles.validate(value.getBytes(), "configuration"));
    assertThrows(
        ConfigurationException.class,
        () -> new ContextCatalog.MavenModule(Path.of("relative"), List.of(), Set.of()));
  }

  /**
   * Verifies that select ambiguous remembered inherited and no match.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void selectAmbiguousRememberedInheritedAndNoMatch() throws Exception {
    var base = ConfigurationHostContract.fixture(root);
    var n = valid();
    ((ObjectNode) n.get("contexts")).set("other", context(n).deepCopy());
    Files.writeString(base.configuration(), n.toString());
    var catalog =
        new ContextCatalog(
            base.configuration(),
            ConfigurationFiles.load(base.configuration()),
            List.of(new ContextCatalog.MavenModule(root, List.of(root.resolve("src")), Set.of())));
    Path view = root.resolve("src/View.fxml");
    assertEquals(2, catalog.select(view, Optional.empty(), Optional.empty()).candidates().size());
    assertTrue(catalog.select(view, Optional.empty(), Optional.empty()).selected().isEmpty());
    assertEquals(
        "other",
        catalog.select(view, Optional.empty(), Optional.of("other")).selected().orElseThrow());
    assertTrue(catalog.select(view, Optional.empty(), Optional.of("removed")).selected().isEmpty());
    Path external = Files.writeString(root.resolve("Component.fxml"), "component");
    assertTrue(catalog.select(external, Optional.empty(), Optional.empty()).candidates().isEmpty());
    assertEquals(
        "desktop",
        catalog
            .select(external, Optional.of("desktop"), Optional.of("other"))
            .selected()
            .orElseThrow());
    assertThrows(
        ConfigurationException.class,
        () -> catalog.select(view, Optional.of("removed"), Optional.empty()));
  }

  /**
   * Verifies that module paths must belong to effective reactor including symlink escapes.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void modulePathsMustBelongToEffectiveReactorIncludingSymlinkEscapes() throws Exception {
    var base = ConfigurationHostContract.fixture(root);
    Path fake = Files.createDirectories(root.resolve("unlisted"));
    Files.writeString(fake.resolve("pom.xml"), "<project/>");
    var n = valid();
    context(n).put("applicationModule", "unlisted");
    Files.writeString(base.configuration(), n.toString());
    var model =
        List.of(new ContextCatalog.MavenModule(root, List.of(root.resolve("src")), Set.of()));
    assertThrows(
        ConfigurationException.class,
        () ->
            new ContextCatalog(
                base.configuration(), ConfigurationFiles.load(base.configuration()), model));
    context(n).put("applicationModule", "missing");
    Files.writeString(base.configuration(), n.toString());
    assertThrows(
        ConfigurationException.class,
        () ->
            new ContextCatalog(
                base.configuration(), ConfigurationFiles.load(base.configuration()), model));
    context(n).put("applicationModule", root.toString());
    Files.writeString(base.configuration(), n.toString());
    assertThrows(
        ConfigurationException.class,
        () ->
            new ContextCatalog(
                base.configuration(), ConfigurationFiles.load(base.configuration()), model));
    Path outside = Files.createTempDirectory("designer-outside-");
    try {
      Files.createSymbolicLink(root.resolve("escape"), outside);
      context(n).put("applicationModule", "escape");
      Files.writeString(base.configuration(), n.toString());
      assertThrows(
          ConfigurationException.class,
          () ->
              new ContextCatalog(
                  base.configuration(), ConfigurationFiles.load(base.configuration()), model));
    } finally {
      Files.deleteIfExists(outside);
    }
  }

  /**
   * Verifies that dependency source roots and preview module participate in matching.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void dependencySourceRootsAndPreviewModuleParticipateInMatching() throws Exception {
    var base = ConfigurationHostContract.fixture(root);
    Path app = Files.createDirectories(root.resolve("app")),
        shared = Files.createDirectories(root.resolve("shared")),
        preview = Files.createDirectories(root.resolve("preview"));
    for (Path p : List.of(app, shared, preview)) {
      Files.writeString(p.resolve("pom.xml"), "<project/>");
      Files.createDirectories(p.resolve("src"));
    }
    var n = valid();
    context(n).put("applicationModule", "app");
    var p = (ObjectNode) context(n).get("preview");
    p.put("sourceSet", "module");
    p.put("module", "preview");
    Files.writeString(base.configuration(), n.toString());
    var model =
        List.of(
            new ContextCatalog.MavenModule(root, List.of(), Set.of()),
            new ContextCatalog.MavenModule(app, List.of(app.resolve("src")), Set.of(shared)),
            new ContextCatalog.MavenModule(shared, List.of(shared.resolve("src")), Set.of()),
            new ContextCatalog.MavenModule(preview, List.of(preview.resolve("src")), Set.of()));
    var catalog =
        new ContextCatalog(
            base.configuration(), ConfigurationFiles.load(base.configuration()), model);
    Path component = Files.writeString(shared.resolve("src/Card.fxml"), "component");
    assertEquals(
        "desktop",
        catalog.select(component, Optional.empty(), Optional.empty()).selected().orElseThrow());
  }

  /**
   * Verifies that profile specific reactor views and explicit module access are required.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void profileSpecificReactorViewsAndExplicitModuleAccessAreRequired() throws Exception {
    var base = ConfigurationHostContract.fixture(root);
    var n = valid();
    context(n).putArray("mavenProfiles").add("preview");
    context(n).put("launchMode", "module-path");
    var access = context(n).putObject("modulePath").put("entryModule", "example.app");
    access.putArray("addOpens").add("example.app/example.model=ALL-UNNAMED");
    Files.writeString(base.configuration(), n.toString());
    var config = ConfigurationFiles.load(base.configuration());
    var modules =
        List.of(new ContextCatalog.MavenModule(root, List.of(root.resolve("src")), Set.of()));
    assertThrows(
        ConfigurationException.class,
        () -> new ContextCatalog(base.configuration(), config, modules));
    assertThrows(
        ConfigurationException.class,
        () ->
            new ContextCatalog(
                base.configuration(),
                config,
                Map.of("desktop", new ContextCatalog.ReactorView(List.of("wrong"), modules))));
    assertNotNull(
        new ContextCatalog(
            base.configuration(),
            config,
            Map.of("desktop", new ContextCatalog.ReactorView(List.of("preview"), modules))));
    access.putArray("addOpens").add("--add-opens=anything");
    Files.writeString(base.configuration(), n.toString());
    assertThrows(
        ConfigurationException.class,
        () ->
            new ContextCatalog(
                base.configuration(),
                ConfigurationFiles.load(base.configuration()),
                Map.of("desktop", new ContextCatalog.ReactorView(List.of("preview"), modules))));
  }

  /**
   * Verifies that local mappings verify installations roles and preserve remembered choice.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void localMappingsVerifyInstallationsRolesAndPreserveRememberedChoice() throws Exception {
    Files.writeString(root.resolve("neitzel-fx-designer.json"), ConfigurationHostContract.VALID);
    Path home = Path.of(System.getProperty("java.home"));
    Path local = root.resolve("local.json");
    var n = json.createObjectNode().put("schemaVersion", "1.0");
    n.putObject("runtimes").putObject("java").put("build", home.toString());
    n.putObject("rememberedContexts")
        .put(root.resolve("neitzel-fx-designer.json").toRealPath().toUri().toString(), "desktop");
    Files.writeString(local, n.toString());
    var settings = LocalSettings.load(local);
    assertEquals(
        Runtime.version().feature(),
        settings
            .resolve("java", HostServices.RuntimeRole.BUILD)
            .toCompletableFuture()
            .get()
            .javaFeature());
    assertThrows(
        ExecutionException.class,
        () ->
            settings.resolve("java", HostServices.RuntimeRole.TARGET).toCompletableFuture().get());
    assertEquals(
        "desktop", settings.remembered(root.resolve("neitzel-fx-designer.json")).orElseThrow());
    LocalSettings.remember(local, root.resolve("neitzel-fx-designer.json"), "other");
    assertEquals(
        "other",
        LocalSettings.load(local)
            .remembered(root.resolve("neitzel-fx-designer.json").toRealPath())
            .orElseThrow());
    ((ObjectNode) n.path("runtimes").path("java")).put("target", root.toString());
    Files.writeString(local, n.toString());
    assertThrows(
        ExecutionException.class,
        () ->
            LocalSettings.load(local)
                .resolve("java", HostServices.RuntimeRole.TARGET)
                .toCompletableFuture()
                .get());
    ((ObjectNode) n.path("runtimes").path("java")).put("target", "relative");
    Files.writeString(local, n.toString());
    assertThrows(ConfigurationException.class, () -> LocalSettings.load(local));
  }

  /**
   * Verifies that gate reports capabilities and runtime requirements separately without fallback.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void gateReportsCapabilitiesAndRuntimeRequirementsSeparatelyWithoutFallback() throws Exception {
    var catalog = ConfigurationHostContract.fixture(root);
    var n = valid();
    context(n).put("targetJava", 99);
    Files.writeString(catalog.configuration(), n.toString());
    catalog =
        new ContextCatalog(
            catalog.configuration(),
            ConfigurationFiles.load(catalog.configuration()),
            List.of(new ContextCatalog.MavenModule(root, List.of(root.resolve("src")), Set.of())));
    var diagnostics = new ArrayList<HostServices.Diagnostic>();
    var install =
        new HostServices.RuntimeInstallation(Path.of(System.getProperty("java.home")), 25);
    var host =
        new HostServices(
            uri ->
                CompletableFuture.failedFuture(
                    new AssertionError("Documents must not be accessed")),
            (r, o) -> {
              throw new AssertionError("Build must not run");
            },
            (name, role) -> CompletableFuture.completedFuture(install),
            location -> CompletableFuture.completedFuture(null),
            diagnostics::add,
            new SessionScope());
    var gate = new ConfigurationGate(host);
    var checked = catalog;
    assertThrows(
        ExecutionException.class,
        () -> gate.check(checked, "desktop", Set.of()).toCompletableFuture().get());
    assertEquals(1, diagnostics.size());
    context(n).put("targetJava", 21);
    context(n).putArray("requiredCapabilities").add("unknown");
    Files.writeString(catalog.configuration(), n.toString());
    var capCatalog =
        new ContextCatalog(
            catalog.configuration(),
            ConfigurationFiles.load(catalog.configuration()),
            List.of(new ContextCatalog.MavenModule(root, List.of(root.resolve("src")), Set.of())));
    assertThrows(
        ExecutionException.class,
        () -> gate.check(capCatalog, "desktop", Set.of()).toCompletableFuture().get());
    assertNotNull(gate.check(capCatalog, "desktop", Set.of("unknown")).toCompletableFuture().get());
  }
}
