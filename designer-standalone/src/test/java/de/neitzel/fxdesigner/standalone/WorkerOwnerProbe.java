package de.neitzel.fxdesigner.standalone;

import de.neitzel.fxdesigner.build.*;
import de.neitzel.fxdesigner.workflow.*;
import java.nio.file.*;
import java.util.*;

/** Separate owner JVM for an actual abrupt-owner-death regression. */
public final class WorkerOwnerProbe {

  /** Creates the WorkerOwnerProbe fixture. */
  public WorkerOwnerProbe() {}

  /**
   * Runs the worker owner probe integration scenario.
   *
   * @param args arguments passed by the launcher
   * @throws Exception if the fixture cannot be prepared or executed
   */
  public static void main(String[] args) throws Exception {
    Path root = Path.of(args[0]), fixture = Path.of(args[1]), pid = Path.of(args[2]);
    var store = new SnapshotStore(fixture.resolve(".neitzel-fx-designer/snapshots"));
    try (var worker =
        new PreviewWorker(
            new DraftOverlay(store.lease(store.state("fixture").lastSuccessful()), List.of()))) {
      worker.start(
          List.of(
              root.resolve("designer-target-tools/target/designer-target-tools-" + DesignerVersion.value() + ".jar"),
              root.resolve("designer-contracts/target/designer-contracts-" + DesignerVersion.value() + ".jar"),
              root.resolve("designer-preview-api/target/designer-preview-api-" + DesignerVersion.value() + ".jar")),
          s -> {});
      Files.writeString(pid, Long.toString(worker.pid()));
      Thread.sleep(60000);
    }
  }
}
