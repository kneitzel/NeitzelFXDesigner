package de.neitzel.fxdesigner.build;

import de.neitzel.fxdesigner.config.*;
import de.neitzel.fxdesigner.contracts.DocumentSnapshot;
import de.neitzel.fxdesigner.host.*;
import java.io.*;
import java.net.URI;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.Consumer;

/**
 * One context's build/refresh owner. UI callers await stages; they never block the host UI thread.
 */
public final class BuildRefresh implements AutoCloseable {
  public enum Status {
    READY,
    NEEDS_SAVE,
    CANCELLED,
    FAILED,
    STALE
  }

  public record Request(Path configuration, String context, Path fallbackMaven) {
    public Request {
      Objects.requireNonNull(configuration);
      Objects.requireNonNull(context);
    }
  }

  public record Outcome(
      Status status,
      String snapshot,
      List<DocumentSnapshot> unsaved,
      String message,
      ContextCatalog.ReactorView reactor) {
    public Outcome {
      unsaved = List.copyOf(unsaved);
    }
  }

  public final class Run implements AutoCloseable {
    private final AtomicBoolean cancelled = new AtomicBoolean();
    private final AtomicReference<HostServices.BuildRun> process = new AtomicReference<>();
    private final CompletableFuture<Outcome> result = new CompletableFuture<>();

    public CompletionStage<Outcome> completion() {
      return result;
    }

    public void cancel() {
      if (result.isDone()) return;
      cancelled.set(true);
      var p = process.get();
      if (p != null) p.cancel();
    }

    public void close() {
      cancel();
    }
  }

  private final HostServices host;
  private final SnapshotStore store;
  private Run active;
  private boolean closed;

  public BuildRefresh(HostServices host, SnapshotStore store) {
    this.host = host;
    this.store = store;
    host.lifecycle().own(this);
  }

  public synchronized Run start(
      Request request, Map<URI, Long> approvedSaves, Consumer<HostServices.BuildOutput> output) {
    if (closed) throw new IllegalStateException("Build owner closed");
    if (active != null && !active.result.isDone())
      throw new IllegalStateException("A build is already running");
    var run = new Run();
    active = run;
    var approved = Map.copyOf(approvedSaves);
    Thread.ofVirtual().start(() -> execute(run, request, approved, output));
    return run;
  }

  private List<DocumentSnapshot> dirty(Path root) throws Exception {
    return host.documents().unsaved().toCompletableFuture().get().stream()
        .filter(
            d -> {
              Path p = Path.of(d.document()).toAbsolutePath().normalize();
              return settingsPaths().containsValue(p)
                  || (p.startsWith(root)
                      && InputTree.included(root, root.relativize(p))
                      && !p.toString().toLowerCase(Locale.ROOT).endsWith(".fxml"));
            })
        .toList();
  }

