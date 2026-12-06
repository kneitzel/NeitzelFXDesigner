package de.neitzel.fxdesigner.target;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Checks compiled signatures and diagnostics using a disposable application resource path. */
class NativeBindingMetadataTest {
  /** Root representing processed resources of a consumer module. */
  @TempDir Path application;

  /** Creates the metadata tests for Jupiter. */
  NativeBindingMetadataTest() {}

  /** Verifies that a rebuild drops metadata owned by the removed declaration.
   * @throws Exception if fixture preparation or signature discovery fails
   */
  @Test
  void rebuildReplacesRemovedAccessors() throws Exception {
    Path view = application.resolve("View.fxml");
    Files.writeString(view, view("text", Model.class.getName()));
    String first = generate("View.fxml");
    assertTrue(first.contains("\"name\":\"getName\""));
    assertTrue(first.contains("\"name\":\"setName\""));
    assertTrue(first.contains("\"name\":\"textProperty\""));
    Files.writeString(view, view("promptText", Model.class.getName()));
    String second = generate("View.fxml");
    assertTrue(second.contains("\"name\":\"promptTextProperty\""));
    assertFalse(second.contains("\"name\":\"textProperty\""));
    assertFalse(second.contains("UnusedModel"));
  }

  /** Verifies that an absent Model declaration requires an explicit resource mapping.
   * @throws Exception if fixture preparation fails
   */
  @Test
  void dynamicModelNeedsExplicitMapping() throws Exception {
    Files.writeString(application.resolve("View.fxml"), view("text", ""));
    var failure = assertThrows(IOException.class, () -> generate("View.fxml"));
    assertTrue(failure.getMessage().contains("View.fxml: DirectBinding"));
    assertTrue(failure.getMessage().contains("resourceTypes"));
    assertTrue(generate("View.fxml\ntype=View.fxml#model=" + Model.class.getName())
        .contains("\"name\":\"getName\""));
  }

  /** Rejects a removed include even if Maven left its old copy in the output directory.
   * @throws Exception if fixture preparation fails
   */
  @Test
  void rejectsRemovedLocalInclude() throws Exception {
    Files.writeString(application.resolve("Parent.fxml"), """
        <?import javafx.scene.layout.VBox?>
        <VBox xmlns:fx="http://javafx.com/fxml/1"><fx:include source="Child.fxml"/></VBox>
        """);
    Files.writeString(application.resolve("Child.fxml"), view("text", Model.class.getName()));
    assertTrue(generate("Parent.fxml\nChild.fxml").contains("Child.fxml"));
    var failure = assertThrows(IOException.class, () -> generate("Parent.fxml"));
    assertTrue(failure.getMessage().contains("Child.fxml: FXML resource unavailable"));
  }

  /** Verifies that a parent binding resolves the ID and control type of an included root.
   * @throws Exception if the include fixture cannot be prepared or resolved
   */
  @Test
  void bindsIncludedRootByItsLocalId() throws Exception {
    Files.writeString(application.resolve("Child.fxml"), """
        <?import javafx.scene.control.TextField?>
        <TextField xmlns:fx="http://javafx.com/fxml/1"/>
        """);
    Files.writeString(application.resolve("Parent.fxml"),
        view("promptText", Model.class.getName()).replace("<TextField fx:id=\"field\"/>",
            "<fx:include fx:id=\"field\" source=\"Child.fxml\"/>"));
    assertTrue(generate("Parent.fxml\nChild.fxml").contains("promptTextProperty"));
  }

  /** A configured type must satisfy the same construction checks as a declared ViewModel.
   * @throws Exception if fixture preparation fails
   */
  @Test
  void rejectsNonconstructibleMappedViewModel() throws Exception {
    Files.writeString(application.resolve("View.fxml"), view("text", Model.class.getName()));
    var failure = assertThrows(IOException.class,
        () -> generate("View.fxml\ntype=View.fxml#viewModel=java.lang.Runnable"));
    assertTrue(failure.getMessage().contains("Selected ViewModel must be concrete"));
  }

  /** The reflected receiver is the result of a factory, never the factory class.
   * @throws Exception if the compiled factory cannot be verified
   */
  @Test
  void resolvesDynamicFactoryResultFromControlMapping() throws Exception {
    String factory = NativeBindingWidgetFactory.class.getName();
    Files.writeString(application.resolve("View.fxml"),
        view("text", Model.class.getName()).replace("<TextField fx:id=\"field\"/>",
            "<" + factory + " fx:factory=\"create\" fx:id=\"field\"/>"));
    var failure = assertThrows(IOException.class, () -> generate("View.fxml"));
    assertTrue(failure.getMessage().contains("#control.field"));
    String result = generate("View.fxml\ntype=View.fxml#control.field=javafx.scene.control.TextField");
    assertTrue(result.contains("NativeBindingWidgetFactory") && result.contains("create") && result.contains("textProperty"));
  }

