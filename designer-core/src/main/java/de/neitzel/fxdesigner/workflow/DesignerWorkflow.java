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
      String snapshot) {
    public Image {
      rgba = rgba.clone();
      revisions = Map.copyOf(revisions);
    }

    public byte[] rgba() {
      return rgba.clone();
    }
  }

  private final HostServices host;
  private final BuildRefresh build;
  private final BuildRefresh.Request request;
  private final List<Path> tools;
  private final Consumer<String> log;
  private PreviewWorker active;
  private long generation;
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

  public CompletionStage<URI> componentSource(String type) {
    if (!type.matches("[A-Za-z_$][A-Za-z0-9_$]*(\\.[A-Za-z_$][A-Za-z0-9_$]*)*"))
      return CompletableFuture.failedFuture(
          new IllegalArgumentException("Invalid Component class name"));
    return CompletableFuture.supplyAsync(
        () -> {
          try (var lease = build.previewLastSuccessful(request.context())) {
            var roots =
                new com.fasterxml.jackson.databind.ObjectMapper()
                    .readValue(lease.snapshot().details().get("sourceRoots"), String[].class);
            var matches = new LinkedHashSet<Path>();
            for (String root : roots) {
              Path path = Path.of(root).resolve(type.replace('.', '/') + ".fxml");
              if (Files.isRegularFile(path)) matches.add(path.toRealPath());
            }
            if (matches.size() != 1)
              throw new IllegalStateException(
                  "Component has no unique editable FXML source in the captured reactor: " + type);
            return matches.iterator().next().toUri();
          } catch (Exception e) {
            throw new CompletionException(e);
          }
        });
  }

  public BuildRefresh.Run build(Map<URI, Long> approved) {
    cancel();
    return build.start(request, approved, line -> log.accept(line.line()));
  }

  public CompletionStage<List<Example>> discover(boolean lastSuccessful) {
    return execute(
        lastSuccessful,
        List.of(),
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
            if (config.preview().provider().equals(data.get(p + "providerClass"))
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
    return execute(
        lastSuccessful,
        captured,
        worker -> {
          var revisions = new TreeMap<String, Long>();
          captured.forEach(d -> revisions.put(d.document().toString(), d.revision()));
          var images = new ArrayList<Image>();
          for (var entry : requested.entrySet()) {
            var size = entry.getValue();
            String node = entry.getKey();
            var result =
                worker.request(
                    Operation.RENDER,
                    revisions,
                    size.width(),
                    size.height(),
                    PreviewMessages.encode(Map.of("example", example, "node", node)),
                    Duration.ofSeconds(30));
            images.add(
                new Image(
                    node,
                    size.width(),
                    size.height(),
                    result.payload(),
                    revisions,
                    result.identity().snapshot()));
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
    var old = active;
    active = null;
    if (old != null) Thread.ofVirtual().start(old::close);
  }

  public synchronized void close() {
    if (closed) return;
    closed = true;
    cancel();
    build.close();
  }
}
