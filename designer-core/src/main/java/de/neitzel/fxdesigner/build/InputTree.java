package de.neitzel.fxdesigner.build;

import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.security.*;
import java.util.*;

/** Conservative reactor input closure, excluding mutable build/cache and editor metadata. */
final class InputTree {

  /** Creates an instance of {@code InputTree}. */
  InputTree() {}

  /** Ignored retained for input tree. */
  private static final Set<String> IGNORED =
      Set.of(".git", ".idea", ".gradle", ".neitzel-fx-designer");

  /**
   * Tests whether a path belongs to the captured build input closure.
   *
   * @param root root from which the search begins
   * @param relative path to relative
   * @return whether the included condition holds
   */
  static boolean included(Path root, Path relative) {
    Path parent = root;
    for (Path part : relative) {
      String name = part.toString();
      if (IGNORED.contains(name)
          || (name.equals("target") && Files.isRegularFile(parent.resolve("pom.xml"))))
        return false;
      parent = parent.resolve(part);
    }
    return true;
  }

  /**
   * Computes a content digest for an input file.
   *
   * @param file file read or updated by the operation
   * @return content digest used to detect changes
   * @throws IOException if reading or writing the required data fails
   */
  static String hash(Path file) throws IOException {
    try {
      var digest = MessageDigest.getInstance("SHA-256");
      try (var in = Files.newInputStream(file)) {
        byte[] b = new byte[65536];
        for (int n; (n = in.read(b)) != -1; ) digest.update(b, 0, n);
      }
      return HexFormat.of().formatHex(digest.digest());
    } catch (NoSuchAlgorithmException e) {
      throw new AssertionError(e);
    }
  }

  /**
   * Records the identity and contents needed to detect a changed build input.
   *
   * @param file file read or updated by the operation
   * @return signature used to compare the captured and current inputs
   * @throws IOException if reading or writing the required data fails
   */
  static String signature(Path file) throws IOException {
    var a = Files.readAttributes(file, BasicFileAttributes.class);
    return hash(file) + ":" + a.size() + ":" + a.lastModifiedTime() + ":" + a.fileKey();
  }

  /**
   * Walks eligible source inputs while excluding generated and private build directories.
   *
   * @param root root from which the search begins
   * @return entries indexed for input tree lookup
   * @throws IOException if reading or writing the required data fails
   */
  static Map<String, String> scan(Path root) throws IOException {
    var files = new TreeMap<String, String>();
    Files.walkFileTree(
        root,
        new SimpleFileVisitor<>() {
          public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes a)
              throws IOException {
            return !included(root, root.relativize(dir))
                ? FileVisitResult.SKIP_SUBTREE
                : FileVisitResult.CONTINUE;
          }

          public FileVisitResult visitFile(Path file, BasicFileAttributes a) throws IOException {
            Path r = root.relativize(file);
            if (!included(root, r)) return FileVisitResult.CONTINUE;
            if (!a.isRegularFile() || a.isSymbolicLink())
              throw new IOException("Unsupported non-regular build input: " + r);
            var before =
                Files.readAttributes(file, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            String hash = hash(file);
            var after =
                Files.readAttributes(file, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            if (!before.lastModifiedTime().equals(after.lastModifiedTime())
                || before.size() != after.size()
                || !Objects.equals(before.fileKey(), after.fileKey()))
              throw new IOException("Input changed while reading: " + r);
            files.put(
                r.toString(),
                hash + ":" + after.size() + ":" + after.lastModifiedTime() + ":" + after.fileKey());
            return FileVisitResult.CONTINUE;
          }
        });
    return Map.copyOf(files);
  }

  /**
   * Copies eligible inputs into the build's private source tree.
   *
   * @param root root from which the search begins
   * @param destination location receiving the moved or copied content
   * @param inputs input signatures captured for the selected build
   * @throws IOException if reading or writing the required data fails
   */
  static void copy(Path root, Path destination, Map<String, String> inputs) throws IOException {
    for (String name : inputs.keySet()) {
      Path source = root.resolve(name), target = destination.resolve(name);
      Files.createDirectories(target.getParent());
      Files.copy(source, target, StandardCopyOption.COPY_ATTRIBUTES);
      if (!hash(target).equals(inputs.get(name).substring(0, 64)))
        throw new IOException("Source changed during copy: " + name);
    }
  }

  /**
   * Removes an isolated input tree after its owner finishes.
   *
   * @param root root from which the search begins
   * @throws IOException if reading or writing the required data fails
   */
  static void delete(Path root) throws IOException {
    if (!Files.exists(root)) return;
    try (var paths = Files.walk(root)) {
      for (Path p : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(p);
    }
  }
}
