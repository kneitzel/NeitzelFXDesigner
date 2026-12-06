package de.neitzel.fxdesigner.processor;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.*;
import java.util.*;
import javax.annotation.processing.Processor;
import javax.tools.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Verifies view model generation behavior. */
class ViewModelGenerationTest {

  /** Creates the ViewModelGenerationTest fixture. */
  ViewModelGenerationTest() {}

  /** Root from which the search begins. */
  @TempDir Path root;
  /** Problems available for display or navigation. */
  String diagnostics;

  /**
   * Compiles the supplied fixture sources with the processor under test.
   *
   * @param source input source for the operation
   * @param custom selected handwritten implementation type
   * @param lombok whether lombok applies
   * @param reverse whether reverse applies
   * @param extraOptions additional options passed to the fixture compiler
   * @return whether the compile condition holds
   * @throws Exception if the fixture cannot be prepared or executed
   */
  boolean compile(
      String source, String custom, boolean lombok, boolean reverse, String... extraOptions)
      throws Exception {
    Path src = root.resolve("src"), out = root.resolve("out"), gen = root.resolve("generated");
    Files.createDirectories(src);
    Files.createDirectories(out);
    Files.createDirectories(gen);
    Files.writeString(src.resolve("Person.java"), source);
    var inputs = new ArrayList<java.io.File>();
    inputs.add(src.resolve("Person.java").toFile());
    if (custom != null) {
      Files.writeString(src.resolve("Custom.java"), custom);
      inputs.add(src.resolve("Custom.java").toFile());
    }
    try (var paths = Files.list(src)) {
      inputs.clear();
      inputs.addAll(paths.filter(p -> p.toString().endsWith(".java")).map(Path::toFile).toList());
    }
    var compiler = ToolProvider.getSystemJavaCompiler();
    var messages = new DiagnosticCollector<JavaFileObject>();
    try (var files = compiler.getStandardFileManager(null, null, null)) {
      var options =
          new ArrayList<>(
              List.of(
                  "-classpath",
                  System.getProperty("java.class.path"),
                  "-d",
                  out.toString(),
                  "-s",
                  gen.toString(),
                  "-Adesigner.models=sample.Person",
                  "-Adesigner.viewModels=true",
                  "-Adesigner.generatedPackage=sample.generated"));
      options.addAll(List.of(extraOptions));
      if (custom != null) options.add("-Adesigner.viewModelDefaults=sample.Person=sample.Custom");
      var task =
          compiler.getTask(
              null, files, messages, options, null, files.getJavaFileObjectsFromFiles(inputs));
      var processors = new ArrayList<Processor>();
      processors.add(new ModelMetadataProcessor());
      if (lombok)
        processors.add(
            (Processor)
                Class.forName("lombok.launch.AnnotationProcessorHider$AnnotationProcessor")
                    .getConstructor()
                    .newInstance());
      if (reverse) Collections.reverse(processors);
      task.setProcessors(processors);
      boolean success = task.call();
      diagnostics = messages.getDiagnostics().toString();
      return success;
    }
  }