  /** A replacement ViewModel supplies its own observable even when a Model Bean has the same name.
   * @throws Exception if the replacement ViewModel fixture cannot be resolved
   */
  @Test
  void registersReplacementViewModelBeforeSameNamedModelBean() throws Exception {
    Files.writeString(application.resolve("View.fxml"), view("text", Model.class.getName()));
    String result = generate("View.fxml\ntype=View.fxml#viewModel=" + PlainViewModel.class.getName());
    assertTrue(result.contains("nameProperty"));
  }

  /** Verifies that a linked FXML resource can reside exclusively in a dependency JAR.
   * @throws Exception if the dependency fixture cannot be packed or discovered
   */
  @Test
  void collectsLinkedFxmlFromDependencyJar() throws Exception {
    Path jar = application.resolve("dependency.jar");
    try (var archive = new java.util.jar.JarOutputStream(Files.newOutputStream(jar))) {
      archive.putNextEntry(new java.util.jar.JarEntry("dependency/Child.fxml"));
      archive.write(view("text", Model.class.getName()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
      archive.closeEntry();
    }
    Files.writeString(application.resolve("Parent.fxml"), """
        <?import javafx.scene.layout.VBox?>
        <VBox xmlns:fx="http://javafx.com/fxml/1">
          <fx:include source="dependency/Child.fxml"/>
        </VBox>
        """);
    String metadata = generate("Parent.fxml", jar.toUri().toURL());
    assertTrue(metadata.contains("dependency/Child.fxml"));
    assertTrue(metadata.contains("textProperty"));
  }

  /** Generates a native snapshot from the same manifest as the Maven subprocess.
   * @param entries one resource followed by optional mappings, each on its own line
   * @param dependencies optional packaged dependency URLs
   * @return generated JSON
   * @throws Exception if resource resolution or writing fails
   */
  private String generate(String entries, URL... dependencies) throws Exception {
    Path manifest = Files.writeString(application.resolve("input"), entries);
    Path result = application.resolve("reachability-metadata.json");
    var classpath = new java.util.ArrayList<URL>();
    classpath.add(application.toUri().toURL());
    classpath.addAll(java.util.List.of(dependencies));
    try (var loader = new URLClassLoader(classpath.toArray(URL[]::new), getClass().getClassLoader())) {
      NativeBindingMetadata.generate(result, manifest, loader, application);
    }
    return Files.readString(result);
  }

  /** Creates a view that uses one target and one runtime Model attribute.
   * @param property target JavaFX property
   * @param model binary model name, or empty for a dynamic Model
   * @return source of the fixture document
   */
  private static String view(String property, String model) {
    String declaration = model.isEmpty() ? "" : "<?neitzel-model " + model + "?>\n";
    return declaration + """
        <?import javafx.scene.control.TextField?>
        <?import javafx.scene.layout.VBox?>
        <?import de.neitzel.fx.view.BindingList?>
        <?import de.neitzel.fx.view.DirectBinding?>
        <VBox xmlns:fx="http://javafx.com/fxml/1">
          <fx:define><BindingList>
            <DirectBinding control="field" property="%s" path="name" direction="both"/>
          </BindingList></fx:define>
          <TextField fx:id="field"/>
        </VBox>
        """.formatted(property);
  }

  /** Entirely replaces the standard Bean-backed ViewModel. */
  public static final class PlainViewModel {
    /** Creates the replacement for a Model instance.
     * @param model application Model passed by the View loader
     */
    public PlainViewModel(Model model) {}

    /** Advertises a read-only observable for the name declaration.
     * @return name property exposed to the application
     */
    public javafx.beans.property.ReadOnlyStringProperty nameProperty() {
      throw new AssertionError("Native discovery must inspect the property signature only");
    }
  }

  /** Public bean inspected from its compiled signature. */
  public static class Model {
    /** Value retained for ordinary Bean semantics. */
    private String name;

    /** Constructs an empty Bean. */
    public Model() {}

    /** Returns the attribute exposed to the FXML view.
     * @return current name
     */
    public String getName() {
      return name;
    }

    /** Updates the attribute exposed to the FXML view.
     * @param name new name
     */
    public void setName(String name) {
      this.name = name;
    }
  }
}
