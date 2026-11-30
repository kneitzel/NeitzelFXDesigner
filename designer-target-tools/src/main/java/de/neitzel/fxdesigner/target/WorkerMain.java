package de.neitzel.fxdesigner.target;

import static de.neitzel.fxdesigner.protocol.WireProtocol.*;

import de.neitzel.fxdesigner.protocol.*;
import java.io.*;
import java.net.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import javafx.application.Platform;

/** Target-only entry point. Stdin is the reserved owner channel, never application input. */
public final class WorkerMain {

  /** Creates an instance of {@code WorkerMain}. */
  public WorkerMain() {}

  /** Application preview configuration or session associated with the request. */
  private static volatile TargetPreview preview;
  /** Whether FX applies. */
  private static volatile boolean fx;
  /** Scope owning resources until the session closes. */
  private static final Object lifecycle = new Object();
  /** Stopping used by worker main. */
  private static final java.util.concurrent.atomic.AtomicBoolean stopping =
      new java.util.concurrent.atomic.AtomicBoolean();

  /**
   * Writes a protocol packet to the host connection.
   *
   * @param socket connection carrying worker protocol frames
   * @param message message delivered to the caller
   * @throws IOException if reading or writing the required data fails
   */
  private static synchronized void send(Socket socket, Message message) throws IOException {
    FrameCodec.write(socket.getOutputStream(), message);
    socket.getOutputStream().flush();
  }

  /** Shuts down the worker process and its retained preview resources. */
  private static void terminate() {
    try {
      ProcessHandle.current().descendants().forEach(ProcessHandle::destroyForcibly);
    } finally {
      Runtime.getRuntime().halt(0);
    }
  }

  /** Stops worker processing and releases resources before exit. */
  private static void stop() {
    if (!stopping.compareAndSet(false, true)) return;
    // Independent of FX responsiveness and of arbitrary application cleanup callbacks.
    Thread.ofPlatform()
        .daemon()
        .name("designer-shutdown-deadline")
        .start(
            () -> {
              try {
                Thread.sleep(1500);
              } catch (InterruptedException ignored) {
              }
              terminate();
            });
    TargetPreview owned;
    synchronized (lifecycle) {
      owned = preview;
    }
    if (!fx) {
      terminate();
      return;
    }
    Platform.runLater(
        () -> {
          try {
            if (owned != null) owned.close();
          } finally {
            // Do not call Platform.exit(): macOS can deliver an activation callback after
            // Glass detaches its Java thread. Keep Glass attached until this owned JVM exits.
            terminate();
          }
        });
  }