  private void execute(
      Run run,
      Request request,
      Map<URI, Long> approvals,
      Consumer<HostServices.BuildOutput> output) {
    Path work = null;
    String context = request.context();
    try {
      Path config = request.configuration().toRealPath(), root = config.getParent();
      var unsaved = dirty(root);
      if (!unsaved.isEmpty()) {
        var actual = new HashMap<URI, Long>();
        unsaved.forEach(d -> actual.put(d.document(), d.revision()));
        if (!actual.equals(approvals)) {
          store.invalidate(context, "Unsaved build inputs");
          run.result.complete(
              new Outcome(
                  Status.NEEDS_SAVE,
                  null,
                  unsaved,
                  "Save listed revisions and build, or cancel",
                  null));
          return;
        }
        for (var draft : unsaved) {
          checkCancelled(run);
          try (var doc = host.documents().open(draft.document()).toCompletableFuture().get()) {
            doc.save(draft.revision()).toCompletableFuture().get();
          }
        }
      }
      if (!dirty(root).isEmpty()) throw new IOException("Unsaved inputs changed during save");
      checkCancelled(run);
      var settings = ConfigurationFiles.load(config);
      var selected = settings.contexts().get(context);
      if (selected == null) throw new IOException("Unknown context");
      var build =
          host.runtimes()
              .resolve(selected.buildRuntime(), HostServices.RuntimeRole.BUILD)
              .toCompletableFuture()
              .get();
      var target =
          host.runtimes()
              .resolve(selected.targetRuntime(), HostServices.RuntimeRole.TARGET)
              .toCompletableFuture()
              .get();
      if (build.javaFeature() < selected.buildJava()
          || target.javaFeature() < selected.targetJava())
        throw new IOException("Runtime requirements not met");
      Path cache = root.resolve(".neitzel-fx-designer/work");
      Files.createDirectories(cache);
      work = Files.createTempDirectory(cache, "build-");
      Path workspace = work.resolve("reactor");
      Files.createDirectory(workspace);
      Path metadata = work.resolve("metadata");
      store.invalidate(context, "Build in progress");
      try (var watch = new SourceWatch(root)) {
        var inputs = fingerprint(root);
        InputTree.copy(root, workspace, InputTree.scan(root));
        isolateSettings(work);
        if (watch.changed() || !inputs.equals(fingerprint(root)))
          throw new Stale("Inputs changed during isolation");
        var command = command(workspace, metadata, selected, request.fallbackMaven());
        output.accept(new HostServices.BuildOutput(false, "Build plan: " + command));
        checkCancelled(run);
        var process =
            host.builds()
                .start(
                    new HostServices.BuildRequest(
                        workspace,
                        command,
                        Map.of(
                            "JAVA_HOME",
                            build.javaHome().toString(),
                            "PATH",
                            build.javaHome().resolve("bin")
                                + File.pathSeparator
                                + System.getenv().getOrDefault("PATH", ""))),
                    output);
        run.process.set(process);
        if (run.cancelled.get()) process.cancel();
        var result = process.completion().toCompletableFuture().get();
        checkCancelled(run);
        if (result.cancelled()) throw new CancellationException();
        if (result.exitCode() != 0)
          throw new IOException("Maven failed with exit code " + result.exitCode());
        var captured = MavenCapture.read(metadata, workspace, root, selected);
        var details = new TreeMap<String, String>();
        details.put("configuration", config.toUri().toString());
        details.put(
            "contextSpec",
            new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(selected));
        details.put("buildJavaHome", build.javaHome().toString());
        details.put("buildJava", Integer.toString(build.javaFeature()));
        details.put("targetJavaHome", target.javaHome().toString());
        details.put("targetJava", Integer.toString(target.javaFeature()));
        details.put(
            "sourceRoots",
            new com.fasterxml.jackson.databind.ObjectMapper()
                .writeValueAsString(
                    captured.reactor().modules().stream()
                        .flatMap(m -> m.sourceRoots().stream())
                        .map(Path::toString)
                        .distinct()
                        .toList()));
        details.put("wireVersion", "1.0");
        details.put("manifestVersion", "1");
        details.put("coordinates", captured.coordinates().toString());
        details.put("command", command.toString());
        java.util.function.BooleanSupplier valid =
            () -> {
              try {
                for (var e : captured.dependencyProof().entrySet())
                  if (!InputTree.signature(e.getKey()).equals(e.getValue())) return false;
                return !run.cancelled.get()
                    && !watch.changed()
                    && inputs.equals(fingerprint(root))
                    && dirty(root).isEmpty();
              } catch (Exception e) {
                return false;
              }
            };
        if (!valid.getAsBoolean()) throw new Stale("Inputs changed while building");
        var snapshot =
            store.publish(context, inputs, captured.runtime(), details, valid, run.cancelled::get);
        run.result.complete(
            new Outcome(
                Status.READY,
                snapshot.id(),
                List.of(),
                "Successful immutable build snapshot",
                captured.reactor()));
      }
    } catch (Exception e) {
      Throwable cause = e;
      while (cause instanceof ExecutionException && cause.getCause() != null)
        cause = cause.getCause();
      Status status =
          run.cancelled.get() || cause instanceof CancellationException
              ? Status.CANCELLED
              : cause instanceof Stale ? Status.STALE : Status.FAILED;
      String message =
          cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
      try {
        store.invalidate(context, message);
      } catch (IOException x) {
        message += "; cannot persist stale state";
      }
      try {
        host.diagnostics()
            .report(
                new HostServices.Diagnostic(
                    "build-refresh", HostServices.Severity.ERROR, message, Optional.empty()));
      } finally {
        run.result.complete(new Outcome(status, null, List.of(), message, null));
      }
    } finally {
      run.process.set(null);
      if (work != null)
        try {
          InputTree.delete(work);
        } catch (IOException ignored) {
          /* An abandoned workspace is never a published snapshot. */
        }
    }
  }

