package de.neitzel.fxdesigner.target;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.net.URL;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Verifies example catalog behavior. */
class ExampleCatalogTest {

  /** Creates the ExampleCatalogTest fixture. */
  ExampleCatalogTest() {}

  /** Temporary storage allocated for the isolated fixture. */
  @TempDir Path temp;
  /** Valid used by example catalog test. */
  private static final String VALID =
      """
      format=1
      count=1
      example.0.id=person
      example.0.label=Person
      example.0.modelType=missing.Person
      example.0.providerClass=missing.Provider
      example.0.viewResource=views/Person.fxml
      example.0.componentPackage=missing.components
      """;

  /**
   * Creates the metadata resource for the catalog test.
   *
   * @param text text to read or replace
   * @return resource name or location to resolve
   * @throws Exception if the fixture cannot be prepared or executed
   */
  URL resource(String text) throws Exception {
    Path file = Files.createTempFile(temp, "catalog", ".properties");
    Files.writeString(file, text);
    return file.toUri().toURL();
  }

  /**
   * Verifies that example catalog reads metadata without loading classes.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void readsMetadataWithoutLoadingClasses() throws Exception {
    var examples = ExampleCatalog.read(resource(VALID));
    assertEquals("missing.Provider", examples.getFirst().providerClass());
    assertThrows(UnsupportedOperationException.class, () -> examples.clear());
  }

  /**
   * Verifies that example catalog rejects unknown duplicate and missing fields.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void rejectsUnknownDuplicateAndMissingFields() throws Exception {
    for (String value :
        List.of(
            VALID + "extra=value\n",
            VALID + "format=1\n",
            VALID.replace("example.0.id=person\n", ""))) {
      URL url = resource(value);
      assertThrows(IOException.class, () -> ExampleCatalog.read(url));
    }
  }

  /**
   * Verifies that example catalog rejects versions counts and unsafe resources.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void rejectsVersionsCountsAndUnsafeResources() throws Exception {
    for (String value :
        List.of(
            VALID.replace("format=1", "format=2"),
            VALID.replace("count=1", "count=0"),
            VALID.replace("count=1", "count=1025"),
            VALID.replace("views/Person.fxml", "../Person.fxml"))) {
      URL url = resource(value);
      assertThrows(IOException.class, () -> ExampleCatalog.read(url));
    }
  }

  /**
   * Verifies that example catalog rejects oversize and malformed UTF-8.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void rejectsOversizeAndMalformedUtf8() throws Exception {
    URL oversized = resource("x".repeat(1024 * 1024 + 1));
    assertThrows(IOException.class, () -> ExampleCatalog.read(oversized));
    Path malformed = temp.resolve("malformed");
    Files.write(malformed, new byte[] {(byte) 0xc3, 0x28});
    assertThrows(IOException.class, () -> ExampleCatalog.read(malformed.toUri().toURL()));
  }

  /**
   * Verifies that example catalog rejects duplicate ids across resources.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void rejectsDuplicateIdsAcrossResources() throws Exception {
    var urls = List.of(resource(VALID), resource(VALID));
    var loader =
        new ClassLoader(null) {
          public Enumeration<URL> getResources(String name) {
            assertEquals(ExampleCatalog.RESOURCE, name);
            return Collections.enumeration(urls);
          }
        };
    assertThrows(IOException.class, () -> ExampleCatalog.discover(loader));
  }

  /**
   * Verifies that discovery is sorted and bounded.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void discoveryIsSortedAndBounded() throws Exception {
    var urls =
        List.of(
            resource(VALID.replace("id=person", "id=z")),
            resource(VALID.replace("id=person", "id=a")));
    var loader =
        new ClassLoader(null) {
          public Enumeration<URL> getResources(String name) {
            return Collections.enumeration(urls);
          }
        };
    assertEquals(
        List.of("a", "z"), ExampleCatalog.discover(loader).stream().map(e -> e.id()).toList());
    var many = new ArrayList<URL>();
    for (int i = 0; i < 129; i++) many.add(resource(VALID.replace("id=person", "id=p" + i)));
    var excessive =
        new ClassLoader(null) {
          public Enumeration<URL> getResources(String name) {
            return Collections.enumeration(many);
          }
        };
    assertThrows(IOException.class, () -> ExampleCatalog.discover(excessive));
  }
}
