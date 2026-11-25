package de.neitzel.fxdesigner.build;

import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;

/** Detects transient changes and overflow in addition to pre/post hashes and file attributes. */
final class SourceWatch implements AutoCloseable {
  private final WatchService watch;
  private final Map<WatchKey, Path> keys = new HashMap<>();
  private final Path root;

  SourceWatch(Path root) throws IOException {
    this.root = root;
    watch = root.getFileSystem().newWatchService();
    try {
      Files.walkFileTree(
          root,
          new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs)
                throws IOException {
              if (!InputTree.included(root, root.relativize(dir)))
                return FileVisitResult.SKIP_SUBTREE;
              keys.put(
                  dir.register(
                      watch,
                      StandardWatchEventKinds.ENTRY_CREATE,
                      StandardWatchEventKinds.ENTRY_DELETE,
                      StandardWatchEventKinds.ENTRY_MODIFY),
                  dir);
              return FileVisitResult.CONTINUE;
            }
          });
    } catch (IOException | RuntimeException failure) {
      try {
        watch.close();
      } catch (IOException cleanup) {
        failure.addSuppressed(cleanup);
      }
      throw failure;
    }
  }

  boolean changed() {
    boolean changed = false;
    for (WatchKey key; (key = watch.poll()) != null; ) {
      Path dir = keys.get(key);
      for (var event : key.pollEvents()) {
        if (event.kind() == StandardWatchEventKinds.OVERFLOW
            || dir == null
            || InputTree.included(root, root.relativize(dir.resolve((Path) event.context()))))
          changed = true;
      }
      if (!key.reset()) changed = true;
    }
    return changed;
  }

  public void close() throws IOException {
    watch.close();
  }
}
