package de.neitzel.fxdesigner.workflow;

import de.neitzel.fxdesigner.build.DesignerVersion;
import static org.junit.jupiter.api.Assertions.*;

import de.neitzel.fxdesigner.host.HostServices.RuntimeRole;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Verifies project setup behavior. */
class ProjectSetupTest {

  /** Creates the ProjectSetupTest fixture. */
  ProjectSetupTest() {}

  /** Project owning the resources. */
  @TempDir Path project;

  /**
   * Verifies that project setup creates both files and recreates only the missing file.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void createsBothFilesAndRecreatesOnlyTheMissingFile() throws Exception {
    Path jdk = jdk("java25", 25);
    Path tools = prepare(context("app", ".", 21, 21));
    Path document = Files.createFile(project.resolve("View.fxml"));
    Path host = project.resolve(ProjectSetup.HOST_FILE);
    Path runtimes = host.resolveSibling("runtimes.json");
    var defaults = new ProjectSetup.Defaults(tools, jdk, List.of());
    var launch = ProjectSetup.open(document, host, project.resolve(ProjectSetup.CONFIGURATION), defaults, this::unexpectedQuestion);
    assertEquals("app", launch.context());
    assertEquals(jdk, launch.runtimes().resolve("build", RuntimeRole.BUILD).toCompletableFuture().get().javaHome());
    assertTrue(Files.isRegularFile(host));
    String originalHost = Files.readString(host);
    assertTrue(Files.isRegularFile(runtimes));
    String originalRuntimes = Files.readString(runtimes);
    Files.delete(runtimes);
    ProjectSetup.open(document, host, project.resolve(ProjectSetup.CONFIGURATION), defaults, this::unexpectedQuestion);
    assertEquals(originalHost, Files.readString(host));
    assertEquals(originalRuntimes, Files.readString(runtimes));
    Files.delete(host);
    ProjectSetup.open(document, host, project.resolve(ProjectSetup.CONFIGURATION), defaults, this::unexpectedQuestion);
    assertEquals(originalRuntimes, Files.readString(runtimes));
  }

  /**
   * Verifies that project setup chooses context by module and finds jdks for both roles.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void choosesContextByModuleAndFindsJdksForBothRoles() throws Exception {
    Path build = jdk("java97", 97);
    Path target = jdk("java98", 98);
    Path tools = prepare(context("first", "first", 97, 98) + "," + context("second", "second", 97, 97));
    Path document = Files.createFile(Files.createDirectory(project.resolve("first")).resolve("View.fxml"));
    var launch = ProjectSetup.open(document, project.resolve(ProjectSetup.HOST_FILE),
        project.resolve(ProjectSetup.CONFIGURATION), new ProjectSetup.Defaults(tools, null, List.of(build, target)),
        this::unexpectedQuestion);
    assertEquals("first", launch.context());
    assertEquals(build, launch.runtimes().resolve("build", RuntimeRole.BUILD).toCompletableFuture().get().javaHome());
    assertEquals(target, launch.runtimes().resolve("preview", RuntimeRole.TARGET).toCompletableFuture().get().javaHome());
  }

  /**
   * Verifies that asks for ambiguity and cancellation does not publish either file.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void asksForAmbiguityAndCancellationDoesNotPublishEitherFile() throws Exception {
    Path first = jdk("first-jdk", 97);
    Path second = jdk("second-jdk", 97);
    Path tools = prepare(context("one", ".", 97, 97) + "," + context("two", ".", 97, 97));
    Path document = Files.createFile(project.resolve("View.fxml"));
    Path host = project.resolve(ProjectSetup.HOST_FILE);
    var defaults = new ProjectSetup.Defaults(tools, null, List.of(first, second));
    var questions = new ArrayList<List<String>>();
    assertThrows(CancellationException.class, () -> ProjectSetup.open(document, host,
        project.resolve(ProjectSetup.CONFIGURATION), defaults, (question, candidates) -> {
          questions.add(candidates);
          return questions.size() == 1 ? "two" : null;
        }));
    assertEquals(List.of("one", "two"), questions.getFirst());
    assertEquals(List.of(first.toString(), second.toString()), questions.get(1));
    assertFalse(Files.exists(host));
    assertFalse(Files.exists(host.resolveSibling("runtimes.json")));
    var launch = ProjectSetup.open(document, host, project.resolve(ProjectSetup.CONFIGURATION), defaults,
        (question, candidates) -> question.startsWith("Designer context") ? "two" : second.toString());
    assertEquals("two", launch.context());
    assertEquals(Optional.of("two"), launch.runtimes().remembered(project.resolve(ProjectSetup.CONFIGURATION)));
    assertEquals(second, launch.runtimes().resolve("preview", RuntimeRole.TARGET).toCompletableFuture().get().javaHome());
  }

  /**
   * Creates the files required for the setup scenario.
   *
   * @param contexts configured designer contexts
   * @return the files required for the setup scenario
   * @throws IOException if reading or writing the required data fails
   */
  private Path prepare(String contexts) throws IOException {
    Files.writeString(project.resolve(ProjectSetup.CONFIGURATION),
        "{\"schemaVersion\":\"1.0\",\"contexts\":{" + contexts + "}}");
    executable(project.resolve("mvnw"));
    Path tools = Files.createDirectory(project.resolve("tools"));
    for (String module : List.of("target-tools", "contracts", "preview-api"))
      Files.createFile(tools.resolve("designer-" + module + "-" + DesignerVersion.value() + ".jar"));
    return tools;
  }

  /**
   * Creates a fixture JDK layout with release metadata.
   *
   * @param name name used for lookup or display
   * @param version version of the metadata or protocol being read
   * @return a fixture JDK layout with release metadata
   * @throws IOException if reading or writing the required data fails
   */
  private Path jdk(String name, int version) throws IOException {
    Path home = Files.createDirectory(project.resolve(name)).toRealPath();
    Path bin = Files.createDirectory(home.resolve("bin"));
    executable(bin.resolve("java"));
    executable(bin.resolve("javac"));
    Files.writeString(home.resolve("release"), "JAVA_VERSION=\"" + version + "\"\n");
    return home;
  }

  /**
   * Creates an executable fixture at the specified path.
   *
   * @param file file read or updated by the operation
   * @throws IOException if reading or writing the required data fails
   */
  private static void executable(Path file) throws IOException {
    Files.createFile(file);
    assertTrue(file.toFile().setExecutable(true));
  }

  /**
   * Builds a context declaration for the temporary project.
   *
   * @param name name used for lookup or display
   * @param module Maven or Java module selected for the operation
   * @param build build or captured build identity used by the operation
   * @param preview application preview configuration or session associated with the request
   * @return designer configuration context
   */
  private static String context(String name, String module, int build, int preview) {
    return """
        "%s": {"applicationModule":"%s","launchMode":"classpath",
          "buildRuntime":"build","targetRuntime":"preview","buildJava":%d,"targetJava":%d,
          "preview":{"sourceSet":"test","provider":"fixture.Examples"}}
        """.formatted(name, module, build, preview);
  }

  /**
   * Fails if setup asks for an unanticipated choice.
   *
   * @param question prompt explaining the setup choice to present to the user
   * @param candidates eligible alternatives in the current selection
   * @return text produced for project setup test
   */
  private String unexpectedQuestion(String question, List<String> candidates) {
    throw new AssertionError(question + ": " + candidates);
  }
}