  /**
   * Starts the target worker, authenticates to the host and dispatches preview requests.
   *
   * @param args arguments passed by the launcher
   * @throws Exception if the worker cannot connect or negotiate its session with the host
   */
  public static void main(String[] args) throws Exception {
    var owner = new DataInputStream(System.in);
    String token = owner.readUTF();
    System.setIn(InputStream.nullInputStream());
    Thread.ofPlatform()
        .daemon()
        .name("designer-owner-lifetime")
        .start(
            () -> {
              try {
                while (owner.read() != -1) {}
              } catch (IOException ignored) {
              }
              stop();
            });
    try (var socket = new Socket(InetAddress.getLoopbackAddress(), Integer.parseInt(args[0]))) {
      socket.setSoTimeout(15000);
      String session = args[1];
      send(
          socket,
          new Hello(
              session,
              ProcessHandle.current().pid(),
              token,
              new Version(1, 0),
              new Version(1, 0),
              new Version(1, 0),
              Set.of("discover-v1", "render-rgba-v1", "layout-v1", "interactive-v1", "bindings-v5"),
              Set.of()));
      var welcome = FrameCodec.read(socket.getInputStream());
      if (!(welcome instanceof Welcome w) || !session.equals(w.session()) || w.wire().major() != 1)
        throw new IOException("Invalid welcome");
      socket.setSoTimeout(0);
      boolean rendered = false;
      String activeExample = null;
      Identity captured = null;
      while (true) {
        var message = FrameCodec.read(socket.getInputStream());
        if (!(message instanceof Packet p) || !p.identity().session().equals(session))
          throw new IOException("Invalid request");
        if (p.kind() == Kind.CANCEL) {
          stop();
          return;
        }
        if (p.kind() != Kind.REQUEST || !w.operations().contains(p.operation()))
          throw new IOException("Unnegotiated operation");
        try {
          var loader = WorkerMain.class.getClassLoader();
          if (p.operation() == Operation.BINDINGS) {
            var input = PreviewMessages.decode(p.payload());
            if (!input
                .keySet()
                .equals(Set.of("fxml", "path", "direction", "control", "property", "resource")))
              throw new IOException("Invalid binding discovery input");
            var metadata =
                BindingDiscovery.inspect(
                    input.get("fxml"),
                    input.get("path"),
                    input.get("direction"),
                    input.get("control"),
                    input.get("property"),
                    input.get("resource"),
                    loader);
            send(
                socket,
                new Packet(
                    Kind.RESULT,
                    p.operation(),
                    p.identity(),
                    PreviewMessages.encode(metadata.encode())));
          } else if (p.operation() == Operation.DISCOVER) {
            if (p.payload().length != 0) throw new IOException("Discovery payload must be empty");
            var entries = ExampleCatalog.discover(loader);
            var data = new TreeMap<String, String>();
            data.put("format", "1");
            data.put("count", Integer.toString(entries.size()));
            for (int i = 0; i < entries.size(); i++) {
              var d = entries.get(i);
              String prefix = "example." + i + ".";
              data.put(prefix + "id", d.id());
              data.put(prefix + "label", d.label());
              data.put(prefix + "modelType", d.modelType());
              data.put(prefix + "providerClass", d.providerClass());
              data.put(prefix + "viewResource", d.viewResource());
              data.put(prefix + "componentPackage", d.componentPackage());
            }
            send(
                socket,
                new Packet(Kind.RESULT, p.operation(), p.identity(), PreviewMessages.encode(data)));
          } else {

            var data = PreviewMessages.decode(p.payload());
            if (!data.keySet().equals(Set.of("example", "node")))
              throw new IOException("Invalid render metadata");
            if (rendered && !data.get("example").equals(activeExample))
              throw new IOException("Example changed; start a fresh worker");
            if (captured != null
                && (!captured.context().equals(p.identity().context())
                    || !captured.snapshot().equals(p.identity().snapshot())
                    || !captured.revisions().equals(p.identity().revisions())))
              throw new IOException("Snapshot inputs changed; start a fresh worker");
            if (!rendered) {
              captured = p.identity();
              rendered = true;
              activeExample = data.get("example");
              var descriptor =
                  ExampleCatalog.discover(loader).stream()
                      .filter(d -> d.id().equals(data.get("example")))
                      .findFirst()
                      .orElseThrow();
              var started = new CountDownLatch(1);
              Platform.startup(
                  () -> {
                    Platform.setImplicitExit(false);
                    started.countDown();
                  });
              fx = true;
              if (!started.await(10, TimeUnit.SECONDS)) throw new IOException("FX startup timeout");
              synchronized (lifecycle) {
                if (stopping.get()) return;
                preview =
                    TargetPreview.open(
                        descriptor,
                        loader,
                        Duration.ofSeconds(args.length > 2 ? Integer.parseInt(args[2]) : 20));
              }
            }
            preview
                .ready()
                .whenComplete(
                    (ready, error) -> {
                      if (stopping.get()) return;
                      if (error != null) {
                        error(socket, p, error);
                        return;
                      }
                      Platform.runLater(
                          () -> {
                            if (stopping.get()) return;
                            try {
                              var result =
                                  p.operation() == Operation.RENDER
                                      ? ready.frame(
                                          data.get("node"),
                                          p.identity().width(),
                                          p.identity().height())
                                      : java.util.concurrent.CompletableFuture.completedFuture(
                                          response(ready, p, data));
                              result.whenComplete(
                                  (payload, failure) -> {
                                    if (stopping.get()) return;
                                    if (failure != null) {
                                      error(socket, p, failure);
                                      return;
                                    }
                                    try {
                                      send(
                                          socket,
                                          new Packet(
                                              Kind.RESULT, p.operation(), p.identity(), payload));
                                    } catch (IOException e) {
                                      error(socket, p, e);
                                    }
                                  });
                            } catch (Throwable e) {
                              error(socket, p, e);
                            }
                          });
                    });
          }
        } catch (Throwable e) {
          error(socket, p, e);
        }
      }
    } catch (EOFException ignored) {
    } finally {
      stop();
    }
  }

  /**
   * Constructs the reply packet for a successful worker operation.
   *
   * @param ready readiness state or notification to observe
   * @param p instance of {@code Packet} used for response
   * @param data content delivered to the current operation
   * @return reply to the pending operation
   * @throws Exception if the requested target operation fails or the reply cannot be encoded
   */
  private static byte[] response(TargetPreview ready, Packet p, Map<String, String> data)
      throws Exception {
    return switch (p.operation()) {
      case MEASURE ->
          PreviewMessages.encode(
              ready
                  .measure(data.get("node"), p.identity().width(), p.identity().height())
                  .encode());
      case OCCURRENCES -> PreviewMessages.encode(ready.occurrences());
      case INTERACTIVE -> {
        ready.showInteractive(
            "Neitzel preview — "
                + data.get("example")
                + " — "
                + p.identity().snapshot()
                + " — drafts "
                + p.identity().revisions(),
            WorkerMain::stop);
        yield PreviewMessages.encode(Map.of("status", "running"));
      }
      default -> throw new IOException("Unsupported operation");
    };
  }

  /**
   * Constructs a protocol error correlated with the incoming request.
   *
   * @param socket connection carrying worker protocol frames
   * @param p instance of {@code Packet} used for error
   * @param error cause or diagnostic describing the failure
   */
  private static void error(Socket socket, Packet p, Throwable error) {
    try {
      var description = new StringBuilder();
      var visited =
          java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Throwable, Boolean>());
      for (Throwable cause = error;
          cause != null && visited.add(cause) && visited.size() <= 8;
          cause = cause.getCause()) {
        if (!description.isEmpty()) description.append("\nCaused by: ");
        description
            .append(
                cause instanceof PreviewFailure failure
                    ? failure.code()
                    : cause.getClass().getSimpleName())
            .append(": ")
            .append(cause.getMessage());
      }
      String detail = description.toString();
      if (detail.length() > 8000) detail = detail.substring(0, 8000);
      send(
          socket,
          new Packet(
              Kind.ERROR,
              p.operation(),
              p.identity(),
              ("LOAD_FAILED\n" + detail).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    } catch (IOException ignored) {
      stop();
    }
  }
}
