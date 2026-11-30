package de.neitzel.fxdesigner.processor;

import static org.junit.jupiter.api.Assertions.*;

import de.neitzel.fxdesigner.protocol.ModelMetadata;
import java.nio.file.*;
import java.util.*;
import javax.tools.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Verifies model metadata processor behavior. */
class ModelMetadataProcessorTest {

  /** Creates the ModelMetadataProcessorTest fixture. */
  ModelMetadataProcessorTest() {}

  /** Root from which the search begins. */
  @TempDir Path root;

  /**
   * Compiles the supplied fixture sources with the processor under test.
   *
   * @param source input source for the operation
   * @param selected entry or state selected by the caller
   * @param output destination for the operation's output
   * @return whether the compile condition holds
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private boolean compile(String source, String selected, Path output) throws Exception {
    Files.createDirectories(output);
    Path file = root.resolve("Person.java");
    Files.writeString(file, source);
    var compiler = ToolProvider.getSystemJavaCompiler();
    try (var files = compiler.getStandardFileManager(null, null, null)) {
      var task =
          compiler.getTask(
              null,
              files,
              null,
              List.of("-d", output.toString(), "-Adesigner.models=" + selected),
              null,
              files.getJavaFileObjects(file.toFile()));
      task.setProcessors(List.of(new ModelMetadataProcessor()));
      return task.call();
    }
  }

  /**
   * Obtains the source text used for the current verification.
   *
   * @param property property addressed on the selected object
   * @return input source for the operation
   */
  private String source(String property) {
    return "package example; class Base { public int getRank(){throw new Error();} public void"
        + " setRank(int n){} } public class Person extends Base { static { if(true) throw"
        + " new Error(); } public Person(){throw new Error();} public String get"
        + property
        + "(){throw new Error();} public void set"
        + property
        + "(String v){} public boolean isReady(){return true;} public boolean getReady(){return"
        + " false;} public void setReady(boolean v){} public String getReadOnly(){return null;}"
        + " public java.util.List<? extends Person> getChildren(){return null;} public void"
        + " setChildren(java.util.List<? extends Person> v){} public Person getHome(){return null;}"
        + " public void setHome(Person v){} }";
  }

  /**
   * Verifies that model metadata processor emits deterministic inherited and collection signatures without executing code.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void emitsDeterministicInheritedAndCollectionSignaturesWithoutExecutingCode() throws Exception {
    Path a = root.resolve("a"), b = root.resolve("b");
    assertTrue(compile(source("Name"), "example.Person", a));
    assertTrue(compile(source("Name"), "example.Person", b));
    String resource = ModelMetadata.resource("example.Person");
    assertArrayEquals(
        Files.readAllBytes(a.resolve(resource)), Files.readAllBytes(b.resolve(resource)));
    try (var in = Files.newInputStream(a.resolve(resource))) {
      var metadata = ModelMetadata.read(in);
      assertEquals(
          List.of("children", "home", "name", "rank", "ready"),
          metadata.properties().stream().map(ModelMetadata.Property::name).toList());
      assertEquals("example.Person", metadata.properties().getFirst().elementType());
      assertEquals("isReady", metadata.properties().getLast().reader());
    }
  }

  /**
   * Verifies that fresh build removes old properties and deselected models.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void freshBuildRemovesOldPropertiesAndDeselectedModels() throws Exception {
    Path output = root.resolve("out");
    assertTrue(compile(source("Name"), "example.Person", output));
    // The designer uses clean isolated builds, not incremental processor output directories.
    try (var paths = Files.walk(output)) {
      for (var p : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(p);
    }
    assertTrue(compile(source("Title"), "example.Person", output));
    try (var in = Files.newInputStream(output.resolve(ModelMetadata.resource("example.Person")))) {
      var names =
          ModelMetadata.read(in).properties().stream().map(ModelMetadata.Property::name).toList();
      assertTrue(names.contains("title"));
      assertFalse(names.contains("name"));
    }
    try (var paths = Files.walk(output)) {
      for (var p : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(p);
    }
    assertTrue(compile(source("Title"), "", output));
    assertFalse(Files.exists(output.resolve(ModelMetadata.resource("example.Person"))));
  }

  /**
   * Verifies that dependent compilation does not duplicate model resources.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void dependentCompilationDoesNotDuplicateModelResources() throws Exception {
    Path main = root.resolve("main"), tests = root.resolve("tests");
    assertTrue(compile(source("Name"), "example.Person", main));
    Files.createDirectories(tests);
    Path file = root.resolve("Usage.java");
    Files.writeString(file, "package example; class Usage { Person value; }");
    var compiler = ToolProvider.getSystemJavaCompiler();
    try (var files = compiler.getStandardFileManager(null, null, null)) {
      var task =
          compiler.getTask(
              null,
              files,
              null,
              List.of(
                  "-d",
                  tests.toString(),
                  "-classpath",
                  main.toString(),
                  "-Adesigner.models=example.Person"),
              null,
              files.getJavaFileObjects(file.toFile()));
      task.setProcessors(List.of(new ModelMetadataProcessor()));
      assertTrue(task.call());
    }
    assertFalse(Files.exists(tests.resolve(ModelMetadata.resource("example.Person"))));
  }

  /**
   * Verifies that missing selection fails the build.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void missingSelectionFailsTheBuild() throws Exception {
    assertFalse(compile(source("Name"), "example.Missing", root.resolve("out")));
  }
}
