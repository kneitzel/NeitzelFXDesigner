package de.neitzel.fxdesigner.target;

import de.neitzel.fx.view.*;
import de.neitzel.fxdesigner.preview.*;
import de.neitzel.injection.ApplicationContext;
import java.time.Duration;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import javafx.application.Platform;
import javafx.geometry.Rectangle2D;
import javafx.scene.*;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;

/** A worker owns one preview session and its managed Views. */
public final class TargetPreview implements AutoCloseable {
  private static final AtomicBoolean CONSUMED = new AtomicBoolean();
  private PreviewSession<?, ?> session;
  private LoadedView view;
  private final ViewModelContext models = new ViewModelContext();
  private Scene scene;
  private final Occurrences occurrences = new Occurrences();
  private javafx.stage.Stage interactive;

  private record WindowGeometry(double x, double y, double width, double height, double opacity) {}

  private WindowGeometry beforeWebSnapshot;
  private boolean closed;
  private final CompletableFuture<TargetPreview> ready = new CompletableFuture<>();
  private final CompletableFuture<Void> cleanup = new CompletableFuture<>();
  private final ScheduledExecutorService timer =
      Executors.newSingleThreadScheduledExecutor(
          r -> {
            var t = new Thread(r, "preview-deadline");
            t.setDaemon(true);
            return t;
          });

  public static TargetPreview open(
      ExampleDescriptor descriptor, ClassLoader loader, Duration timeout) {
    if (timeout.isNegative() || timeout.isZero() || timeout.compareTo(Duration.ofMinutes(5)) > 0)
      throw new IllegalArgumentException("Invalid readiness timeout");
    if (!CONSUMED.compareAndSet(false, true))
      throw new PreviewFailure(
          PreviewFailure.Code.SESSION_REUSE,
          "Start a fresh target JVM for every preview session",
          null);
    var preview = new TargetPreview();
    preview.timer.schedule(
        () ->
            preview.failOnFx(
                new PreviewFailure(
                    PreviewFailure.Code.TIMEOUT, "Preview readiness timed out", null)),
        timeout.toMillis(),
        TimeUnit.MILLISECONDS);
    try {
      Platform.runLater(() -> preview.load(descriptor, loader));
    } catch (RuntimeException e) {
      preview.timer.shutdownNow();
      preview.ready.completeExceptionally(e);
      preview.cleanup.complete(null);
    }
    return preview;
  }

  public CompletionStage<TargetPreview> ready() {
    return ready;
  }

  public CompletionStage<Void> cleanup() {
    return cleanup;
  }

  /** Target-thread access for interactive preview and the adapter tests, never sent over IPC. */
  public LoadedView loadedView() {
    fx();
    if (closed || view == null) throw new IllegalStateException("Preview not loaded");
    return view;
  }

  private void load(ExampleDescriptor d, ClassLoader loader) {
    fx();
    if (closed) return;
    var previous = Thread.currentThread().getContextClassLoader();
    Thread.currentThread().setContextClassLoader(loader);
    try {
      // Named modules need this one package open for Reflections' ClassLoader resource enumeration.
      for (Module module : ModuleLayer.boot().modules())
        if (module.getPackages().contains(d.componentPackage())
            && !module.isOpen(d.componentPackage()))
          throw failure(
              PreviewFailure.Code.MODULE_ACCESS,
              "Open component package " + d.componentPackage() + " for NeitzelLib scanning",
              null);
      Class<?> type = Class.forName(d.providerClass(), false, loader);
      if (!PreviewProvider.class.isAssignableFrom(type))
        throw failure(
            PreviewFailure.Code.PROVIDER,
            "Configured class does not implement PreviewProvider",
            null);
      var provider = (PreviewProvider<?, ?>) type.getConstructor().newInstance();
      Class<?> modelType = Class.forName(d.modelType(), false, loader);
      if (provider.modelType() != modelType)
        throw failure(
            PreviewFailure.Code.MODEL_TYPE, "Descriptor/provider Model types differ", null);
      session = provider.open(d.id());
      if (session == null || session.model() == null || !modelType.isInstance(session.model()))
        throw failure(
            PreviewFailure.Code.MODEL_TYPE, "Provider returned an incompatible Model", null);
      if (!(session.context() instanceof ApplicationContext context))
        throw failure(
            PreviewFailure.Code.CONTEXT_TYPE,
            "NeitzelLib preview requires an ApplicationContext",
            null);
      var resource = loader.getResource(d.viewResource());
      if (resource == null)
        throw failure(
            PreviewFailure.Code.RESOURCE,
            "View resource unavailable: " + d.viewResource() + "; check module resource openness",
            null);
      var xml = javax.xml.parsers.DocumentBuilderFactory.newInstance();
      xml.setNamespaceAware(true);
      xml.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
      boolean component;
      try (var input = resource.openStream()) {
        var element = xml.newDocumentBuilder().parse(input).getDocumentElement();
        component =
            "http://javafx.com/fxml/1".equals(element.getNamespaceURI())
                && "root".equals(element.getLocalName());
      }
      if (component) {
        String name =
            d.viewResource().substring(0, d.viewResource().length() - 5).replace('/', '.');
        var componentType = Class.forName(name, false, loader).asSubclass(Parent.class);
        view = ViewLoader.loadComponent(componentType, session.model(), context, models);
      } else view = ViewLoader.load(resource, session.model(), context, models);
      scene = new Scene(view.getRoot(), 420, 240);
      interactive = new javafx.stage.Stage();
      interactive.setScene(scene);
      layout(420, 240);
      var wait = session.ready();
      if (wait == null)
        throw failure(PreviewFailure.Code.READINESS, "Provider returned no readiness stage", null);
      wait.whenComplete(
          (v, e) ->
              Platform.runLater(
                  () -> {
                    if (closed) return;
                    if (e != null) {
                      failOnFx(
                          failure(PreviewFailure.Code.READINESS, "Example readiness failed", e));
                      return;
                    }
                    try {
                      layout(420, 240);
                      timer.shutdownNow();
                      ready.complete(this);
                    } catch (Throwable error) {
                      failOnFx(classify(error));
                    }
                  }));
    } catch (Throwable e) {
      failOnFx(classify(e));
    } finally {
      Thread.currentThread().setContextClassLoader(previous);
    }
  }

