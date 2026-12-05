package de.neitzel.fxdesigner.standalone;

import de.neitzel.fxdesigner.build.*;
import de.neitzel.fxdesigner.contracts.*;
import de.neitzel.fxdesigner.host.*;
import de.neitzel.fxdesigner.workflow.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** Exercises workflow in the running integration scenario. */
public final class WorkflowSmoke {

  /** Creates the WorkflowSmoke fixture. */
  public WorkflowSmoke() {}

  /** Count or collection of completed verification steps. */
  static int checks;

  /**
   * Fails the check when its condition is false.
   *
   * @param value value supplied to the operation
   * @param message message delivered to the caller
   */
  static void check(boolean value, String message) {
    if (!value) throw new AssertionError(message);
    checks++;
  }

  /**
   * Waits for the observed condition within the test's deadline.
   *
   * @param <T> type of value produced or consumed
   * @param stage JavaFX top-level window
   * @return value produced by the supplied operation
   * @throws Exception if the fixture cannot be prepared or executed
   */
  static <T> T await(CompletionStage<T> stage) throws Exception {
    return stage.toCompletableFuture().get(120, TimeUnit.SECONDS);
  }

  /**
   * Runs the workflow smoke integration scenario.
   *
   * @param args arguments passed by the launcher
   * @throws Exception if the fixture cannot be prepared or executed
   */
  public static void main(String[] args) throws Exception {
    Path root = Path.of(args[0]), java = Path.of(args[1]), fixture = Path.of(args[2]);
    String mode = args[3];
    var runtimes =
        new ConfiguredRuntimes(
            Map.of(
                new ConfiguredRuntimes.Key("java25", HostServices.RuntimeRole.BUILD),
                new HostServices.RuntimeInstallation(java, 25),
                new ConfiguredRuntimes.Key("java25", HostServices.RuntimeRole.TARGET),
                new HostServices.RuntimeInstallation(java, 25)));
    var tools =
        List.of(
            root.resolve("designer-target-tools/target/designer-target-tools-" + DesignerVersion.value() + ".jar"),
            root.resolve("designer-contracts/target/designer-contracts-" + DesignerVersion.value() + ".jar"),
            root.resolve("designer-preview-api/target/designer-preview-api-" + DesignerVersion.value() + ".jar"));
    try (var host =
        new StandaloneHost(
            runtimes,
            l -> CompletableFuture.completedFuture(null),
            d -> System.out.println(d.message()))) {
      checks = new ConnectedWorkflowContract().run(host.services(), root, fixture);
    }
    System.out.println("PASS connected " + mode + " " + checks);
  }
}
