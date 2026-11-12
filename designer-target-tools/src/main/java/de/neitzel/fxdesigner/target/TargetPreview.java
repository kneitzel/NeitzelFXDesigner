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

/**
 * One preview session per target JVM: the library retains process-wide Model/ViewModel identities.
 */
public final class TargetPreview implements AutoCloseable {
  private static final AtomicBoolean CONSUMED = new AtomicBoolean();
  private PreviewSession<?, ?> session;
  private LoadedView view;
  private Scene scene;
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
      view = ViewLoader.load(resource, session.model(), context);
      scene = new Scene(view.getRoot(), 420, 240);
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
    view.getRoot().layout();
  }

  /** Raw, row-major, straight-alpha RGBA8 matching the wire contract. Must run on FX. */
  public byte[] render(int width, int height) {
    return renderNode("", width, height);
  }

  public byte[] renderNode(String nodeId, int width, int height) {
    fx();
    if (closed || !ready.isDone() || ready.isCompletedExceptionally())
      throw new IllegalStateException("Preview not ready");
    if (width < 1
        || height < 1
        || width > 8192
        || height > 8192
        || (long) width * height * 4 > 16 * 1024 * 1024)
      throw new IllegalArgumentException("Image exceeds protocol limits");
    layout(width, height);
    var node = nodeId.isEmpty() ? view.getRoot() : view.getRoot().lookup("#" + nodeId);
    if (node == null) throw new IllegalArgumentException("Unknown rendered node: " + nodeId);
    if (node instanceof javafx.scene.layout.Region region) {
      region.resize(width, height);
      region.applyCss();
      region.layout();
    }
    var parameters = new SnapshotParameters();
    parameters.setFill(Color.TRANSPARENT);
    var bounds = node.getBoundsInParent();
    parameters.setViewport(new Rectangle2D(bounds.getMinX(), bounds.getMinY(), width, height));
    var image = node.snapshot(parameters, new WritableImage(width, height));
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
      if (session != null) session.close();
      cleanup.complete(null);
    } catch (Throwable e) {
      if (failure != null) failure.addSuppressed(e);
      cleanup.completeExceptionally(
          failure(PreviewFailure.Code.CLEANUP, "Example cleanup failed", e));
    } finally {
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