  private static Map<String, Path> settingsPaths() {
    Path home = Path.of(System.getProperty("user.home"));
    return Map.of(
        "settings",
        canonicalSetting(home.resolve(".m2/settings.xml")),
        "toolchains",
        canonicalSetting(home.resolve(".m2/toolchains.xml")));
  }

  private static Path canonicalSetting(Path path) {
    try {
      return path.toRealPath();
    } catch (IOException e) {
      return path.toAbsolutePath().normalize();
    }
  }

  private static Map<String, String> fingerprint(Path root) throws IOException {
    var map = new TreeMap<>(InputTree.scan(root));
    for (var e : settingsPaths().entrySet())
      map.put(
          "@maven-" + e.getKey(),
          Files.exists(e.getValue()) ? InputTree.signature(e.getValue()) : "absent");
    return Map.copyOf(map);
  }

  private static void isolateSettings(Path work) throws IOException {
    for (var e : settingsPaths().entrySet()) {
      Path dest = work.resolve(e.getKey() + ".xml");
      if (Files.exists(e.getValue())) Files.copy(e.getValue(), dest);
      else Files.writeString(dest, "<" + e.getKey() + "/>");
    }
  }

  private static final class Stale extends IOException {
    Stale(String message) {
      super(message);
    }
  }

  private static void checkCancelled(Run run) {
    if (run.cancelled.get()) throw new CancellationException("Build cancelled");
  }

  static List<String> command(
      Path workspace, Path metadata, DesignerConfiguration.Context context, Path fallback)
      throws IOException {
    var modules = new LinkedHashSet<String>();
    modules.add(selector(workspace, context.applicationModule()));
    if (context.preview().sourceSet().equals("module"))
      modules.add(selector(workspace, context.preview().module()));
    boolean windows = System.getProperty("os.name").startsWith("Windows");
    Path wrapper = workspace.resolve(windows ? "mvnw.cmd" : "mvnw");
    Path executable = Files.isRegularFile(wrapper) && Files.isExecutable(wrapper) ? wrapper : fallback;
    if (executable == null
        || !executable.isAbsolute()
        || !Files.isRegularFile(executable)
        || !Files.isExecutable(executable))
      throw new IOException("Provide an executable Maven wrapper or explicit Maven installation");
    var command = new ArrayList<String>();
    command.add(executable.toString());
    command.addAll(
        List.of(
            "-s",
            workspace.getParent().resolve("settings.xml").toString(),
            "-t",
            workspace.getParent().resolve("toolchains.xml").toString(),
            "-Ddesigner.workspace=" + workspace));
    command.addAll(List.of("-B", "-ntp", "-pl", String.join(",", modules), "-am"));
    for (String profile : context.mavenProfiles())
      if (!profile.matches("[A-Za-z0-9_][A-Za-z0-9_.-]*"))
        throw new IOException("Invalid active Maven profile name");
    if (!context.mavenProfiles().isEmpty()) {
      command.add("-P");
      command.add(String.join(",", context.mavenProfiles()));
    }
    command.addAll(
        List.of(
            "-DskipTests=true",
            "-Dmaven.test.skip=false",
            "de.neitzel.fxdesigner:designer-maven-plugin:0.1.2-SNAPSHOT:plan",
            "clean",
            "de.neitzel.fxdesigner:designer-maven-plugin:0.1.2-SNAPSHOT:dependencies",
            "package",
            "de.neitzel.fxdesigner:designer-maven-plugin:0.1.2-SNAPSHOT:capture",
            "-Ddesigner.captureDir=" + metadata));
    return List.copyOf(command);
  }

