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
  public record Example(String id, String label, String viewResource, String componentPackage) {}

  public record Image(
      String node,
      int width,
      int height,
      byte[] rgba,
      Map<String, Long> revisions,
      String snapshot,
      LayoutMetrics metrics,
      String session) {
    public Image {
      rgba = rgba.clone();
      revisions = Map.copyOf(revisions);
    }

    public byte[] rgba() {
      return rgba.clone();
    }
  }

  private final HostServices host;
  private final Path reactor;
  private final BuildRefresh build;
  private final BuildRefresh.Request request;
  private final List<Path> tools;
  private final Consumer<String> log;
  private PreviewWorker active;
  private final LatestSession<PreviewWorker> rendering =
      new LatestSession<>(PreviewWorker::healthy);
  private final java.util.concurrent.atomic.AtomicLong renderRequests =
      new java.util.concurrent.atomic.AtomicLong();
  private volatile long renderingPid = -1;

  public long renderingPid() {
    return renderingPid;
  }

  private record RenderKey(
      String snapshot, String example, List<DocumentSnapshot> drafts, boolean last) {}

  private volatile long generation;
  private boolean closed;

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

  public record ComponentSource(URI document, String origin, boolean editable) {
    public String toString() {
      return (editable ? "Source: " : "Read-only: ") + origin;
    }
  }

  public CompletionStage<URI> componentSource(String type) {
    return componentSources(type)
        .thenApply(
            sources -> {
              if (sources.size() != 1)
                throw new IllegalStateException("Component has no unique source: " + type);
              return sources.getFirst().document();
            });
  }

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

  public BuildRefresh.Run build(Map<URI, Long> approved) {
    cancel();
    return build.start(request, approved, line -> log.accept(line.line()));
  }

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

  public CompletionStage<BindingMetadata> bindings(
      boolean last, DocumentSnapshot document, String path, String direction) {
    return bindingDetails(last, document, path, direction, "", "");
  }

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

  public CompletionStage<List<Example>> discover(boolean lastSuccessful) {
    return discover(lastSuccessful, false, List.of());
  }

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

  private volatile long interactivePid = -1;
  private volatile Runnable interactiveClosed = () -> {};

  public void onInteractiveClosed(Runnable action) {
    interactiveClosed = Objects.requireNonNull(action);
  }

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

  public record Size(int width, int height) {}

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

  /** All Component images in this batch come from one loaded parent and one shared Model graph. */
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

  private SnapshotStore.Lease lease(boolean last, List<DocumentSnapshot> drafts) throws Exception {
    return last
        ? build.previewLastSuccessful(request.context())
        : build.previewCurrent(
            request,
            drafts.stream()
                .map(DocumentSnapshot::document)
                .collect(java.util.stream.Collectors.toSet()));
  }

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

  private interface Work<T> {
    T run(PreviewWorker worker) throws Exception;
  }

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

  public synchronized void close() {
    if (closed) return;
    closed = true;
    cancel();
    rendering.close();
    build.close();
  }
}
