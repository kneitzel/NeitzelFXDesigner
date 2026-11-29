package de.neitzel.fxdesigner.workflow;

import de.neitzel.fxdesigner.build.SnapshotStore;
import de.neitzel.fxdesigner.contracts.DocumentSnapshot;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Private runtime copies, retaining their immutable snapshot lease until the worker exits. */
public final class DraftOverlay implements AutoCloseable {
  /** Ownership claim held until the captured runtime is released. */
  private final SnapshotStore.Lease lease;
  /** Filesystem directory used by this operation. */
  private final Path directory;
  /** Runtime used by the target application. */
  private final List<Path> runtime = new ArrayList<>();
  /** Maps edited source documents to resource names in the target runtime. */
  private final Map<java.net.URI, String> resourceNames = new HashMap<>();
  /** Document revisions represented by the inputs. */
  private final Map<String, Long> revisions = new TreeMap<>();

  /**
   * Initializes draft overlay with lease.
   *
   * @param lease ownership claim held until the captured runtime is released
   * @param drafts in-memory revisions to use in place of files on disk
   * @throws Exception if the supplied state cannot be initialized
   */
  public DraftOverlay(SnapshotStore.Lease lease, List<DocumentSnapshot> drafts) throws Exception {
    this.lease = lease;
    directory = Files.createTempDirectory("neitzel-preview-");
    try {
      if (drafts.size() > 128) throw new IOException("Too many draft overlays");
      var roots =
          new com.fasterxml.jackson.databind.ObjectMapper()
              .readValue(
                  lease.snapshot().details().getOrDefault("sourceRoots", "[]"), String[].class);
      var resources = new TreeMap<String, byte[]>();
      for (var draft : drafts) {
        Path file = Path.of(draft.document()).toAbsolutePath().normalize();
        if (!file.toString().endsWith(".fxml")) continue;
        var matches = new HashSet<String>();
        for (String root : roots) {
          Path base = Path.of(root);
          if (file.startsWith(base))
            matches.add(base.relativize(file).toString().replace(File.separatorChar, '/'));
        }
        if (matches.size() != 1)
          throw new IOException("FXML draft has no unambiguous captured source root: " + file);
        String name = matches.iterator().next();
        resourceNames.put(draft.document(), name);
        byte[] bytes = draft.text().getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if (bytes.length > 1024 * 1024) throw new IOException("FXML draft exceeds 1 MiB");
        if (resources.putIfAbsent(name, bytes) != null)
          throw new IOException("Ambiguous FXML resource: " + name);
        revisions.put(draft.document().toString(), draft.revision());
      }
      var found = new HashSet<String>();
      int i = 0;
      for (Path source : lease.runtime()) {
        boolean affected;
        if (Files.isDirectory(source))
          affected =
              resources.keySet().stream()
                  .anyMatch(name -> Files.isRegularFile(source.resolve(name)));
        else
          try (var jar = new ZipFile(source.toFile())) {
            affected = resources.keySet().stream().anyMatch(name -> jar.getEntry(name) != null);
          }
        if (!affected) {
          runtime.add(source);
          continue;
        }
        Path dest = directory.resolve(Integer.toString(i++)).resolve(source.getFileName());
        Files.createDirectories(dest.getParent());
        if (Files.isDirectory(source)) {
          try (var paths = Files.walk(source)) {
            for (Path p : paths.toList()) {
              Path target = dest.resolve(source.relativize(p));
              if (Files.isDirectory(p)) Files.createDirectories(target);
              else Files.copy(p, target);
            }
          }
          for (var e : resources.entrySet()) {
            Path file = dest.resolve(e.getKey());
            if (Files.isRegularFile(file)) {
              Files.write(file, e.getValue());
              found.add(e.getKey());
            }
          }
        } else {
          try (var in = new ZipFile(source.toFile());
              var out = new ZipOutputStream(Files.newOutputStream(dest))) {
            var entries = in.entries();
            while (entries.hasMoreElements()) {
              var entry = entries.nextElement();
              String name = entry.getName();
              if (!resources.isEmpty()
                  && name.startsWith("META-INF/")
                  && (name.endsWith(".SF") || name.endsWith(".RSA")))
                throw new IOException("Signed runtime JAR cannot be overlaid");
              out.putNextEntry(new ZipEntry(name));
              if (resources.containsKey(name)) {
                out.write(resources.get(name));
                found.add(name);
              } else
                try (var stream = in.getInputStream(entry)) {
                  stream.transferTo(out);
                }
              out.closeEntry();
            }
          }
        }
        runtime.add(dest);
      }
      if (!found.containsAll(resources.keySet()))
        throw new IOException("Draft resource absent from captured runtime");
    } catch (Exception e) {
      close();
      throw e;
    }
  }

  /**
   * Copies the worker tool artifacts into the overlay's private runtime.
   *
   * @param tools worker tool artifacts supplied to the target JVM
   * @return matching filesystem path entries for draft overlay
   * @throws Exception if a tool artifact cannot be copied into the private runtime
   */
  public List<Path> copyTools(List<Path> tools) throws Exception {
    var result = new ArrayList<Path>();
    int index = 0;
    for (Path source : tools) {
      Path target =
          directory
              .resolve("tools")
              .resolve(Integer.toString(index++))
              .resolve(source.getFileName());
      Files.createDirectories(target.getParent());
      byte[] before =
          java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(source));
      Files.copy(source, target);
      byte[] copied =
          java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(target));
      byte[] after =
          java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(source));
      if (!Arrays.equals(before, copied) || !Arrays.equals(before, after))
        throw new IOException("Target tooling changed during launch");
      result.add(target);
    }
    return List.copyOf(result);
  }

  /**
   * Maps an edited document to its resource name in the private runtime.
   *
   * @param document source document involved in the operation
   * @return resource name or location to resolve
   */
  public String resource(java.net.URI document) {
    return Objects.requireNonNull(resourceNames.get(document), "Document is not captured");
  }

  /**
   * Exposes the runtime entries assembled for the draft overlay.
   *
   * @return runtime used by the target application
   */
  public List<Path> runtime() {
    return List.copyOf(runtime);
  }

  /**
   * Identifies the source revisions represented by this overlay.
   *
   * @return document revisions represented by the inputs
   */
  public Map<String, Long> revisions() {
    return Map.copyOf(revisions);
  }

  /**
   * Identifies the build snapshot retained by this overlay.
   *
   * @return captured state used by this operation
   */
  public SnapshotStore.Snapshot snapshot() {
    return lease.snapshot();
  }

  /**
   * Releases resources owned by this instance.
   *
   * @throws IOException if reading or writing the required data fails
   */
  public void close() throws IOException {
    try {
      try (var paths = Files.walk(directory)) {
        for (Path p : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
      }
    } finally {
      lease.close();
    }
  }
}
