package de.neitzel.fxdesigner.intellij;

import com.intellij.openapi.vfs.newvfs.impl.VfsRootAccess;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import com.intellij.util.ui.UIUtil;
import de.neitzel.fxdesigner.host.*;
import de.neitzel.fxdesigner.workflow.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** Same real build/socket/draft contract as standalone, using actual IDE Documents and commands. */
public final class ConnectedWorkflowTest extends BasePlatformTestCase {

  /** Creates the ConnectedWorkflowTest fixture. */
  public ConnectedWorkflowTest() {}

  /**
   * Verifies that classpath and module path.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  public void testClasspathAndModulePath() throws Exception {
    String fixtures = System.getProperty("designer.workflow.fixtures");
    if (fixtures == null) return;
    Path root = Path.of(System.getProperty("designer.repository")),
        java = Path.of(System.getProperty("designer.target.java"));
    var runtimes =
        new ConfiguredRuntimes(
            Map.of(
                new ConfiguredRuntimes.Key("java25", HostServices.RuntimeRole.BUILD),
                new HostServices.RuntimeInstallation(java, 25),
                new ConfiguredRuntimes.Key("java25", HostServices.RuntimeRole.TARGET),
                new HostServices.RuntimeInstallation(java, 25)));
    VfsRootAccess.allowRootAccess(
        getTestRootDisposable(), Path.of(fixtures).toRealPath().toString(), root.toString());
    try (var host =
        new IntellijHost(getProject(), runtimes, d -> System.out.println(d.message()))) {
      var future =
          CompletableFuture.supplyAsync(
              () -> {
                try {
                  int count = 0;
                  for (String mode : List.of("classpath", "modulepath"))
                    count +=
                        new ConnectedWorkflowContract()
                            .run(host.services(), root, Path.of(fixtures, mode));
                  return count;
                } catch (Exception e) {
                  throw new CompletionException(e);
                }
              });
      long deadline = System.nanoTime() + TimeUnit.MINUTES.toNanos(5);
      while (!future.isDone() && System.nanoTime() < deadline) {
        UIUtil.dispatchAllInvocationEvents();
        Thread.sleep(10);
      }
      assertEquals(66, (int) future.get(1, TimeUnit.SECONDS));
    }
  }
}
