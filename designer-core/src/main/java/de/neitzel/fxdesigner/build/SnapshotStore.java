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
  /** JSON used by snapshot store. */
  private static final ObjectMapper JSON = new ObjectMapper();

  /**
   * Snapshot for snapshot store carrying ID, context and created.
   *
   * @param id identifier used to locate the requested entry
   * @param context designer configuration context
   * @param created time the snapshot was recorded
   * @param inputs input signatures captured for the selected build
   * @param files files included in the captured content
   * @param runtime runtime used by the target application
   * @param details additional metadata accompanying the result
   */
  public record Snapshot(
      String id,
      String context,
      String created,
      Map<String, String> inputs,
      Map<String, String> files,
      List<String> runtime,
      Map<String, String> details) {
    /**
     * Creates snapshot from ID, context and created.
     *
     * @param id identifier used to locate the requested entry
     * @param context designer configuration context
     * @param created time the snapshot was recorded
     * @param inputs input signatures captured for the selected build
     * @param files files included in the captured content
     * @param runtime runtime used by the target application
     * @param details additional metadata accompanying the result
     */
    public Snapshot {
      inputs = Map.copyOf(inputs);
      files = Map.copyOf(files);
      runtime = List.copyOf(runtime);
      details = Map.copyOf(details);
    }
  }

  /**
   * State for snapshot store carrying last successful, outdated and reason.
   *
   * @param lastSuccessful identity of the most recent successful build
   * @param outdated whether input changes have invalidated the last successful build
   * @param reason human-readable explanation of the outcome
   */
  public record State(String lastSuccessful, boolean outdated, String reason) {}

  /** Root from which the search begins. */
  private final Path root;

  /**
   * Initializes snapshot store with root.
   *
   * @param root root from which the search begins
   * @throws IOException if reading or writing the required data fails
   */
  public SnapshotStore(Path root) throws IOException {
    Files.createDirectories(root);
    this.root = root.toRealPath();
    Files.createDirectories(this.root.resolve("leases"));
  }

  /**
   * Action contract for snapshot store.
   *
   * @param <T> type of value produced or consumed
   */
  interface Action<T> {
    /**
     * Executes a transaction while the caller owns the store lock.
     *
     * @return active execution whose cancellation and completion are tracked
     * @throws IOException if reading or writing the required data fails
     */
    T run() throws IOException;
  }

  /**
   * Executes a store transaction under the shared file lock.
   *
   * @param <T> type of value produced or consumed
   * @param action operation to execute
   * @return value produced by the supplied operation
   * @throws IOException if reading or writing the required data fails
   */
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

  /**
   * Computes the storage key for a build context.
   *
   * @param context designer configuration context
   * @return lookup key
   */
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

  /**
   * Locates the on-disk last-successful pointer for a context.
   *
   * @param context designer configuration context
   * @return path to the context's persisted status
   */
  private Path stateFile(String context) {
    return root.resolve("context-" + key(context) + ".json");
  }

  /**
   * Loads the current last-successful pointer and its invalidation metadata.
   *
   * @param context designer configuration context
   * @return last successful build and its invalidation state
   * @throws IOException if reading or writing the required data fails
   */
  private State readState(String context) throws IOException {
    Path p = stateFile(context);
    return Files.exists(p)
        ? JSON.readValue(p.toFile(), State.class)
        : new State(null, true, "No successful build");
  }

  /**
   * Reads the persisted status of this context's last successful build.
   *
   * @param context designer configuration context
   * @return state associated with the current operation
   * @throws IOException if reading or writing the required data fails
   */
  public State state(String context) throws IOException {
    return locked(() -> readState(context));
  }

  /**
   * Replaces persisted state for the selected context.
   *
   * @param context designer configuration context
   * @param state state associated with the current operation
   * @throws IOException if reading or writing the required data fails
   */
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

  /**
   * Marks a context's last successful build as outdated while retaining the snapshot.
   *
   * @param context designer configuration context
   * @param reason human-readable explanation of the outcome
   * @throws IOException if reading or writing the required data fails
   */
  public void invalidate(String context, String reason) throws IOException {
    locked(
        () -> {
          var old = readState(context);
          writeState(context, new State(old.lastSuccessful(), true, reason));
          return null;
        });
  }

  /**
   * Publishes a finished private build and updates the last-successful pointer.
   *
   * @param context designer configuration context
   * @param inputs input signatures captured for the selected build
   * @param runtime runtime used by the target application
   * @param details additional metadata accompanying the result
   * @param valid predicate checked before accepting the result
   * @return snapshot produced by the snapshot store operation
   * @throws IOException if reading or writing the required data fails
   */
  public Snapshot publish(
      String context,
      Map<String, String> inputs,
      List<Path> runtime,
      Map<String, String> details,
      BooleanSupplier valid)
      throws IOException {
    return publish(context, inputs, runtime, details, valid, () -> false);
  }

  /**
   * Publishes a finished private build and updates the last-successful pointer.
   *
   * @param context designer configuration context
   * @param inputs input signatures captured for the selected build
   * @param runtime runtime used by the target application
   * @param details additional metadata accompanying the result
   * @param valid predicate checked before accepting the result
   * @param cancelled cancellation signal consulted while work is in progress
   * @return snapshot produced by the snapshot store operation
   * @throws IOException if reading or writing the required data fails
   */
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

  /**
   * Locates the private file tree that belongs to a stored snapshot.
   *
   * @param root root from which the search begins
   * @return root of the file or node hierarchy
   * @throws IOException if reading or writing the required data fails
   */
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

  /**
   * Validates the stored snapshot before it is used by a preview.
   *
   * @param valid predicate checked before accepting the result
   * @throws IOException if reading or writing the required data fails
   */
  private static void check(BooleanSupplier valid) throws IOException {
    if (!valid.getAsBoolean())
      throw new IOException("Build cancelled or inputs changed before publication");
  }

  /**
   * Copies a file into staging and verifies that its source did not change.
   *
   * @param source input source for the operation
   * @param dest path to dest
   * @param stage JavaFX top-level window
   * @param files files included in the captured content
   * @param sources inputs from which the stored files were captured
   * @param valid predicate checked before accepting the result
   * @throws IOException if reading or writing the required data fails
   */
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

  /** Lifetime claim preventing eviction of a runtime still in use. */
  public final class Lease implements AutoCloseable {

    /**
     * Keeps a snapshot in use until the lease is closed.
     *
     * @param snapshot runtime snapshot retained by the lease
     * @param ticket filesystem entry identifying the lease
     * @param channel open channel for the lease ticket
     * @param lock lock held on the ticket throughout the lease
     */
    private Lease(Snapshot snapshot, Path ticket, FileChannel channel, FileLock lock) {
      this.snapshot = snapshot;
      this.ticket = ticket;
      this.channel = channel;
      this.lock = lock;
    }

    /** Captured state used by this operation. */
    private final Snapshot snapshot;
    /** Identity used to reject a superseded asynchronous result. */
    private final Path ticket;
    /** File channel owned for the duration of the snapshot lease. */
    private final FileChannel channel;
    /** Lock protecting shared ownership or persistent state. */
    private final FileLock lock;

    /**
     * Returns captured state used by this operation.
     *
     * @return captured state used by this operation
     */
    public Snapshot snapshot() {
      return snapshot;
    }

    /**
     * Resolves the captured runtime files for a stored snapshot.
     *
     * @return runtime used by the target application
     */
    public List<Path> runtime() {
      return snapshot.runtime().stream().map(p -> root.resolve(snapshot.id()).resolve(p)).toList();
    }

    /**
     * Releases resources owned by this instance.
     *
     * @throws IOException if reading or writing the required data fails
     */
    public synchronized void close() throws IOException {
      if (!channel.isOpen()) return;
      lock.release();
      channel.close();
      Files.deleteIfExists(ticket);
    }
  }

  /**
   * Acquires a lifetime claim that prevents eviction while the snapshot is in use.
   *
   * @param id identifier used to locate the requested entry
   * @return ownership claim held until the captured runtime is released
   * @throws IOException if reading or writing the required data fails
   */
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
   * @return position or count calculated for snapshot store
   * @throws IOException if reading or writing the required data fails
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

  /**
   * Determines whether another owner still holds an eviction lease.
   *
   * @param id identifier used to locate the requested entry
   * @return whether the pinned condition holds
   * @throws IOException if reading or writing the required data fails
   */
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
