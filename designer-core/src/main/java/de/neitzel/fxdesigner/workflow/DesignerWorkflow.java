package de.neitzel.fxdesigner.workflow;

import static de.neitzel.fxdesigner.protocol.WireProtocol.*;

import de.neitzel.fxdesigner.build.*;
import de.neitzel.fxdesigner.contracts.*;
import de.neitzel.fxdesigner.host.*;
import de.neitzel.fxdesigner.protocol.*;
import java.net.URI;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;

/**
 * Shared build, discovery and render owner. Hosts supply only documents, runtimes and presentation.
 */
public final class DesignerWorkflow implements AutoCloseable {
  /**
   * Example for designer workflow carrying ID, label and view resource.
   *
   * @param id identifier used to locate the requested entry
   * @param label label shown to the user
   * @param viewResource classpath name of the view's FXML resource
   * @param componentPackage Java package used for the generated component
   */
  public record Example(String id, String label, String viewResource, String componentPackage) {}

  /**
   * Image for designer workflow carrying node, width and height.
   *
   * @param node node being inspected or manipulated
   * @param width horizontal extent in logical pixels
   * @param height vertical extent in logical pixels
   * @param rgba target-rendered pixel bytes in red, green, blue and alpha order
   * @param revisions document revisions represented by the inputs
   * @param snapshot captured state used by this operation
   * @param metrics layout measurements captured for the rendered target
   * @param session session associated with this operation
   */
  public record Image(
      String node,
      int width,
      int height,
      byte[] rgba,
      Map<String, Long> revisions,
      String snapshot,
      LayoutMetrics metrics,
      String session) {
    /**
     * Creates image from node, width and height.
     *
     * @param node node being inspected or manipulated
     * @param width horizontal extent in logical pixels
     * @param height vertical extent in logical pixels
     * @param rgba target-rendered pixel bytes in red, green, blue and alpha order
     * @param revisions document revisions represented by the inputs
     * @param snapshot captured state used by this operation
     * @param metrics layout measurements captured for the rendered target
     * @param session session associated with this operation
     */
    public Image {
      rgba = rgba.clone();
      revisions = Map.copyOf(revisions);
    }

    /**
     * Returns a defensive copy of the target-rendered pixel buffer.
     *
     * @return RGBA pixels read from the target image
     */
    public byte[] rgba() {
      return rgba.clone();
    }
  }

  /** Adapter providing document, navigation and diagnostic services. */
  private final HostServices host;
  /** Effective Maven reactor for this selection. */
  private final Path reactor;
  /** Build or captured build identity used by the operation. */
  private final BuildRefresh build;
  /** Request being handled. */
  private final BuildRefresh.Request request;
  /** Worker tool artifacts supplied to the target JVM. */
  private final List<Path> tools;
  /** Receives progress and diagnostic output from the preview workflow. */
  private final Consumer<String> log;
  /** Currently active operation owned by the coordinator. */
  private PreviewWorker active;
  /** Owns the retained session used to obtain preview frames. */
  private final LatestSession<PreviewWorker> rendering =
      new LatestSession<>(PreviewWorker::healthy);
  /** Sequence used to invalidate obsolete preview results. */
  private final java.util.concurrent.atomic.AtomicLong renderRequests =
      new java.util.concurrent.atomic.AtomicLong();
  /** Process ID of the worker producing the preview. */
  private volatile long renderingPid = -1;

  /**
   * Identifies the separate target process responsible for the preview.
   *
   * @return operating-system process ID of the active rendering worker
   */
  public long renderingPid() {
    return renderingPid;
  }

  /**
   * Render key for designer workflow carrying snapshot, example and drafts.
   *
   * @param snapshot captured state used by this operation
   * @param example preview example selected for this session
   * @param drafts in-memory revisions to use in place of files on disk
   * @param last whether last applies
   */
  private record RenderKey(
      String snapshot, String example, List<DocumentSnapshot> drafts, boolean last) {}

  /** Generation used to discard obsolete asynchronous results. */
  private volatile long generation;
  /** Whether closed applies. */
  private boolean closed;