  private static PreviewFailure failure(PreviewFailure.Code code, String text, Throwable e) {
    return new PreviewFailure(code, text, e);
  }

  private static PreviewFailure classify(Throwable e) {
    if (e instanceof PreviewFailure f) return f;
    for (Throwable t = e; t != null; t = t.getCause())
      if (t instanceof java.lang.reflect.InaccessibleObjectException
          || t instanceof IllegalAccessException
          || t instanceof IllegalAccessError)
        return failure(
            PreviewFailure.Code.MODULE_ACCESS,
            "Target module access denied; inspect declared exports/opens",
            e);
    return failure(PreviewFailure.Code.LOAD, "NeitzelLib View load failed", e);
  }

  private void layout(int width, int height) {
    view.getRoot().resize(width, height);
    view.getRoot().applyCss();
    for (int iteration = 0; iteration < 8; iteration++) {
      view.getRoot().layout();
      if (!view.getRoot().isNeedsLayout()) return;
    }
    throw new IllegalStateException("Target layout did not converge after 8 passes");
  }

  /** Raw, row-major, straight-alpha RGBA8 matching the wire contract. Must run on FX. */
  public byte[] render(int width, int height) {
    return renderNode("", width, height);
  }

  public byte[] renderNode(String nodeId, int width, int height) {
    return snapshotNode(nodeId, width, height, false).toCompletableFuture().join();
  }

  CompletionStage<byte[]> frame(String nodeId, int width, int height) {
    return snapshotNode(nodeId, width, height, true);
  }

  private CompletionStage<byte[]> snapshotNode(
      String nodeId, int width, int height, boolean waitForWeb) {
    fx();
    if (closed || !ready.isDone() || ready.isCompletedExceptionally())
      throw new IllegalStateException("Preview not ready");
    if (width < 1
        || height < 1
        || width > 8192
        || height > 8192
        || (long) width * height * 4 > 16 * 1024 * 1024)
      throw new IllegalArgumentException("Image exceeds protocol limits");
    var node = occurrences.resolve(view.getRoot(), nodeId);
    boolean web = waitForWeb && node != null && node.lookup("WebView") != null;
    if (web && !interactive.isShowing()) {
      beforeWebSnapshot =
          new WindowGeometry(
              interactive.getX(),
              interactive.getY(),
              interactive.getWidth(),
              interactive.getHeight(),
              interactive.getOpacity());
      double right =
          javafx.stage.Screen.getScreens().stream()
              .mapToDouble(s -> s.getBounds().getMaxX())
              .max()
              .orElse(0);
      interactive.setX(right + 1);
      interactive.setOpacity(0);
      interactive.show();
    }
    if (node == view.getRoot()) {
      if (web && beforeWebSnapshot != null) {
        interactive.setWidth(width + Math.max(0, interactive.getWidth() - scene.getWidth()));
        interactive.setHeight(height + Math.max(0, interactive.getHeight() - scene.getHeight()));
      }
      layout(width, height);
    }
    if (node == null) throw new IllegalArgumentException("Unknown rendered node: " + nodeId);
    boolean isolate = node != view.getRoot() && node.isResizable();
    boolean managed = node.isManaged();
    if (isolate && node.managedProperty().isBound())
      throw new IllegalStateException("Cannot isolate allocated size: managed property is bound");
    if (isolate) node.setManaged(false);
    try {
      if (node instanceof javafx.scene.layout.Region region) {
        region.resize(width, height);
        region.applyCss();
        region.layout();
      }
      var parameters = new SnapshotParameters();
      parameters.setFill(Color.TRANSPARENT);
      var bounds = node.getBoundsInParent();
      parameters.setViewport(new Rectangle2D(bounds.getMinX(), bounds.getMinY(), width, height));
      var image = new WritableImage(width, height);
      if (web) {
        var frame = webFrame(node, parameters, image);
        return frame.whenComplete(
            (ignored, error) -> {
              if (isolate) node.setManaged(managed);
            });
      }
      var bytes = pixels(node.snapshot(parameters, image));
      if (isolate) node.setManaged(managed);
      return CompletableFuture.completedFuture(bytes);
    } catch (Throwable error) {
      if (isolate) node.setManaged(managed);
      throw error;
    }
  }

