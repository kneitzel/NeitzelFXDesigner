package de.neitzel.fxdesigner.host;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;

/** Verifies host services behavior. */
class HostServicesTest {

  /** Creates the HostServicesTest fixture. */
  HostServicesTest() {}

  /** Verifies that scopes are independent and close in reverse order. */
  @Test
  void scopesAreIndependentAndCloseInReverseOrder() {
    var seen = new ArrayList<Integer>();
    var first = new SessionScope();
    var other = new SessionScope();
    first.own(() -> seen.add(1));
    first.own(() -> seen.add(2));
    other.own(() -> seen.add(3));
    first.close();
    first.close();
    assertEquals(List.of(2, 1), seen);
    other.close();
    assertEquals(List.of(2, 1, 3), seen);
  }

  /** Verifies that cleanup continues after failure and late resources close. */
  @Test
  void cleanupContinuesAfterFailureAndLateResourcesClose() {
    var scope = new SessionScope();
    var seen = new ArrayList<Integer>();
    scope.own(() -> seen.add(1));
    scope.own(
        () -> {
          throw new Exception("broken");
        });
    assertThrows(IllegalStateException.class, scope::close);
    assertEquals(List.of(1), seen);
    assertThrows(IllegalStateException.class, () -> scope.own(() -> seen.add(2)));
    assertEquals(List.of(1, 2), seen);
  }

  /** Verifies that runtime roles never fall back. */
  @Test
  void runtimeRolesNeverFallBack() {
    var runtime = new HostServices.RuntimeInstallation(Path.of("/explicit"), 21);
    var r =
        new ConfiguredRuntimes(
            Map.of(new ConfiguredRuntimes.Key("java", HostServices.RuntimeRole.TARGET), runtime));
    assertEquals(
        runtime, r.resolve("java", HostServices.RuntimeRole.TARGET).toCompletableFuture().join());
    assertThrows(
        CompletionException.class,
        () -> r.resolve("java", HostServices.RuntimeRole.BUILD).toCompletableFuture().join());
  }

  /**
   * Verifies that build captures both streams and cancellation.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void buildCapturesBothStreamsAndCancellation() throws Exception {
    String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
    var lines = new CopyOnWriteArrayList<HostServices.BuildOutput>();
    var builds = new ProcessBuilds();
    var run =
        builds.start(
            new HostServices.BuildRequest(
                Path.of("."),
                List.of(java, "-cp", System.getProperty("java.class.path"), Child.class.getName()),
                Map.of()),
            lines::add);
    var done = run.completion().toCompletableFuture().get(10, TimeUnit.SECONDS);
    assertEquals(0, done.exitCode());
    assertFalse(done.cancelled());
    assertTrue(lines.stream().anyMatch(x -> x.stderr() && x.line().equals("error output")));
    assertTrue(lines.stream().anyMatch(x -> !x.stderr() && x.line().equals("normal output")));
    var pending =
        builds.start(
            new HostServices.BuildRequest(
                Path.of("."),
                List.of(
                    java,
                    "-cp",
                    System.getProperty("java.class.path"),
                    Child.class.getName(),
                    "wait"),
                Map.of()),
            x -> {});
    pending.cancel();
    assertTrue(pending.completion().toCompletableFuture().get(10, TimeUnit.SECONDS).cancelled());
  }

  /** Fixture child used to exercise host services test. */
  public static class Child {

    /** Creates the Child fixture. */
    public Child() {}

    /**
     * Runs the host services test integration scenario.
     *
     * @param args arguments passed by the launcher
     * @throws Exception if the fixture cannot be prepared or executed
     */
    public static void main(String[] args) throws Exception {
      if (args.length > 0) Thread.sleep(30000);
      System.out.println("normal output");
      System.err.println("error output");
    }
  }
}
