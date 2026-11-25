package de.neitzel.fxdesigner.build;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SourceWatchTest {
  @Test
  void registeringBuildInputsNeverTraversesSnapshotContents(@TempDir Path project)
      throws Exception {
    assumeTrue(project.getFileSystem().supportedFileAttributeViews().contains("posix"));
    var snapshot = Files.createDirectories(project.resolve(".neitzel-fx-designer/snapshots"));
    Files.createFile(snapshot.resolve("state.tmp"));
    var permissions = Files.getPosixFilePermissions(snapshot);
    try {
      Files.setPosixFilePermissions(snapshot, PosixFilePermissions.fromString("---------"));
      assumeTrue(!Files.isReadable(snapshot));
      try (var watch = new SourceWatch(project)) {
        assertFalse(watch.changed());
      }
    } finally {
      Files.setPosixFilePermissions(snapshot, permissions);
    }
  }
}
