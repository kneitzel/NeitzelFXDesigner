package de.neitzel.fxdesigner.workflow;

import de.neitzel.fxdesigner.build.DesignerVersion;
import static org.junit.jupiter.api.Assertions.*;

import de.neitzel.fxdesigner.config.ConfigurationFiles;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.List;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Verifies configuration draft behavior. */
class ConfigurationDraftTest {

  /** Creates the ConfigurationDraftTest fixture. */
  ConfigurationDraftTest() {}

  /** Project owning the resources. */
  @TempDir Path project;

  /**
   * Verifies that configuration draft finds the profile and test provider for the opened contact book view.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void findsTheProfileAndTestProviderForTheOpenedContactBookView() throws Exception {
    Path root = Path.of("../examples/contact-book").toRealPath();
    Path fxml = root.resolve("src/main/resources/de/neitzel/contactbook/view/AddressEditor.fxml");
    var draft = ConfigurationDraft.discover(fxml, root, this::unexpected);
    var context = ConfigurationFiles.loadDraft(draft.json().getBytes(StandardCharsets.UTF_8)).contexts().get("contact-book");
    assertEquals(".", context.applicationModule());
    assertEquals("classpath", context.launchMode());
    assertEquals(List.of("designer-preview"), context.mavenProfiles());
    assertEquals("test", context.preview().sourceSet());
    assertEquals("de.neitzel.contactbook.preview.AddressPreviewProvider", context.preview().provider());
    assertEquals("address", context.preview().defaultExample());
    assertTrue(draft.scaffold().isEmpty());
  }

  /**
   * Verifies that configuration draft finds the Maven reactor and named spring preview module.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void findsTheMavenReactorAndNamedSpringPreviewModule() throws Exception {
    Path root = Path.of("../integration-fixtures/spring-di").toRealPath();
    Path fxml = root.resolve("app/src/main/resources/fixture/spring/ui/Book.fxml");
    var draft = ConfigurationDraft.discover(fxml, root.getParent(), this::unexpected);
    var context = ConfigurationFiles.loadDraft(draft.json().getBytes(StandardCharsets.UTF_8)).contexts().get("spring-di-app");
    assertEquals(root.resolve(ProjectSetup.CONFIGURATION), draft.configuration());
    assertEquals("app", context.applicationModule());
    assertEquals("module-path", context.launchMode());
    assertEquals("fixture.spring.preview", context.modulePath().entryModule());
    assertEquals("preview", context.preview().module());
    assertEquals("fixture.spring.preview.BookExamples", context.preview().provider());
  }

  /**
   * Verifies that asks only about the different providers for the same view.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void asksOnlyAboutTheDifferentProvidersForTheSameView() throws Exception {
    Path fxml = simpleProject();
    Path catalog = project.resolve("src/test/resources").resolve(MavenDraftInputs.EXAMPLES);
    Files.createDirectories(catalog.getParent());
    Files.writeString(catalog, """
        format=1
        count=2
        example.0.id=one
        example.0.providerClass=example.OneProvider
        example.0.viewResource=example/View.fxml
        example.1.id=two
        example.1.providerClass=example.TwoProvider
        example.1.viewResource=example/View.fxml
        """);
    var questions = new java.util.ArrayList<String>();
    var draft = ConfigurationDraft.discover(fxml, project.toRealPath(), (question, options) -> {
      questions.add(question);
      assertEquals(2, options.size());
      return options.getLast();
    });
    assertEquals(List.of("Preview provider for View.fxml"), questions);
    assertTrue(draft.json().contains("example.TwoProvider"));
    assertFalse(Files.exists(draft.configuration()));
  }

  /**
   * Verifies that configuration draft includes the FXML resources profile and honours explicit classpath.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void includesTheFxmlResourcesProfileAndHonoursExplicitClasspath() throws Exception {
    Path fxml = Files.createDirectories(project.resolve("desktop/example")).resolve("View.fxml");
    Files.writeString(fxml, "<VBox/>");
    Files.writeString(project.resolve("pom.xml"), """
        <project><artifactId>example-app</artifactId>
          <profiles><profile><id>desktop</id><build>
            <resources><resource><directory>desktop</directory></resource></resources>
            <plugins><plugin><artifactId>javafx-maven-plugin</artifactId>
              <configuration><runtimePathOption>CLASSPATH</runtimePathOption></configuration>
            </plugin></plugins>
          </build></profile></profiles>
        </project>
        """);
    Path java = Files.createDirectories(project.resolve("src/main/java"));
    Files.writeString(java.resolve("module-info.java"), "module example.app {}");
    var draft = ConfigurationDraft.discover(fxml, project.toRealPath(), this::unexpected);
    var context = ConfigurationFiles.loadDraft(draft.json().getBytes(StandardCharsets.UTF_8)).contexts().get("example-app");
    assertEquals(List.of("desktop"), context.mavenProfiles());
    assertEquals("classpath", context.launchMode());
  }

  /**
   * Verifies that configuration draft shows scaffold in review and writes nothing on either cancellation.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void showsScaffoldInReviewAndWritesNothingOnEitherCancellation() throws Exception {
    Path fxml = simpleProject();
    Path workspace = project.toRealPath();
    var defaults = defaults();
    var configuration = workspace.resolve(ProjectSetup.CONFIGURATION);
    var host = workspace.resolve(ProjectSetup.HOST_FILE);
    var scaffold = workspace.resolve("designer-preview-scaffold");
    assertThrows(CancellationException.class, () -> ProjectSetup.openDraft(fxml, workspace, null, null,
        defaults, this::unexpected, draft -> {
          assertEquals(3, draft.scaffold().size());
          assertTrue(draft.reviewText().contains("DesignerPreviewProvider.java.template"));
          assertFalse(Files.exists(configuration));
          return false;
        }));
    assertThrows(CancellationException.class, () -> ProjectSetup.openDraft(fxml, workspace, null, null,
        new ProjectSetup.Defaults(null, defaults.projectJdk(), List.of()), (question, choices) -> null,
        draft -> true));
    assertFalse(Files.exists(configuration));
    assertFalse(Files.exists(host.getParent()));
    assertFalse(Files.exists(scaffold));

    var launch = ProjectSetup.openDraft(fxml, workspace, null, null, defaults, this::unexpected, draft -> true);
    assertEquals(configuration, launch.configuration());
    assertTrue(Files.isRegularFile(host));
    assertTrue(Files.isRegularFile(host.resolveSibling("runtimes.json")));
    assertTrue(Files.readString(scaffold.resolve("DesignerPreviewProvider.java.template")).contains("example.Model"));
    assertTrue(Files.readString(scaffold.resolve("examples.properties.template")).contains("example/View.fxml"));
    assertFalse(Files.exists(workspace.resolve("src/test")));
  }

  /**
   * Creates a minimal Maven application for setup discovery.
   *
   * @return a minimal Maven application for setup discovery
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private Path simpleProject() throws Exception {
    Files.writeString(project.resolve("pom.xml"), "<project><artifactId>example-app</artifactId></project>");
    Path view = Files.createDirectories(project.resolve("src/main/resources/example")).resolve("View.fxml");
    Files.writeString(view, "<?neitzel-model example.Model?><VBox/>");
    return view;
  }

  /**
   * Builds local setup defaults pointing at the temporary fixture.
   *
   * @return local setup values offered when no explicit mapping exists
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private ProjectSetup.Defaults defaults() throws Exception {
    assertTrue(Files.createFile(project.resolve("mvnw")).toFile().setExecutable(true));
    Path java = Files.createDirectory(project.resolve("jdk"));
    Path bin = Files.createDirectory(java.resolve("bin"));
    for (String command : List.of("java", "javac")) assertTrue(Files.createFile(bin.resolve(command)).toFile().setExecutable(true));
    Files.writeString(java.resolve("release"), "JAVA_VERSION=\"25\"\n");
    Path tools = Files.createDirectory(project.resolve("tools"));
    for (String name : List.of("target-tools", "contracts", "preview-api"))
      Files.createFile(tools.resolve("designer-" + name + "-" + DesignerVersion.value() + ".jar"));
    return new ProjectSetup.Defaults(tools, java, List.of());
  }

  /**
   * Fails when setup prompts for a choice that should be unambiguous.
   *
   * @param question prompt explaining the setup choice to present to the user
   * @param options available choices for the operation
   * @return text produced for configuration draft test
   */
  private String unexpected(String question, List<String> options) {
    throw new AssertionError(question + " " + options);
  }
}