  private static String selector(Path root, String value) throws IOException {
    Path relative = Path.of(value);
    if (relative.isAbsolute()
        || value.contains(",")
        || value.startsWith("-")
        || value.startsWith("!")) throw new IOException("Invalid Maven module selector");
    Path resolved = root.resolve(relative).normalize();
    if (!resolved.startsWith(root) || !Files.isRegularFile(resolved.resolve("pom.xml")))
      throw new IOException("Module outside reactor or missing POM");
    String selector = root.relativize(resolved).toString();
    return selector.isEmpty() ? "." : selector;
  }

  public SnapshotStore.Lease previewCurrent(Request request) throws Exception {
    return previewCurrent(request, Set.of());
  }

  /**
   * Saved FXML may differ only when that exact resource is supplied by the immutable draft overlay.
   */
  public SnapshotStore.Lease previewCurrent(Request request, Set<URI> overlaidFXML)
      throws Exception {
    var state = store.state(request.context());
    if (state.outdated() || state.lastSuccessful() == null)
      throw new IllegalStateException("Choose Preview with last successful build explicitly");
    var lease = store.lease(state.lastSuccessful());
    try {
      Path root = request.configuration().toRealPath().getParent();
      if (!lease
              .snapshot()
              .details()
              .get("configuration")
              .equals(request.configuration().toRealPath().toUri().toString())
          || !runtimeMatches(request, lease.snapshot())
          || !inputsMatch(lease.snapshot().inputs(), fingerprint(root), root, overlaidFXML)
          || !dirty(root).isEmpty())
        throw new IllegalStateException(
            "Build is outdated; choose last successful build explicitly");
      return lease;
    } catch (Exception e) {
      lease.close();
      store.invalidate(request.context(), "Build inputs or runtime mappings changed");
      throw e;
    }
  }

  private static boolean inputsMatch(
      Map<String, String> captured, Map<String, String> current, Path root, Set<URI> overlays)
      throws IOException {
    var before = new TreeMap<>(captured);
    var after = new TreeMap<>(current);
    for (URI uri : overlays) {
      Path file = Path.of(uri).toRealPath();
      if (!file.startsWith(root) || !file.toString().endsWith(".fxml")) continue;
      String key = root.relativize(file).toString();
      if (before.containsKey(key) && after.containsKey(key)) {
        before.remove(key);
        after.remove(key);
      }
    }
    return before.equals(after);
  }

  private boolean runtimeMatches(Request request, SnapshotStore.Snapshot snapshot)
      throws Exception {
    var context =
        ConfigurationFiles.load(request.configuration()).contexts().get(request.context());
    if (context == null) return false;
    var build =
        host.runtimes()
            .resolve(context.buildRuntime(), HostServices.RuntimeRole.BUILD)
            .toCompletableFuture()
            .get();
    var target =
        host.runtimes()
            .resolve(context.targetRuntime(), HostServices.RuntimeRole.TARGET)
            .toCompletableFuture()
            .get();
    return build.javaHome().toString().equals(snapshot.details().get("buildJavaHome"))
        && target.javaHome().toString().equals(snapshot.details().get("targetJavaHome"))
        && Integer.toString(build.javaFeature()).equals(snapshot.details().get("buildJava"))
        && Integer.toString(target.javaFeature()).equals(snapshot.details().get("targetJava"));
  }

  public SnapshotStore.Lease previewLastSuccessful(String context) throws IOException {
    var state = store.state(context);
    if (state.lastSuccessful() == null) throw new IOException("No successful build available");
    return store.lease(state.lastSuccessful());
  }

  public synchronized void close() {
    closed = true;
    if (active != null) active.cancel();
  }
}
