package de.neitzel.fxdesigner.standalone;

import de.neitzel.fxdesigner.config.*;
import de.neitzel.fxdesigner.host.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

/** Verifies configuration integration behavior. */
class ConfigurationIntegrationTest {

  /** Creates the ConfigurationIntegrationTest fixture. */
  ConfigurationIntegrationTest() {}

  /** Root from which the search begins. */
  @TempDir Path root;

  /**
   * Verifies that configuration failure keeps real standalone document editable.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void configurationFailureKeepsRealStandaloneDocumentEditable() throws Exception {
    var catalog = ConfigurationHostContract.fixture(root);
    var diagnostics = new ArrayList<HostServices.Diagnostic>();
    try (var host =
        new StandaloneHost(
            new ConfiguredRuntimes(Map.of()),
            l -> CompletableFuture.completedFuture(null),
            diagnostics::add)) {
      ConfigurationHostContract.exercise(host.services(), catalog);
      Assertions.assertFalse(diagnostics.isEmpty());
    }
  }
}