  /**
   * Initializes designer workflow with host, tools and log.
   *
   * @param host adapter providing document, navigation and diagnostic services
   * @param configuration shared project configuration
   * @param context designer configuration context
   * @param maven path to Maven
   * @param tools worker tool artifacts supplied to the target JVM
   * @param log consumer
   * @throws Exception if the supplied state cannot be initialized
   */
  public DesignerWorkflow(
      HostServices host,
      Path configuration,
      String context,
      Path maven,
      List<Path> tools,
      Consumer<String> log)
      throws Exception {
    this.host = host;
    reactor = configuration.toAbsolutePath().getParent().toRealPath();
    this.tools = List.copyOf(tools);
    this.log = log;
    request = new BuildRefresh.Request(configuration, context, maven);
    build =
        new BuildRefresh(
            host,
            new SnapshotStore(
                configuration
                    .toAbsolutePath()
                    .getParent()
                    .resolve(".neitzel-fx-designer/snapshots")));
    host.lifecycle().own(this);
  }

  /**
   * Maps a class reference to a navigable application source location.
   *
   * @param type declared type or category
   * @return stage completed with the resulting resource identifier
   */
  public CompletionStage<URI> javaSource(String type) {
    if (type == null || !type.matches("[A-Za-z_$][A-Za-z0-9_$]*(\\.[A-Za-z_$][A-Za-z0-9_$]*)*"))
      return CompletableFuture.failedFuture(new IllegalArgumentException("Invalid Java type"));
    return CompletableFuture.supplyAsync(
        () -> {
          try (var selected = build.previewLastSuccessful(request.context())) {
            var roots =
                new com.fasterxml.jackson.databind.ObjectMapper()
                    .readValue(selected.snapshot().details().get("sourceRoots"), String[].class);
            var matches = new LinkedHashSet<URI>();
            for (String root : roots) {
              Path file = Path.of(root).resolve(type.replace('.', '/') + ".java");
              if (Files.isRegularFile(file)) matches.add(file.toRealPath().toUri());
            }
            if (matches.size() != 1)
              throw new IllegalStateException("No unique Java source for " + type);
            return matches.iterator().next();
          } catch (Exception error) {
            throw new CompletionException(error);
          }
        });
  }

  /**
   * Component source for designer workflow carrying document, origin and editable.
   *
   * @param document source document involved in the operation
   * @param origin location or declaration from which the value was obtained
   * @param editable whether the source permits edits
   */
  public record ComponentSource(URI document, String origin, boolean editable) {
    /**
     * Formats this entry for display by the host.
     *
     * @return formatted text
     */
    public String toString() {
      return (editable ? "Source: " : "Read-only: ") + origin;
    }
  }

  /**
   * Locates the FXML definition for the selected component occurrence.
   *
   * @param type declared type or category
   * @return stage completed with the resulting resource identifier
   */
  public CompletionStage<URI> componentSource(String type) {
    return componentSources(type)
        .thenApply(
            sources -> {
              if (sources.size() != 1)
                throw new IllegalStateException("Component has no unique source: " + type);
              return sources.getFirst().document();
            });
  }

