package de.neitzel.fxdesigner.build;

import static org.junit.jupiter.api.Assertions.*;

import de.neitzel.fxdesigner.contracts.*;
import de.neitzel.fxdesigner.host.*;
import de.neitzel.fxdesigner.standalone.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

/** Verifies build refresh behavior. */
class BuildRefreshTest {

  /** Creates the BuildRefreshTest fixture. */
  BuildRefreshTest() {}

  /** Root from which the search begins. */
  @TempDir Path root;
  /** Filesystem location of config. */
  private Path config;
  /** Starts used by build refresh test. */
  private final AtomicInteger starts = new AtomicInteger();
  /** Failure reported by the operation. */
  private final AtomicBoolean failure = new AtomicBoolean();
  /** During build used by build refresh test. */
  private Runnable duringBuild = () -> {};

  /**
   * Supplies the host services required by the build test.
   *
   * @param documents source documents involved in the operation
   * @return adapter providing document, navigation and diagnostic services
   */
  private HostServices host(FileDocuments documents) {
    var runtime =
        new HostServices.RuntimeInstallation(Path.of(System.getProperty("java.home")), 25);
    return new HostServices(
        documents,
        (request, output) -> {
          starts.incrementAndGet();
          duringBuild.run();
          try {
            Path classes = Files.createDirectories(request.directory().resolve("target/classes"));
            Files.writeString(
                classes.resolve("A.class"),
                Files.readString(request.directory().resolve("A.java")));
            Path meta =
                Path.of(
                    request.command().stream()
                        .filter(s -> s.startsWith("-Ddesigner.captureDir="))
                        .findFirst()
                        .orElseThrow()
                        .substring("-Ddesigner.captureDir=".length()));
            Files.createDirectories(meta);
            var p = new Properties();
            p.setProperty("format", "2");
            p.setProperty("artifact.count", "0");
            p.setProperty("module", request.directory().toString());
            p.setProperty("coordinates", "test:app:1");
            p.setProperty("packaging", "jar");
            for (String list : List.of("runtime", "test")) {
              p.setProperty(list + ".count", "1");
              p.setProperty(list + ".0", classes.toString());
            }
            for (String list : List.of("sources", "dependencies", "profiles"))
              p.setProperty(list + ".count", "0");
            try (var out = Files.newOutputStream(meta.resolve("app.properties"))) {
              p.store(out, "");
            }
          } catch (Exception e) {
            throw new java.io.IOException(e);
          }
          return new HostServices.BuildRun() {
            public CompletionStage<HostServices.BuildResult> completion() {
              return CompletableFuture.completedFuture(
                  new HostServices.BuildResult(failure.get() ? 1 : 0, false));
            }

            public void cancel() {}
          };
        },
        (n, r) -> CompletableFuture.completedFuture(runtime),
        l -> CompletableFuture.completedFuture(null),
        d -> {},
        new SessionScope());
  }

  /**
   * Prepares the temporary project and build fixture.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @BeforeEach
  void setup() throws Exception {
    Files.writeString(root.resolve("pom.xml"), "<project/>");
    Files.writeString(root.resolve("A.java"), "first");
    Files.writeString(root.resolve("View.fxml"), "view");
    Path wrapper = Files.writeString(root.resolve("mvnw"), "#!/bin/sh\nexit 0\n");
    wrapper.toFile().setExecutable(true);
    config = root.resolve("neitzel-fx-designer.json");
    Files.writeString(
        config,
        """
        {"schemaVersion":"1.0","contexts":{"desktop":{"applicationModule":".","launchMode":"classpath","buildRuntime":"build","targetRuntime":"target","preview":{"sourceSet":"test","provider":"Example"}}}}
        """);
    root = root.toRealPath();
    config = config.toRealPath();
  }

  /**
   * Constructs a build request for the temporary project.
   *
   * @return request being handled
   */
  private BuildRefresh.Request request() {
    return new BuildRefresh.Request(config, "desktop", null);
  }

