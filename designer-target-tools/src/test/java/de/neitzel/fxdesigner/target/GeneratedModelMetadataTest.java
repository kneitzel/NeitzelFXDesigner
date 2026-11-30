package de.neitzel.fxdesigner.target;

import static org.junit.jupiter.api.Assertions.*;

import de.neitzel.fxdesigner.protocol.ModelMetadata;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Verifies generated model metadata behavior. */
class GeneratedModelMetadataTest {

  /** Creates the GeneratedModelMetadataTest fixture. */
  GeneratedModelMetadataTest() {}

  /** Root from which the search begins. */
  @TempDir Path root;

  /** Fixture model used to exercise generated model metadata test. */
  public static class Model {
    static {
      System.setProperty("generated.model.initialized", "yes");
    }

    /** Creates model. */
    public Model() {
      throw new AssertionError();
    }

    /**
     * Returns name used for lookup or display.
     *
     * @return name used for lookup or display
     */
    public String getName() {
      throw new AssertionError();
    }

    /**
     * Updates the name.
     *
     * @param v instance of {@code String} used for set name
     */
    public void setName(String v) {
      throw new AssertionError();
    }
  }

  /**
   * Supplies the FXML input used for metadata discovery.
   *
   * @return view resource supplied to the loader
   */
  String fxml() {
    return "<?neitzel-model "
        + Model.class.getName()
        + "?><?import javafx.scene.control.TextField?><TextField"
        + " xmlns:fx='http://javafx.com/fxml/1' fx:id='input'/>";
  }

  /**
   * Supplies the build-produced model metadata for this check.
   *
   * @return metadata associated with the selected target or example
   */
  ModelMetadata metadata() {
    return new ModelMetadata(
        Model.class.getName(),
        List.of(new ModelMetadata.Property("name", "java.lang.String", "", "getName", "setName")));
  }

  /**
   * Writes the supplied temporary fixture data.
   *
   * @param base base location or type for the resolution
   * @param bytes encoded bytes to inspect or transfer
   * @throws Exception if the fixture cannot be prepared or executed
   */
  void write(Path base, byte[] bytes) throws Exception {
    Path p = base.resolve(ModelMetadata.resource(Model.class.getName()));
    Files.createDirectories(p.getParent());
    Files.write(p, bytes);
  }

  /**
   * Verifies that generated and fallback have same authoring semantics without initialization.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void generatedAndFallbackHaveSameAuthoringSemanticsWithoutInitialization() throws Exception {
    var fallback = BindingDiscovery.inspect(fxml(), "name", "both", getClass().getClassLoader());
    write(root, metadata().encode());
    try (var loader =
        new URLClassLoader(new URL[] {root.toUri().toURL()}, getClass().getClassLoader())) {
      var generated = BindingDiscovery.inspect(fxml(), "name", "both", loader);
      assertEquals(fallback.attributes(), generated.attributes());
      assertEquals(fallback.targets(), generated.targets());
      assertEquals(fallback.problems(), generated.problems());
      assertTrue(
          generated.diagnostics().stream()
              .anyMatch(d -> d.startsWith("Generated Model metadata 1.0:")));
      assertNull(System.getProperty("generated.model.initialized"));
    }
  }

  /**
   * Verifies that stale malformed and duplicate metadata are errors not silent fallback.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void staleMalformedAndDuplicateMetadataAreErrorsNotSilentFallback() throws Exception {
    for (byte[] bytes :
        List.of(
            "schemaVersion=9.0".getBytes(),
            new ModelMetadata(Model.class.getName(), List.of()).encode(),
            new ModelMetadata(
                    Model.class.getName(),
                    List.of(new ModelMetadata.Property("name", "int", "", "getName", "setName")))
                .encode())) {
      write(root, bytes);
      try (var loader =
          new URLClassLoader(new URL[] {root.toUri().toURL()}, getClass().getClassLoader())) {
        var result = BindingDiscovery.inspect(fxml(), "name", "both", loader);
        assertTrue(
            result.problems().stream()
                .anyMatch(
                    p ->
                        p.severity().equals("ERROR") && p.message().contains("metadata rejected")));
        assertFalse(result.attributes().stream().anyMatch(a -> a.path().equals("name")));
      }
    }
    write(root, metadata().encode());
    Path second = root.resolve("second");
    write(second, metadata().encode());
    try (var loader =
        new URLClassLoader(
            new URL[] {root.toUri().toURL(), second.toUri().toURL()},
            getClass().getClassLoader())) {
      assertTrue(
          BindingDiscovery.inspect(fxml(), "name", "both", loader).problems().stream()
              .anyMatch(p -> p.message().contains("Duplicate Model metadata")));
    }
  }
}