  /**
   * Collects navigable component definitions from the built runtime.
   *
   * @param type declared type or category
   * @return stage completed with the resulting ordered entries
   */
  public CompletionStage<List<ComponentSource>> componentSources(String type) {
    if (!type.matches("[A-Za-z_$][A-Za-z0-9_$]*(\\.[A-Za-z_$][A-Za-z0-9_$]*)*"))
      return CompletableFuture.failedFuture(
          new IllegalArgumentException("Invalid Component class name"));
    return CompletableFuture.supplyAsync(
        () -> {
          try (var lease = build.previewLastSuccessful(request.context())) {
            String resource = type.replace('.', '/') + ".fxml";
            var roots =
                new com.fasterxml.jackson.databind.ObjectMapper()
                    .readValue(lease.snapshot().details().get("sourceRoots"), String[].class);
            var sources = new LinkedHashMap<URI, ComponentSource>();
            for (String root : roots) {
              Path path = Path.of(root).resolve(resource);
              if (Files.isRegularFile(path)) {
                URI uri = path.toRealPath().toUri();
                sources.put(uri, new ComponentSource(uri, path.toString(), Files.isWritable(path)));
              }
            }
            if (!sources.isEmpty()) return List.copyOf(sources.values());
            for (Path artifact : lease.runtime()) {
              if (Files.isDirectory(artifact)) continue;
              try (var jar = new java.util.zip.ZipFile(artifact.toFile())) {
                var entry = jar.getEntry(resource);
                if (entry == null) continue;
                byte[] bytes;
                try (var input = jar.getInputStream(entry)) {
                  bytes = input.readNBytes(1024 * 1024 + 1);
                }
                if (bytes.length > 1024 * 1024)
                  throw new java.io.IOException("Component source exceeds 1 MiB");
                String hash =
                    HexFormat.of()
                        .formatHex(
                            java.security.MessageDigest.getInstance("SHA-256").digest(bytes));
                Path file =
                    request
                        .configuration()
                        .getParent()
                        .resolve(".neitzel-fx-designer/sources")
                        .resolve(hash)
                        .resolve(resource);
                Files.createDirectories(file.getParent());
                if (!Files.exists(file)) {
                  Files.write(file, bytes, StandardOpenOption.CREATE_NEW);
                  if (!file.toFile().setWritable(false, false))
                    throw new java.io.IOException("Cannot protect dependency source");
                }
                String origin =
                    "build "
                        + lease.snapshot().id()
                        + " / "
                        + artifact.getFileName()
                        + "!/"
                        + resource;
                Files.writeString(file.resolveSibling(file.getFileName() + ".origin"), origin);
                sources.put(file.toUri(), new ComponentSource(file.toUri(), origin, false));
              }
            }
            if (sources.isEmpty())
              throw new IllegalStateException(
                  "No Component FXML in captured sources/runtime: " + type);
            return List.copyOf(sources.values());
          } catch (Exception error) {
            throw new CompletionException(error);
          }
        });
  }

  /**
   * Cancels obsolete preview work and starts a fresh context build.
   *
   * @param approved user approval state for applying the proposed change
   * @return build or captured build identity used by the operation
   */
  public BuildRefresh.Run build(Map<URI, Long> approved) {
    cancel();
    return build.start(request, approved, line -> log.accept(line.line()));
  }

  /**
   * Identifies the build snapshot associated with this workflow.
   *
   * @param origin location or declaration from which the value was obtained
   * @return stage completed with the resulting text
   */
  public CompletionStage<String> currentBuildId(URI origin) {
    return host.documents()
        .snapshots()
        .thenCompose(
            drafts ->
                CompletableFuture.supplyAsync(
                    () -> {
                      var overlays = new HashSet<URI>();
                      overlays.add(origin);
                      drafts.stream()
                          .map(DocumentSnapshot::document)
                          .filter(
                              uri ->
                                  uri.toString().endsWith(".fxml")
                                      && Path.of(uri).startsWith(reactor))
                          .forEach(overlays::add);
                      try (var lease = build.previewCurrent(request, overlays)) {
                        return lease.snapshot().id();
                      } catch (Exception e) {
                        throw new CompletionException(e);
                      }
                    }));
  }

  /**
   * Requests binding discovery from the target runtime.
   *
   * @param last whether last applies
   * @param document source document involved in the operation
   * @param path location or property path to resolve
   * @param direction direction in which the binding propagates values
   * @return stage completed with the discovered binding candidates and diagnostics
   */
  public CompletionStage<BindingMetadata> bindings(
      boolean last, DocumentSnapshot document, String path, String direction) {
    return bindingDetails(last, document, path, direction, "", "");
  }

