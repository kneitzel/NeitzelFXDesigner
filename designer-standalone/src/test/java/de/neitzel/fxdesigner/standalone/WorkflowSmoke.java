package de.neitzel.fxdesigner.standalone;

import de.neitzel.fxdesigner.build.*;
import de.neitzel.fxdesigner.contracts.*;
import de.neitzel.fxdesigner.host.*;
import de.neitzel.fxdesigner.workflow.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

public final class WorkflowSmoke {
  static int checks;

  static void check(boolean value, String message) {
    if (!value) throw new AssertionError(message);
    checks++;
  }

  static <T> T await(CompletionStage<T> stage) throws Exception {
    return stage.toCompletableFuture().get(120, TimeUnit.SECONDS);
  }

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
            root.resolve("designer-target-tools/target/designer-target-tools-0.1.1-SNAPSHOT.jar"),
            root.resolve("designer-contracts/target/designer-contracts-0.1.1-SNAPSHOT.jar"),
            root.resolve("designer-preview-api/target/designer-preview-api-0.1.1-SNAPSHOT.jar"));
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
