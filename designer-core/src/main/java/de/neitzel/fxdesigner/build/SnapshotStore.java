package de.neitzel.fxdesigner.build;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.*;
import java.nio.channels.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.function.BooleanSupplier;

/**
 * Atomic private copies with persistent last-successful state and cross-process eviction leases.
 */
public final class SnapshotStore {
  private static final ObjectMapper JSON = new ObjectMapper();

  public record Snapshot(
      String id,
      String context,
      String created,
      Map<String, String> inputs,
      Map<String, String> files,
      List<String> runtime,
      Map<String, String> details) {
    public Snapshot {
      inputs = Map.copyOf(inputs);
      files = Map.copyOf(files);
      runtime = List.copyOf(runtime);
      details = Map.copyOf(details);
    }
  }

  public record State(String lastSuccessful, boolean outdated, String reason) {}

  private final Path root;

  public SnapshotStore(Path root) throws IOException {
    Files.createDirectories(root);
    this.root = root.toRealPath();
    Files.createDirectories(this.root.resolve("leases"));
  }

  interface Action<T> {
    T run() throws IOException;
  }

  private <T> T locked(Action<T> action) throws IOException {
    synchronized (root.toString().intern()) {
      try (var channel =
              FileChannel.open(
                  root.resolve("store.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
          var lock = channel.lock()) {
        return action.run();
      }
    }
  }

  private static String key(String context) {
    try {
      return HexFormat.of()
          .formatHex(
              java.security.MessageDigest.getInstance("SHA-256")
                  .digest(context.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    } catch (Exception e) {
      throw new AssertionError(e);
    }
  }

  private Path stateFile(String context) {
    return root.resolve("context-" + key(context) + ".json");
  }

  private State readState(String context) throws IOException {
    Path p = stateFile(context);
    return Files.exists(p)
        ? JSON.readValue(p.toFile(), State.class)
        : new State(null, true, "No successful build");
  }

  public State state(String context) throws IOException {
    return locked(() -> readState(context));
  }

  private void writeState(String context, State state) throws IOException {
    Path temp = Files.createTempFile(root, "state-", ".tmp");
    try {
      JSON.writeValue(temp.toFile(), state);
      Files.move(
          temp,
          stateFile(context),
          StandardCopyOption.ATOMIC_MOVE,
          StandardCopyOption.REPLACE_EXISTING);
    } finally {
      Files.deleteIfExists(temp);
    }
  }

  public void invalidate(String context, String reason) throws IOException {
    locked(
        () -> {
          var old = readState(context);
          writeState(context, new State(old.lastSuccessful(), true, reason));
          return null;
        });
  }

  public Snapshot publish(
      String context,
      Map<String, String> inputs,
      List<Path> runtime,
      Map<String, String> details,
      BooleanSupplier valid)
      throws IOException {
    return publish(context, inputs, runtime, details, valid, () -> false);
  }

  public Snapshot publish(
      String context,
      Map<String, String> inputs,
      List<Path> runtime,
      Map<String, String> details,
      BooleanSupplier valid,
      BooleanSupplier cancelled)
      throws IOException {
    return locked(
        () -> {
          String id = UUID.randomUUID().toString();
          Path staging = root.resolve(".staging-" + id);
          Files.createDirectory(staging);
          boolean moved = false;
          try {
            var files = new TreeMap<String, String>();
            var paths = new ArrayList<String>();
            var sourceHashes = new LinkedHashMap<Path, String>();
            var trees = new LinkedHashMap<Path, Map<String, String>>();
            check(valid);
            for (int i = 0; i < runtime.size(); i++) {
              check(() -> !cancelled.getAsBoolean());
              Path source = runtime.get(i).toRealPath();
              String relative =
                  "runtime/"
                      + i
                      + "/"
                      + (Files.isDirectory(source) ? "classes" : source.getFileName().toString());
              Path dest = staging.resolve(relative);
              paths.add(relative);
              if (Files.isDirectory(source)) {
                trees.put(source, tree(source));
                Files.createDirectories(dest);
                try (var tree = Files.walk(source)) {
                  for (Path p : tree.toList()) {
                    if (Files.isSymbolicLink(p)) throw new IOException("Symlink in runtime output");
                    if (Files.isRegularFile(p))
                      copy(
                          p,
                          dest.resolve(source.relativize(p)),
                          staging,
                          files,
                          sourceHashes,
                          () -> !cancelled.getAsBoolean());
                  }
                }
              } else
                copy(source, dest, staging, files, sourceHashes, () -> !cancelled.getAsBoolean());
            }
            // Recheck every source after all copies: a source changed early in capture invalidates
            // the whole set.
            for (var e : sourceHashes.entrySet()) {
              check(() -> !cancelled.getAsBoolean());
              if (!InputTree.hash(e.getKey()).equals(e.getValue()))
                throw new IOException("Runtime output/dependency changed during capture");
            }
            for (var entry : trees.entrySet())
              if (!entry.getValue().equals(tree(entry.getKey())))
                throw new IOException("Runtime tree changed during capture");
            var snapshot =
                new Snapshot(id, context, Instant.now().toString(), inputs, files, paths, details);
            JSON.writeValue(staging.resolve("manifest.json").toFile(), snapshot);
            check(valid);
            Files.move(staging, root.resolve(id), StandardCopyOption.ATOMIC_MOVE);
            moved = true;
            check(valid);
            writeState(context, new State(id, false, "Build succeeded"));
            return snapshot;
          } finally {
            if (!moved) InputTree.delete(staging);
          }
        });
  }

  private static Map<String, String> tree(Path root) throws IOException {
    var map = new TreeMap<String, String>();
    try (var paths = Files.walk(root)) {
      for (Path p : paths.toList()) {
        if (Files.isSymbolicLink(p)) throw new IOException("Symlink in runtime tree");
        if (Files.isRegularFile(p)) {
          var attrs = Files.readAttributes(p, java.nio.file.attribute.BasicFileAttributes.class);
          map.put(
              root.relativize(p).toString(),
              InputTree.hash(p)
                  + ":"
                  + attrs.size()
                  + ":"
                  + attrs.lastModifiedTime()
                  + ":"
                  + attrs.fileKey());
        }
      }
    }
    return map;
  }

  private static void check(BooleanSupplier valid) throws IOException {
    if (!valid.getAsBoolean())
      throw new IOException("Build cancelled or inputs changed before publication");
  }

  private static void copy(
      Path source,
      Path dest,
      Path stage,
      Map<String, String> files,
      Map<Path, String> sources,
      BooleanSupplier valid)
      throws IOException {
    check(valid);
    String before = InputTree.hash(source);
    Files.createDirectories(dest.getParent());
    Files.copy(source, dest);
    String copied = InputTree.hash(dest);
    if (!before.equals(copied) || !before.equals(InputTree.hash(source)))
      throw new IOException("Runtime file changed while copying");
    files.put(stage.relativize(dest).toString(), copied);
    sources.put(source, before);
  }

  public final class Lease implements AutoCloseable {
    private final Snapshot snapshot;
    private final Path ticket;
    private final FileChannel channel;
    private final FileLock lock;

    private Lease(Snapshot snapshot, Path ticket, FileChannel channel, FileLock lock) {
      this.snapshot = snapshot;
      this.ticket = ticket;
      this.channel = channel;
      this.lock = lock;
    }

    public Snapshot snapshot() {
      return snapshot;
    }

    public List<Path> runtime() {
      return snapshot.runtime().stream().map(p -> root.resolve(snapshot.id()).resolve(p)).toList();
    }

    public synchronized void close() throws IOException {
      if (!channel.isOpen()) return;
      lock.release();
      channel.close();
      Files.deleteIfExists(ticket);
    }
  }

  public Lease lease(String id) throws IOException {
    return locked(
        () -> {
          if (id == null || !id.matches("[0-9a-f-]{36}"))
            throw new IOException("Invalid snapshot identity");
          Path directory = root.resolve(id);
          var snapshot =
              JSON.readValue(directory.resolve("manifest.json").toFile(), Snapshot.class);
          if (!id.equals(snapshot.id())) throw new IOException("Manifest identity mismatch");
          for (var e : snapshot.files().entrySet()) {
            Path file = directory.resolve(e.getKey()).normalize();
            if (!file.startsWith(directory)
                || !file.toRealPath().startsWith(directory)
                || !InputTree.hash(file).equals(e.getValue()))
              throw new IOException("Snapshot integrity failure");
          }
          var actual = new TreeMap<String, String>();
          try (var paths = Files.walk(directory.resolve("runtime"))) {
            for (Path p : paths.toList()) {
              if (Files.isSymbolicLink(p)) throw new IOException("Symlink in published snapshot");
              if (Files.isRegularFile(p))
                actual.put(directory.relativize(p).toString(), InputTree.hash(p));
            }
          }
          if (!actual.equals(snapshot.files())) throw new IOException("Snapshot file set changed");
          for (String p : snapshot.runtime())
            if (!directory.resolve(p).normalize().startsWith(directory)
                || !Files.exists(directory.resolve(p)))
              throw new IOException("Invalid snapshot runtime path");
          Path ticket = Files.createTempFile(root.resolve("leases"), id + "-", ".lock");
          var channel = FileChannel.open(ticket, StandardOpenOption.WRITE);
          try {
            return new Lease(snapshot, ticket, channel, channel.lock());
          } catch (Exception e) {
            channel.close();
            Files.deleteIfExists(ticket);
            throw e;
          }
        });
  }

  /**
   * Removes unpinned snapshots except retained last-successful builds; cleans abandoned staging.
   */
  public int evict() throws IOException {
    return locked(
        () -> {
          var retained = new HashSet<String>();
          try (var paths = Files.list(root)) {
            for (Path p :
                paths
                    .filter(
                        p ->
                            p.getFileName().toString().startsWith("context-")
                                && p.toString().endsWith(".json"))
                    .toList()) {
              var state = JSON.readValue(p.toFile(), State.class);
              if (state.lastSuccessful() != null) retained.add(state.lastSuccessful());
            }
          }
          int removed = 0;
          try (var paths = Files.list(root)) {
            for (Path p : paths.filter(Files::isDirectory).toList()) {
              String id = p.getFileName().toString();
              if (id.startsWith(".staging-")) {
                InputTree.delete(p);
                continue;
              }
              if (!id.matches("[0-9a-f-]{36}") || retained.contains(id) || pinned(id)) continue;
              InputTree.delete(p);
              removed++;
            }
          }
          return removed;
        });
  }

  private boolean pinned(String id) throws IOException {
    boolean pinned = false;
    try (var tickets = Files.list(root.resolve("leases"))) {
      for (Path ticket :
          tickets.filter(p -> p.getFileName().toString().startsWith(id + "-")).toList()) {
        try (var c = FileChannel.open(ticket, StandardOpenOption.WRITE)) {
          try (var lock = c.tryLock()) {
            if (lock == null) {
              pinned = true;
              continue;
            }
          } catch (OverlappingFileLockException e) {
            pinned = true;
            continue;
          }
        }
        Files.deleteIfExists(ticket);
      }
    }
    return pinned;
  }
}