  /**
   * Requests metadata for the selected control and model context.
   *
   * @param last whether last applies
   * @param document source document involved in the operation
   * @param path location or property path to resolve
   * @param direction direction in which the binding propagates values
   * @param control control referenced by the declaration
   * @param property property addressed on the selected object
   * @return stage completed with the discovered binding candidates and diagnostics
   */
  public CompletionStage<BindingMetadata> bindingDetails(
      boolean last,
      DocumentSnapshot document,
      String path,
      String direction,
      String control,
      String property) {
    return host.documents()
        .snapshots()
        .thenCompose(
            known -> {
              var captured = new LinkedHashMap<URI, DocumentSnapshot>();
              known.stream()
                  .filter(
                      d ->
                          d.document().toString().endsWith(".fxml")
                              && Path.of(d.document()).startsWith(reactor)
                              && !Path.of(d.document())
                                  .startsWith(reactor.resolve(".neitzel-fx-designer")))
                  .forEach(d -> captured.put(d.document(), d));
              captured.put(document.document(), document);
              var revisions = new LinkedHashMap<String, Long>();
              captured.values().forEach(d -> revisions.put(d.document().toString(), d.revision()));
              return execute(
                  last,
                  List.copyOf(captured.values()),
                  worker -> {
                    var result =
                        worker.request(
                            Operation.BINDINGS,
                            revisions,
                            0,
                            0,
                            PreviewMessages.encode(
                                Map.of(
                                    "fxml",
                                    document.text(),
                                    "path",
                                    path,
                                    "direction",
                                    direction,
                                    "control",
                                    control,
                                    "property",
                                    property,
                                    "resource",
                                    worker.resource(document.document()))),
                            Duration.ofSeconds(15));
                    for (var draft : captured.values())
                      try (var current =
                          host.documents().open(draft.document()).toCompletableFuture().get()) {
                        if (current.snapshot().toCompletableFuture().get().revision()
                            != draft.revision())
                          throw new CancellationException("Draft changed during discovery");
                      }
                    return BindingMetadata.decode(PreviewMessages.decode(result.payload()));
                  });
            });
  }

  /**
   * Requests the built application's catalog of preview examples.
   *
   * @param lastSuccessful identity of the most recent successful build
   * @return stage completed with the resulting ordered entries
   */
  public CompletionStage<List<Example>> discover(boolean lastSuccessful) {
    return discover(lastSuccessful, false, List.of());
  }

  /**
   * Requests the built application's catalog of preview examples.
   *
   * @param lastSuccessful identity of the most recent successful build
   * @param allProviders whether all providers applies
   * @param documents source documents involved in the operation
   * @return stage completed with the resulting ordered entries
   */
  private CompletionStage<List<Example>> discover(
      boolean lastSuccessful, boolean allProviders, List<DocumentSnapshot> documents) {
    return execute(
        lastSuccessful,
        documents,
        worker -> {
          var packet =
              worker.request(
                  Operation.DISCOVER, Map.of(), 0, 0, new byte[0], Duration.ofSeconds(15));
          var data = PreviewMessages.decode(packet.payload());
          if (!"1".equals(data.get("format")))
            throw new IllegalArgumentException("Unsupported metadata version");
          int count = Integer.parseInt(data.get("count"));
          if (count < 0 || count > 1024)
            throw new IllegalArgumentException("Invalid example count");
          var result = new ArrayList<Example>();
          var config = worker.context();
          for (int i = 0; i < count; i++) {
            String p = "example." + i + ".";
            String id = data.get(p + "id");
            if ((allProviders || config.preview().provider().equals(data.get(p + "providerClass")))
                && (config.preview().examples().isEmpty()
                    || config.preview().examples().contains(id)))
              result.add(
                  new Example(
                      id,
                      data.get(p + "label"),
                      data.get(p + "viewResource"),
                      data.get(p + "componentPackage")));
          }
          return List.copyOf(result);
        });
  }

