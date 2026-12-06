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
  /** Allowed status values for build refresh. */
  public enum Status {
    /** The session or result can be used by the caller. */
    READY,
    /** A changed input must be saved or explicitly approved before building. */
    NEEDS_SAVE,
    /** The operation was cancelled before completion. */
    CANCELLED,
    /** The requested build did not complete successfully. */
    FAILED,
    /** The input state changed before the result could be activated. */
    STALE
  }

  /**
   * Request for build refresh carrying configuration, context and fallback Maven.
   *
   * @param configuration shared project configuration
   * @param context designer configuration context
   * @param fallbackMaven Maven executable to use when the project supplies no wrapper
   */
  public record Request(Path configuration, String context, Path fallbackMaven) {
    /**
     * Creates request from configuration, context and fallback Maven.
     *
     * @param configuration shared project configuration
     * @param context designer configuration context
     * @param fallbackMaven Maven executable to use when the project supplies no wrapper
     */
    public Request {
      Objects.requireNonNull(configuration);
      Objects.requireNonNull(context);
    }
  }

  /**
   * Outcome for build refresh carrying status, snapshot and unsaved.
   *
   * @param status current outcome or availability classification
   * @param snapshot captured state used by this operation
   * @param unsaved unsaved in declaration order
   * @param message message delivered to the caller
   * @param reactor effective Maven reactor for this selection
   */
  public record Outcome(
      Status status,
      String snapshot,
      List<DocumentSnapshot> unsaved,
      String message,
      ContextCatalog.ReactorView reactor) {
    /**
     * Creates outcome from status, snapshot and unsaved.
     *
     * @param status current outcome or availability classification
     * @param snapshot captured state used by this operation
     * @param unsaved unsaved in declaration order
     * @param message message delivered to the caller
     * @param reactor effective Maven reactor for this selection
     */
    public Outcome {
      unsaved = List.copyOf(unsaved);
    }
  }

  /** Run for build refresh. */
  public final class Run implements AutoCloseable {

    /** Creates an instance of {@code Run}. */
    public Run() {}

    /** Cancellation signal consulted while work is in progress. */
    private final AtomicBoolean cancelled = new AtomicBoolean();
    /** Child execution handle used to request cancellation. */
    private final AtomicReference<HostServices.BuildRun> process = new AtomicReference<>();
    /** Result of the preceding operation. */
    private final CompletableFuture<Outcome> result = new CompletableFuture<>();

    /**
     * Returns stage completed with the resulting build status and snapshot identity.
     *
     * @return stage completed with the resulting build status and snapshot identity
     */
    public CompletionStage<Outcome> completion() {
      return result;
    }

    /** Flags the run as cancelled and signals its active child process. */
    public void cancel() {
      if (result.isDone()) return;
      cancelled.set(true);
      var p = process.get();
      if (p != null) p.cancel();
    }

    /** Releases resources owned by this instance. */
    public void close() {
      cancel();
    }
  }

  /** Adapter providing document, navigation and diagnostic services. */
  private final HostServices host;
  /** Storage service retaining the captured state. */
  private final SnapshotStore store;
  /** Currently active operation owned by the coordinator. */
  private Run active;
  /** Whether closed applies. */
  private boolean closed;

  /**
   * Initializes build refresh with host and store.
   *
   * @param host adapter providing document, navigation and diagnostic services
   * @param store storage service retaining the captured state
   */
  public BuildRefresh(HostServices host, SnapshotStore store) {
    this.host = host;
    this.store = store;
    host.lifecycle().own(this);
  }

  /**
   * Starts the requested build or returns its immediate validation outcome.
   *
   * @param request request being handled
   * @param approvedSaves documents explicitly approved for saving before the build
   * @param output destination for the operation's output
   * @return inclusive starting position
   */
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

  /**
   * Determines whether unsaved sources affect the input closure of this build.
   *
   * @param root root from which the search begins
   * @return whether unsaved sources affect the input closure of this build
   * @throws Exception if the host cannot enumerate unsaved source revisions
   */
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

  /**
   * Captures build inputs, invokes Maven and publishes the completed runtime snapshot.
   *
   * @param run active execution whose cancellation and completion are tracked
   * @param request request being handled
   * @param approvals user-approved input changes allowed during this build
   * @param output destination for the operation's output
   */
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

  /**
   * Collects settings files whose contents influence the Maven invocation.
   *
   * @return settings locations keyed by build role
   */
  private static Map<String, Path> settingsPaths() {
    Path home = Path.of(System.getProperty("user.home"));
    return Map.of(
        "settings",
        canonicalSetting(home.resolve(".m2/settings.xml")),
        "toolchains",
        canonicalSetting(home.resolve(".m2/toolchains.xml")));
  }

  /**
   * Normalizes a Maven settings path for comparison with the recorded build inputs.
   *
   * @param path filesystem path used for build refresh
   * @return normalized location of the selected Maven settings
   */
  private static Path canonicalSetting(Path path) {
    try {
      return path.toRealPath();
    } catch (IOException e) {
      return path.toAbsolutePath().normalize();
    }
  }

  /**
   * Records a content signature for subsequent stale-build detection.
   *
   * @param root root from which the search begins
   * @return content signatures keyed by build input
   * @throws IOException if reading or writing the required data fails
   */
  private static Map<String, String> fingerprint(Path root) throws IOException {
    var map = new TreeMap<>(InputTree.scan(root));
    for (var e : settingsPaths().entrySet())
      map.put(
          "@maven-" + e.getKey(),
          Files.exists(e.getValue()) ? InputTree.signature(e.getValue()) : "absent");
    return Map.copyOf(map);
  }

  /**
   * Copies effective settings into the private build input tree.
   *
   * @param work operation to perform while the resource is retained
   * @throws IOException if reading or writing the required data fails
   */
  private static void isolateSettings(Path work) throws IOException {
    for (var e : settingsPaths().entrySet()) {
      Path dest = work.resolve(e.getKey() + ".xml");
      if (Files.exists(e.getValue())) Files.copy(e.getValue(), dest);
      else Files.writeString(dest, "<" + e.getKey() + "/>");
    }
  }

  /** Stale for build refresh. */
  private static final class Stale extends IOException {
    /**
     * Creates stale from message.
     *
     * @param message message delivered to the caller
     */
    Stale(String message) {
      super(message);
    }
  }

  /**
   * Stops the build before the next stage if cancellation was requested.
   *
   * @param run active execution whose cancellation and completion are tracked
   */
  private static void checkCancelled(Run run) {
    if (run.cancelled.get()) throw new CancellationException("Build cancelled");
  }

  /**
   * Assembles the Maven arguments for the selected reactor and context.
   *
   * @param workspace path to workspace
   * @param metadata metadata obtained without constructing application objects
   * @param context designer configuration context
   * @param fallback value used when no explicit declaration is present
   * @return matching text entries for build refresh
   * @throws IOException if reading or writing the required data fails
   */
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
    String capturePlugin = "de.neitzel.fxdesigner:designer-maven-plugin:" + DesignerVersion.value();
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
            "-DskipNativeBuild=true",
            "-DskipNativeTests=true",
            capturePlugin + ":plan",
            "clean",
            capturePlugin + ":dependencies",
            "package",
            capturePlugin + ":capture",
            "-Ddesigner.captureDir=" + metadata));
    return List.copyOf(command);
  }

  /**
   * Converts a selected reactor module into a Maven project selector.
   *
   * @param root root from which the search begins
   * @param value value supplied to the operation
   * @return CSS selector used to locate a live control
   * @throws IOException if reading or writing the required data fails
   */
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

  /**
   * Selects a successful snapshot whose runtime and source inputs still match.
   *
   * @param request request being handled
   * @return lease on the snapshot matching the current inputs
   * @throws Exception if the current context or its recorded runtime inputs cannot be validated
   */
  public SnapshotStore.Lease previewCurrent(Request request) throws Exception {
    return previewCurrent(request, Set.of());
  }

  /**
   * Saved FXML may differ only when that exact resource is supplied by the immutable draft overlay.
   * @param request request being handled
   * @param overlaidFXML overlaid FXML in the selected set
   * @return lease on the snapshot matching the current inputs
   * @throws Exception if the current context or its recorded runtime inputs cannot be validated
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

  /**
   * Compares live inputs with the signatures retained in the build snapshot.
   *
   * @param captured previously recorded input state used for comparison
   * @param current state observed at the time of the operation
   * @param root root from which the search begins
   * @param overlays overlays in the selected set
   * @return whether the inputs match condition holds
   * @throws IOException if reading or writing the required data fails
   */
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

  /**
   * Checks that the recorded runtime still corresponds to the configured installation.
   *
   * @param request request being handled
   * @param snapshot captured state used by this operation
   * @return whether the runtime matches condition holds
   * @throws Exception if the runtime installation or the captured artifact inputs cannot be inspected
   */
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

  /**
   * Selects the explicitly requested last successful snapshot, including stale state.
   *
   * @param context designer configuration context
   * @return lease on the explicitly selected last successful build
   * @throws IOException if reading or writing the required data fails
   */
  public SnapshotStore.Lease previewLastSuccessful(String context) throws IOException {
    var state = store.state(context);
    if (state.lastSuccessful() == null) throw new IOException("No successful build available");
    return store.lease(state.lastSuccessful());
  }

  /** Releases the build execution resources owned by this context. */
  public synchronized void close() {
    closed = true;
    if (active != null) active.cancel();
  }
}
