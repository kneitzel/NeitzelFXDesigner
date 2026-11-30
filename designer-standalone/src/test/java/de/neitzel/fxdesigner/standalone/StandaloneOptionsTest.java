package de.neitzel.fxdesigner.standalone;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Verifies standalone options behavior. */
class StandaloneOptionsTest {

  /** Creates the StandaloneOptionsTest fixture. */
  StandaloneOptionsTest() {}

  /** Verifies that standalone options supports project arguments and optional document. */
  @Test
  void supportsProjectArgumentsAndOptionalDocument() {
    var options =
        StandaloneOptions.parse(
            List.of("--configuration", "project/config.json", "--settings", "local.json"));
    assertNull(options.document());
    assertTrue(options.configuration().isAbsolute());
    assertEquals(
        "sample",
        StandaloneOptions.parse(List.of("--launch", "host.properties", "sample"))
            .document()
            .toString());
    assertNotNull(StandaloneOptions.parse(List.of("host.properties", "View.fxml")).legacy());
    assertNull(StandaloneOptions.parse(List.of()).document());
    assertEquals("View.fxml", StandaloneOptions.parse(List.of("View.fxml")).document().toString());
    assertNull(StandaloneOptions.parse(List.of("--configuration", "project/config.json")).settings());
  }

  /** Verifies that standalone options rejects ambiguous and incomplete arguments. */
  @Test
  void rejectsAmbiguousAndIncompleteArguments() {
    for (var args :
        List.of(
            List.of("--bad"),
            List.of("--launch"),
            List.of("--launch", "a", "--context", "b"),
            List.of("--launch", "a", "--launch", "b"),
            List.of("--settings", "a"),
            List.of("--launch", "a", "one", "two")))
      assertThrows(IllegalArgumentException.class, () -> StandaloneOptions.parse(args));
  }
}