  /**
   * Filters examples by the view resource they advertise.
   *
   * @param last whether last applies
   * @param document source document involved in the operation
   * @return stage completed with the resulting ordered entries
   */
  public CompletionStage<List<Example>> examplesFor(boolean last, URI document) {
    return host.documents()
        .snapshots()
        .thenCompose(
            drafts ->
                discover(
                    last,
                    true,
                    drafts.stream()
                        .filter(
                            d ->
                                d.document().toString().endsWith(".fxml")
                                    && Path.of(d.document()).startsWith(reactor)
                                    && !Path.of(d.document())
                                        .startsWith(reactor.resolve(".neitzel-fx-designer")))
                        .toList()))
        .thenApply(
            entries -> {
              try (var selected = lease(true, List.of())) {
                var roots =
                    new com.fasterxml.jackson.databind.ObjectMapper()
                        .readValue(
                            selected.snapshot().details().get("sourceRoots"), String[].class);
                Path file = Path.of(document).toRealPath();
                var matching = new HashSet<String>();
                for (String root : roots) {
                  if (!Files.isDirectory(Path.of(root))) continue;
                  Path base = Path.of(root).toRealPath();
                  if (file.startsWith(base))
                    matching.add(
                        base.relativize(file).toString().replace(java.io.File.separatorChar, '/'));
                }
                return entries.stream().filter(e -> matching.contains(e.viewResource())).toList();
              } catch (Exception error) {
                throw new CompletionException(error);
              }
            });
  }

  /** Process ID of the live preview worker. */
  private volatile long interactivePid = -1;
  /** Callback notifying the host that the live preview window closed. */
  private volatile Runnable interactiveClosed = () -> {};

  /**
   * Registers the host notification for closure of an interactive target window.
   *
   * @param action operation to execute on the required thread
   */
  public void onInteractiveClosed(Runnable action) {
    interactiveClosed = Objects.requireNonNull(action);
  }

  /**
   * Requests a live preview window in the target process.
   *
   * @param last whether last applies
   * @param example preview example selected for this session
   * @param drafts in-memory revisions to use in place of files on disk
   * @return stage completed when the host operation finishes
   */
  public CompletionStage<Void> interactive(
      boolean last, String example, List<DocumentSnapshot> drafts) {
    long ownerGeneration;
    synchronized (this) {
      ownerGeneration = generation;
    }
    return executeRetained(
        last,
        example,
        drafts,
        worker -> {
          var revisions = new TreeMap<String, Long>();
          drafts.forEach(d -> revisions.put(d.document().toString(), d.revision()));
          if (interactivePid == worker.pid()) return null;
          worker.request(
              Operation.INTERACTIVE,
              revisions,
              640,
              480,
              PreviewMessages.encode(Map.of("example", example, "node", "")),
              Duration.ofSeconds(worker.context().preview().requestTimeoutSeconds()));
          synchronized (this) {
            if (generation != ownerGeneration) throw new CancellationException();
            interactivePid = worker.pid();
          }
          long pid = worker.pid();
          worker
              .exited()
              .thenRun(
                  () -> {
                    if (generation == ownerGeneration && interactivePid == pid) {
                      cancel();
                      interactiveClosed.run();
                    }
                  });
          return null;
        });
  }

  /**
   * Size for designer workflow carrying width and height.
   *
   * @param width horizontal extent in logical pixels
   * @param height vertical extent in logical pixels
   */
  public record Size(int width, int height) {}

  /**
   * Requests target pixels for the selected document and preview example.
   *
   * @param lastSuccessful identity of the most recent successful build
   * @param example preview example selected for this session
   * @param node node being inspected or manipulated
   * @param width horizontal extent in logical pixels
   * @param height vertical extent in logical pixels
   * @param drafts in-memory revisions to use in place of files on disk
   * @return stage completed with the target-rendered preview
   */
  public CompletionStage<Image> render(
      boolean lastSuccessful,
      String example,
      String node,
      int width,
      int height,
      List<DocumentSnapshot> drafts) {
    return renderImages(lastSuccessful, example, Map.of(node, new Size(width, height)), drafts)
        .thenApply(images -> images.getFirst());
  }