  /**
   * Verifies that nested selections are normalized and unknown selections fail.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void nestedSelectionsAreNormalizedAndUnknownSelectionsFail() throws Exception {
    String source =
        "package sample; public class Person { public static class Child { public String"
            + " getName(){return null;} public void setName(String n){} } }";
    assertTrue(
        compile(
            source,
            null,
            false,
            false,
            "-Adesigner.models=sample.Person.Child",
            "-Adesigner.viewModelModels=sample.Person.Child"),
        diagnostics);
    assertTrue(Files.exists(root.resolve("generated/sample/generated/ChildViewModel.java")));
    assertFalse(compile(source, null, false, false, "-Adesigner.viewModelModels=sample.Missing"));
    assertTrue(diagnostics.contains("Selected ViewModel Model not found"), diagnostics);
  }

  /**
   * Verifies that clean compilation supports handwritten subclass and stored accessors.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void cleanCompilationSupportsHandwrittenSubclassAndStoredAccessors() throws Exception {
    assertTrue(
        compile(
            "package sample; public class Person { public String getName(){return null;} public"
                + " void setName(String n){} public Person getChild(){return null;} public void"
                + " setChild(Person p){} }",
            "package sample; public class Custom extends sample.generated.PersonViewModel { public"
                + " Custom(Person p){super(p);} public String greeting(){return getName();} }",
            false,
            false));
    String generated =
        Files.readString(root.resolve("generated/sample/generated/PersonViewModel.java"));
    assertTrue(generated.contains("storedProperty(\"name\")"));
    assertTrue(generated.contains("Property<sample.generated.PersonViewModel>"));
    assertTrue(
        Files.exists(root.resolve("out/META-INF/services/de.neitzel.fx.view.ViewModelRegistry")));
  }

  /**
   * Verifies that an explicitly configured generated default needs no handwritten declaration.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void explicitlyConfiguredGeneratedDefaultCompiles() throws Exception {
    assertTrue(compile("package sample; public class Person {}", null, false, false,
        "-Adesigner.viewModelDefaults=sample.Person=sample.generated.PersonViewModel"), diagnostics);
  }

  /**
   * Verifies that lombok accessors work in both processor orders.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void lombokAccessorsWorkInBothProcessorOrders() throws Exception {
    for (boolean reverse : List.of(false, true)) {
      Path previous = root;
      root = Files.createDirectory(previous.resolve("order" + reverse));
      assertTrue(
          compile(
              "package sample; @lombok.Getter @lombok.Setter public class Person { private String"
                  + " name; }",
              null,
              true,
              reverse));
      assertTrue(
          Files.readString(root.resolve("generated/sample/generated/PersonViewModel.java"))
              .contains("nameProperty"));
      String nativeMetadata =
          Files.readString(
              root.resolve("out/META-INF/native-image/neitzel-viewmodels/sample.generated/"
                  + "reachability-metadata.json"));
      assertTrue(nativeMetadata.contains("\"name\": \"getName\""));
      assertTrue(nativeMetadata.contains("\"name\": \"setName\""));
      root = previous;
    }
  }

  /**
   * Verifies that reserved names and invalid custom defaults fail compilation.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void reservedNamesAndInvalidCustomDefaultsFailCompilation() throws Exception {
    assertFalse(
        compile(
            "package sample; public class Person { public String getLatestMessage(){return null;}"
                + " public void setLatestMessage(String s){} }",
            null,
            false,
            false));
    assertFalse(
        compile(
            "package sample; public class Person { public String getName(){return null;} public"
                + " void setName(String s){} }",
            "package sample; public class Custom extends de.neitzel.fx.view.ViewModel { public"
                + " Custom(Person p){super(p);} }",
            false,
            false));
  }

  /**
   * Verifies that removed attributes break custom code without rewriting it.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void removedAttributesBreakCustomCodeWithoutRewritingIt() throws Exception {
    String custom =
        "package sample; public class Custom extends sample.generated.PersonViewModel { public"
            + " Custom(Person p){super(p);} public String title(){return getName();} }";
    assertTrue(
        compile(
            "package sample; public class Person {public String getName(){return null;} public void"
                + " setName(String v){} }",
            custom,
            false,
            false));
    for (String dir : List.of("out", "generated"))
      try (var paths = Files.walk(root.resolve(dir))) {
        for (var p : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(p);
      }
    assertFalse(
        compile(
            "package sample; public class Person {public String getTitle(){return null;} public"
                + " void setTitle(String v){} }",
            custom,
            false,
            false));
    assertEquals(custom, Files.readString(root.resolve("src/Custom.java")));
  }

  /**
   * Verifies that writable narrowing and custom bean info are diagnosed.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void writableNarrowingAndCustomBeanInfoAreDiagnosed() throws Exception {
    Files.createDirectories(root.resolve("src"));
    Files.writeString(
        root.resolve("src/Parent.java"),
        "package sample; public class Parent {public Object getValue(){return null;} public void"
            + " setValue(Object v){} }");
    assertFalse(
        compile(
            "package sample; public class Person extends Parent {public String getValue(){return"
                + " null;} public void setValue(String v){} }",
            null,
            false,
            false));
    assertTrue(diagnostics.contains("Incompatible writable Attribute narrowing"), diagnostics);
    assertFalse(
        compile(
            "package sample; public class Person { public String getName(){return null;} public"
                + " void setName(String n){} } class PersonBeanInfo extends"
                + " java.beans.SimpleBeanInfo {}",
            null,
            false,
            false));
    assertTrue(diagnostics.contains("Custom BeanInfo"), diagnostics);
  }
}
