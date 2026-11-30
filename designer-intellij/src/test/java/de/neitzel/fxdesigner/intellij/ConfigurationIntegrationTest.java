package de.neitzel.fxdesigner.intellij;

import com.intellij.openapi.vfs.newvfs.impl.VfsRootAccess;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import de.neitzel.fxdesigner.config.*;
import de.neitzel.fxdesigner.host.*;
import java.nio.file.*;
import java.util.*;

/** Verifies configuration integration behavior in the IntelliJ host. */
public final class ConfigurationIntegrationTest extends BasePlatformTestCase {

  /** Creates the ConfigurationIntegrationTest fixture. */
  public ConfigurationIntegrationTest() {}

  /**
   * Verifies that test configuration failure keeps real IDE document editable.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  public void testConfigurationFailureKeepsRealIdeDocumentEditable() throws Exception {
    Path root = Files.createTempDirectory("designer-config-").toRealPath();
    VfsRootAccess.allowRootAccess(getTestRootDisposable(), root.toString());
    var catalog = ConfigurationHostContract.fixture(root);
    var diagnostics = new ArrayList<HostServices.Diagnostic>();
    try (var host =
        new IntellijHost(getProject(), new ConfiguredRuntimes(Map.of()), diagnostics::add)) {
      ConfigurationHostContract.exercise(host.services(), catalog);
      assertFalse(diagnostics.isEmpty());
    } finally {
      try (var files = Files.walk(root)) {
        for (Path p : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(p);
      }
    }
  }
}