  /**
   * All Component images in this batch come from one loaded parent and one shared Model graph.
   *
   * @param lastSuccessful identity of the most recent successful build
   * @param example preview example selected for this session
   * @param nodes nodes participating in the current traversal
   * @param drafts in-memory revisions to use in place of files on disk
   * @return stage completed with the resulting ordered entries
   */
  public CompletionStage<List<Image>> renderImages(
      boolean lastSuccessful,
      String example,
      Map<String, Size> nodes,
      List<DocumentSnapshot> drafts) {
    var requested = new LinkedHashMap<>(nodes);
    var captured = List.copyOf(drafts);
    if (requested.isEmpty() || requested.size() > 128)
      return CompletableFuture.failedFuture(
          new IllegalArgumentException("Invalid render node count"));
    long bytes = 0;
    for (var size : requested.values()) {
      if (size.width() < 1
          || size.height() < 1
          || size.width() > 8192
          || size.height() > 8192
          || (long) size.width() * size.height() * 4 > MAX_IMAGE)
        return CompletableFuture.failedFuture(
            new IllegalArgumentException("Invalid render dimensions"));
      bytes += (long) size.width() * size.height() * 4;
    }
    if (bytes > 64L * 1024 * 1024)
      return CompletableFuture.failedFuture(
          new IllegalArgumentException("Render batch exceeds 64 MiB"));
    return executeRetained(
        lastSuccessful,
        example,
        captured,
        worker -> {
          var revisions = new TreeMap<String, Long>();
          captured.forEach(d -> revisions.put(d.document().toString(), d.revision()));
          var images = new ArrayList<Image>();
          for (var entry : requested.entrySet()) {
            var size = entry.getValue();
            String node = entry.getKey();
            var measured =
                worker.request(
                    Operation.MEASURE,
                    revisions,
                    size.width(),
                    size.height(),
                    PreviewMessages.encode(Map.of("example", example, "node", node)),
                    Duration.ofSeconds(worker.context().preview().requestTimeoutSeconds()));
            var metrics = LayoutMetrics.decode(PreviewMessages.decode(measured.payload()));
            var result =
                worker.request(
                    Operation.RENDER,
                    revisions,
                    size.width(),
                    size.height(),
                    PreviewMessages.encode(
                        Map.of("example", example, "node", metrics.occurrence())),
                    Duration.ofSeconds(worker.context().preview().requestTimeoutSeconds()));
            images.add(
                new Image(
                    node,
                    size.width(),
                    size.height(),
                    result.payload(),
                    revisions,
                    result.identity().snapshot(),
                    metrics,
                    result.identity().session()));
          }
          for (var draft : captured) {
            try (var doc = host.documents().open(draft.document()).toCompletableFuture().get()) {
              if (doc.snapshot().toCompletableFuture().get().revision() != draft.revision())
                throw new CancellationException("Draft changed during rendering");
            }
          }
          return List.copyOf(images);
        });
  }

  /**
   * Obtains a lease that keeps the selected runtime available.
   *
   * @param last whether last applies
   * @param drafts in-memory revisions to use in place of files on disk
   * @return ownership claim held until the captured runtime is released
   * @throws Exception if the snapshot cannot be located, verified or held for the requested preview
   */
  private SnapshotStore.Lease lease(boolean last, List<DocumentSnapshot> drafts) throws Exception {
    return last
        ? build.previewLastSuccessful(request.context())
        : build.previewCurrent(
            request,
            drafts.stream()
                .map(DocumentSnapshot::document)
                .collect(java.util.stream.Collectors.toSet()));
  }