  /**
   * WebKit updates its render queue on a stage pulse, before scene layout. Give it a pulse at the
   * new layout size before reading the next snapshot.
   */
  private CompletionStage<byte[]> webFrame(
      Node node, SnapshotParameters parameters, WritableImage image) {
    var result = new CompletableFuture<byte[]>();
    Scene owner = scene;
    owner.addPostLayoutPulseListener(
        new Runnable() {
          public void run() {
            owner.removePostLayoutPulseListener(this);
            Platform.runLater(
                () -> {
                  try {
                    if (closed) throw new CancellationException("Preview closed");
                    node.snapshot(
                        snapshot -> {
                          try {
                            result.complete(pixels(snapshot.getImage()));
                          } catch (Throwable error) {
                            result.completeExceptionally(error);
                          }
                          return null;
                        },
                        parameters,
                        image);
                  } catch (Throwable error) {
                    result.completeExceptionally(error);
                  }
                });
          }
        });
    Platform.requestNextPulse();
    return result;
  }

  private static byte[] pixels(javafx.scene.image.Image image) {
    int width = (int) image.getWidth(), height = (int) image.getHeight();
    byte[] bytes = new byte[width * height * 4];
    var pixels = image.getPixelReader();
    for (int y = 0; y < height; y++)
      for (int x = 0; x < width; x++) {
        int argb = pixels.getArgb(x, y), i = (y * width + x) * 4;
        bytes[i] = (byte) (argb >>> 16);
        bytes[i + 1] = (byte) (argb >>> 8);
        bytes[i + 2] = (byte) argb;
        bytes[i + 3] = (byte) (argb >>> 24);
      }
    return bytes;
  }

  public de.neitzel.fxdesigner.protocol.LayoutMetrics measure(String key, int width, int height) {
    fx();
    var node = occurrences.resolve(view.getRoot(), key);
    node.applyCss();
    double baseline = node.getBaselineOffset();
    if (baseline == Double.NEGATIVE_INFINITY) baseline = height;
    return new de.neitzel.fxdesigner.protocol.LayoutMetrics(
        occurrences.identify(node),
        Math.max(0, node.minWidth(height)),
        Math.max(0, node.prefWidth(height)),
        Math.max(0, node.maxWidth(height)),
        Math.max(0, node.minHeight(width)),
        Math.max(0, node.prefHeight(width)),
        Math.max(0, node.maxHeight(width)),
        Math.max(0, baseline),
        node.getContentBias() == null ? "NONE" : node.getContentBias().name());
  }

  public java.util.Map<String, String> occurrences() {
    fx();
    return occurrences.catalog(view.getRoot());
  }

  public void showInteractive(String title, Runnable onClosed) {
    fx();
    if (beforeWebSnapshot != null) {
      var previous = beforeWebSnapshot;
      beforeWebSnapshot = null;
      interactive.hide();
      interactive.setOpacity(previous.opacity());
      if (Double.isFinite(previous.width())) interactive.setWidth(previous.width());
      if (Double.isFinite(previous.height())) interactive.setHeight(previous.height());
      if (Double.isFinite(previous.x()) && Double.isFinite(previous.y())) {
        interactive.setX(previous.x());
        interactive.setY(previous.y());
      } else interactive.centerOnScreen();
    }
    interactive.setOnHidden(e -> onClosed.run());
    interactive.setTitle(title);
    interactive.show();
    interactive.toFront();
  }

  private static void fx() {
    if (!Platform.isFxApplicationThread())
      throw new IllegalStateException("Must run on target FX thread");
  }

  private void failOnFx(PreviewFailure failure) {
    if (!Platform.isFxApplicationThread()) {
      Platform.runLater(() -> failOnFx(failure));
      return;
    }
    if (closed || (failure.code() == PreviewFailure.Code.TIMEOUT && ready.isDone())) return;
    closeOnFx(failure);
    ready.completeExceptionally(failure);
  }

  private void closeOnFx(Throwable failure) {
    fx();
    if (closed) return;
    closed = true;
    timer.shutdownNow();
    try {
      try (var ownedSession = session) {
        models.close();
      }
      cleanup.complete(null);
    } catch (Throwable e) {
      if (failure != null) failure.addSuppressed(e);
      cleanup.completeExceptionally(
          failure(PreviewFailure.Code.CLEANUP, "Example cleanup failed", e));
    } finally {
      if (interactive != null) {
        interactive.setOnHidden(null);
        interactive.close();
        interactive = null;
      }
      session = null;
      view = null;
      scene = null;
    }
  }

  public void cancel() {
    failOnFx(failure(PreviewFailure.Code.CANCELLED, "Preview cancelled", null));
  }

  @Override
  public void close() {
    if (Platform.isFxApplicationThread()) {
      if (!ready.isDone()) cancel();
      else closeOnFx(null);
    } else Platform.runLater(this::close);
  }
}
