package de.neitzel.fxdesigner.workflow;

import static de.neitzel.fxdesigner.protocol.WireProtocol.*;

import de.neitzel.fxdesigner.config.DesignerConfiguration;
import de.neitzel.fxdesigner.protocol.*;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/**
 * One target process, authenticated socket and reserved owner pipe. All blocking calls run off UI.
 */
public final class PreviewWorker implements AutoCloseable {
  private final DraftOverlay overlay;
  private Process process;
  private Socket socket;
  private ServerSocket server;
  private ProtocolSession protocol;
  private volatile boolean closed;

  public PreviewWorker(DraftOverlay overlay) {
    this.overlay = overlay;
  }

  public synchronized boolean healthy() {
    return !closed && (process == null || process.isAlive());
  }

  public synchronized long pid() {
    return process == null ? -1 : process.pid();
  }

  public synchronized CompletionStage<Process> exited() {
    if (process == null)
      return CompletableFuture.failedFuture(new IllegalStateException("Worker not started"));
    return process.onExit();
  }

  public String resource(java.net.URI document) {
    return overlay.resource(document);
  }

  public DesignerConfiguration.Context context() throws Exception {
    return new com.fasterxml.jackson.databind.ObjectMapper()
        .readValue(
            overlay.snapshot().details().get("contextSpec"), DesignerConfiguration.Context.class);
  }

  private boolean started;

  /** Called only by the serialized session executor; close remains independently callable. */
  public void ensureStarted(List<Path> tools, Consumer<String> log) throws Exception {
    if (!started) {
      start(tools, log);
      started = true;
    }
    if (closed || !process.isAlive())
      throw new IOException("Target worker exited; Retry starts a fresh session");
  }

  public void start(List<Path> tools, Consumer<String> log) throws Exception {
    var snapshot = overlay.snapshot();
    var config = context();
    var command = new ArrayList<String>();
    command.add(Path.of(snapshot.details().get("targetJavaHome"), "bin", "java").toString());
    ArrayList<Path> paths;
    synchronized (this) {
      if (closed) throw new CancellationException();
      paths = new ArrayList<>(overlay.copyTools(tools));
    }
    paths.addAll(overlay.runtime());
    boolean modular = config.launchMode().equals("module-path");
    if (modular) {
      var modules = new LinkedHashMap<String, Path>();
      for (Path path : paths) {
        var refs = java.lang.module.ModuleFinder.of(path).findAll();
        if (refs.size() != 1) throw new IOException("Not a single module: " + path);
        String name = refs.iterator().next().descriptor().name();
        modules.putIfAbsent(name, path);
      }
      if (!modules.containsKey(config.modulePath().entryModule()))
        throw new IOException("Configured entry module absent from snapshot");
      command.addAll(
          List.of("--module-path", join(modules.values()), "--add-modules", "ALL-MODULE-PATH"));
      for (String value : config.modulePath().addReads())
        command.addAll(List.of("--add-reads", value));
      for (String value : config.modulePath().addOpens())
        command.addAll(List.of("--add-opens", value));
      command.addAll(
          List.of("-m", "de.neitzel.fxdesigner.target/de.neitzel.fxdesigner.target.WorkerMain"));
    } else command.addAll(List.of("-cp", join(paths), "de.neitzel.fxdesigner.target.WorkerMain"));
    String id = UUID.randomUUID().toString(), token = ProtocolSession.newToken();
    synchronized (this) {
      if (closed) throw new CancellationException();
      server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
      server.setSoTimeout(15000);
      command.add(Integer.toString(server.getLocalPort()));
      command.add(id);
      command.add(Integer.toString(config.preview().readinessTimeoutSeconds()));
      process = new ProcessBuilder(command).start();
      protocol =
          new ProtocolSession(
              id,
              process.pid(),
              token,
              Set.of("discover-v1", "render-rgba-v1", "layout-v1", "interactive-v1", "bindings-v5"),
              config.requiredCapabilities());
    }
    drain(process.getInputStream(), log);
    drain(process.getErrorStream(), log);
    var owner = new DataOutputStream(process.getOutputStream());
    owner.writeUTF(token);
    owner.flush();
    Socket connection = server.accept();
    synchronized (this) {
      if (closed) {
        connection.close();
        throw new CancellationException();
      }
      socket = connection;
    }
    socket.setSoTimeout(15000);
    var hello = FrameCodec.read(socket.getInputStream());
    if (!(hello instanceof Hello h)) throw new IOException("Worker did not send HELLO");
    protocol.authenticate(socket.getInetAddress(), h);
    FrameCodec.write(socket.getOutputStream(), protocol.welcome());
    socket.getOutputStream().flush();
    server.close();
  }

  private static String join(Collection<Path> paths) {
    return String.join(File.pathSeparator, paths.stream().map(Path::toString).toList());
  }

  private static void drain(InputStream input, Consumer<String> log) {
    Thread.ofVirtual()
        .start(
            () -> {
              try (var reader = new BufferedReader(new InputStreamReader(input))) {
                char[] chunk = new char[2048];
                int n;
                while ((n = reader.read(chunk)) >= 0) log.accept(new String(chunk, 0, n));
              } catch (IOException ignored) {
              }
            });
  }

  public Packet request(
      Operation operation,
      Map<String, Long> revisions,
      int width,
      int height,
      byte[] payload,
      Duration timeout)
      throws Exception {
    if (closed) throw new CancellationException();
    var snapshot = overlay.snapshot();
    var packet =
        protocol.request(
            operation,
            snapshot.context(),
            snapshot.id(),
            revisions,
            width,
            height,
            payload,
            Instant.now(),
            timeout);
    socket.setSoTimeout(Math.toIntExact(timeout.toMillis()));
    FrameCodec.write(socket.getOutputStream(), packet);
    socket.getOutputStream().flush();
    var response = FrameCodec.read(socket.getInputStream());
    if (!(response instanceof Packet result) || !protocol.accept(result, Instant.now()))
      throw new IOException("Stale or unrelated worker response");
    if (result.kind() == Kind.ERROR)
      throw new IOException(new String(result.payload(), java.nio.charset.StandardCharsets.UTF_8));
    return result;
  }

  @Override
  public void close() {
    Process child;
    synchronized (this) {
      if (closed) return;
      closed = true;
      child = process;
      try {
        if (server != null) server.close();
      } catch (IOException ignored) {
      }
      try {
        if (socket != null) socket.close();
      } catch (IOException ignored) {
      }
      if (protocol != null) protocol.close();
    }
    if (child != null) {
      try {
        child.getOutputStream().close();
        if (!child.waitFor(2, TimeUnit.SECONDS)) {
          child.descendants().forEach(ProcessHandle::destroyForcibly);
          child.destroyForcibly();
          child.waitFor(3, TimeUnit.SECONDS);
        }
      } catch (Exception e) {
        child.destroyForcibly();
      }
    }
    if (child != null && child.isAlive()) child.onExit().thenRun(this::releaseOverlay);
    else releaseOverlay();
  }

  private void releaseOverlay() {
    try {
      overlay.close();
    } catch (IOException ignored) {
    }
  }
}