  /**
   * Executes work against the retained, revision-matched target session.
   *
   * @param <T> type of value produced or consumed
   * @param last whether last applies
   * @param example preview example selected for this session
   * @param drafts in-memory revisions to use in place of files on disk
   * @param work operation to perform while the resource is retained
   * @return stage completed with the work result, or exceptionally if cancelled or superseded
   */
  private <T> CompletionStage<T> executeRetained(
      boolean last, String example, List<DocumentSnapshot> drafts, Work<T> work) {
    long ticket = renderRequests.incrementAndGet();
    return CompletableFuture.supplyAsync(
            () -> {
              try (var selected = lease(last, drafts)) {
                return new RenderKey(
                    selected.snapshot().id(),
                    example,
                    drafts.stream()
                        .sorted(Comparator.comparing(d -> d.document().toString()))
                        .toList(),
                    last);
              } catch (Exception e) {
                throw new CompletionException(e);
              }
            })
        .thenCompose(
            key -> {
              synchronized (this) {
                if (closed || renderRequests.get() != ticket)
                  return CompletableFuture.failedFuture(new CancellationException("Superseded"));
                return rendering.submit(
                    key,
                    () -> {
                      var selected = lease(last, drafts);
                      if (!selected.snapshot().id().equals(key.snapshot())) {
                        selected.close();
                        throw new CancellationException("Build changed during worker startup");
                      }
                      var worker = new PreviewWorker(new DraftOverlay(selected, drafts));
                      return worker;
                    },
                    worker -> {
                      worker.ensureStarted(tools, log);
                      renderingPid = worker.pid();
                      T value = work.run(worker);
                      if (ticket != renderRequests.get())
                        throw new CancellationException("Superseded");
                      return value;
                    });
              }
            });
  }

  /**
   * Operation performed against a retained session resource.
   *
   * @param <T> type of value produced or consumed
   */
  private interface Work<T> {
    /**
     * Executes the requested operation against the supplied target worker.
     *
     * @param worker target process serving the preview request
     * @return result of applying the work to the retained resource
     * @throws Exception if the target worker rejects the operation or its response cannot be read
     */
    T run(PreviewWorker worker) throws Exception;
  }

  /**
   * Invokes an operation against the chosen application build.
   *
   * @param <T> type of value produced or consumed
   * @param last whether last applies
   * @param drafts in-memory revisions to use in place of files on disk
   * @param work operation to perform while the resource is retained
   * @return stage completed with the work result, or exceptionally if cancelled or superseded
   */
  private <T> CompletionStage<T> execute(
      boolean last, List<DocumentSnapshot> drafts, Work<T> work) {
    cancel();
    long ticket;
    synchronized (this) {
      if (closed)
        return CompletableFuture.failedFuture(new IllegalStateException("Designer closed"));
      ticket = generation;
    }
    var result = new CompletableFuture<T>();
    Thread.ofVirtual()
        .start(
            () -> {
              PreviewWorker worker = null;
              try {
                var lease =
                    last
                        ? build.previewLastSuccessful(request.context())
                        : build.previewCurrent(
                            request,
                            drafts.stream()
                                .map(DocumentSnapshot::document)
                                .collect(java.util.stream.Collectors.toSet()));
                worker = new PreviewWorker(new DraftOverlay(lease, drafts));
                synchronized (this) {
                  if (closed || ticket != generation) throw new CancellationException();
                  active = worker;
                }
                var owned = worker;
                // Hard deadline also covers unresponsive FX, construction and handshake.
                var watchdog =
                    Thread.ofVirtual()
                        .start(
                            () -> {
                              try {
                                Thread.sleep(45000);
                                owned.close();
                              } catch (InterruptedException ignored) {
                              }
                            });
                try {
                  worker.start(tools, log);
                  T value = work.run(worker);
                  synchronized (this) {
                    if (closed || ticket != generation) throw new CancellationException();
                    result.complete(value);
                  }
                } finally {
                  watchdog.interrupt();
                }
              } catch (Throwable e) {
                result.completeExceptionally(e);
              } finally {
                if (worker != null) worker.close();
                synchronized (this) {
                  if (active == worker) active = null;
                }
              }
            });
    return result;
  }

  /** Invalidates outstanding render requests and cancels retained preview work. */
  public synchronized void cancel() {
    generation++;
    renderRequests.incrementAndGet();
    interactivePid = -1;
    rendering.cancel();
    renderingPid = -1;
    var old = active;
    active = null;
    if (old != null) Thread.ofVirtual().start(old::close);
  }

  /** Releases resources owned by this instance. */
  public synchronized void close() {
    if (closed) return;
    closed = true;
    cancel();
    rendering.close();
    build.close();
  }
}