  /**
   * Requests the fixture build and waits for the corresponding result.
   *
   * @param refresh build coordinator used to refresh the preview runtime
   * @param approvals user-approved input changes allowed during this build
   * @return build or captured build identity used by the operation
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private BuildRefresh.Outcome build(BuildRefresh refresh, Map<java.net.URI, Long> approvals)
      throws Exception {
    return refresh
        .start(request(), approvals, o -> {})
        .completion()
        .toCompletableFuture()
        .get(15, TimeUnit.SECONDS);
  }

  /**
   * Verifies that unsaved input requires exact approval and FXML draft does not force Java build.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void unsavedInputRequiresExactApprovalAndFxmlDraftDoesNotForceJavaBuild() throws Exception {
    try (var docs = new FileDocuments()) {
      var host = host(docs);
      var store = new SnapshotStore(root.resolve(".neitzel-fx-designer/snapshots"));
      try (var refresh = new BuildRefresh(host, store);
          var java = docs.open(root.resolve("A.java").toUri()).toCompletableFuture().get();
          var fxml = docs.open(root.resolve("View.fxml").toUri()).toCompletableFuture().get()) {
        java.apply(new EditBatch(0, "edit", List.of(new EditBatch.Replacement(0, 5, "draft"))))
            .toCompletableFuture()
            .get();
        var prompt = build(refresh, Map.of());
        assertEquals(BuildRefresh.Status.NEEDS_SAVE, prompt.status());
        assertEquals(0, starts.get());
        assertEquals("first", Files.readString(root.resolve("A.java")));
        var approved = prompt.unsaved().getFirst();
        assertEquals(
            BuildRefresh.Status.READY,
            build(refresh, Map.of(approved.document(), approved.revision())).status());
        assertEquals("draft", Files.readString(root.resolve("A.java")));
        fxml.apply(
                new EditBatch(
                    0, "FXML edit", List.of(new EditBatch.Replacement(0, 4, "draft view"))))
            .toCompletableFuture()
            .get();
        try (var lease = refresh.previewCurrent(request())) {
          assertEquals("draft", Files.readString(lease.runtime().getFirst().resolve("A.class")));
        }
        assertEquals(1, starts.get());
      }
    }
  }

  /**
   * Verifies that failed build retains explicit last success and never falls back automatically.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void failedBuildRetainsExplicitLastSuccessAndNeverFallsBackAutomatically() throws Exception {
    try (var docs = new FileDocuments();
        var refresh =
            new BuildRefresh(
                host(docs), new SnapshotStore(root.resolve(".neitzel-fx-designer/snapshots")))) {
      assertEquals(BuildRefresh.Status.READY, build(refresh, Map.of()).status());
      failure.set(true);
      assertEquals(BuildRefresh.Status.FAILED, build(refresh, Map.of()).status());
      assertThrows(IllegalStateException.class, () -> refresh.previewCurrent(request()));
      try (var lease = refresh.previewLastSuccessful("desktop")) {
        assertEquals("first", Files.readString(lease.runtime().getFirst().resolve("A.class")));
      }
    }
  }

  /**
   * Verifies that input edit during build rejects activation even though build used isolated sources.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void inputEditDuringBuildRejectsActivationEvenThoughBuildUsedIsolatedSources() throws Exception {
    duringBuild =
        () -> {
          try {
            Files.writeString(root.resolve("A.java"), "second");
          } catch (Exception e) {
            throw new RuntimeException(e);
          }
        };
    var store = new SnapshotStore(root.resolve(".neitzel-fx-designer/snapshots"));
    try (var docs = new FileDocuments();
        var refresh = new BuildRefresh(host(docs), store)) {
      assertEquals(BuildRefresh.Status.STALE, build(refresh, Map.of()).status());
      assertNull(store.state("desktop").lastSuccessful());
    }
  }

  /**
   * Verifies that cancellation prevents publication.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void cancellationPreventsPublication() throws Exception {
    var entered = new CountDownLatch(1);
    var release = new CountDownLatch(1);
    duringBuild =
        () -> {
          entered.countDown();
          try {
            release.await(5, TimeUnit.SECONDS);
          } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
          }
        };
    var store = new SnapshotStore(root.resolve(".neitzel-fx-designer/snapshots"));
    try (var docs = new FileDocuments();
        var refresh = new BuildRefresh(host(docs), store)) {
      var run = refresh.start(request(), Map.of(), o -> {});
      assertTrue(entered.await(5, TimeUnit.SECONDS));
      run.cancel();
      release.countDown();
      assertEquals(
          BuildRefresh.Status.CANCELLED,
          run.completion().toCompletableFuture().get(10, TimeUnit.SECONDS).status());
      assertNull(store.state("desktop").lastSuccessful());
    }
  }
}
