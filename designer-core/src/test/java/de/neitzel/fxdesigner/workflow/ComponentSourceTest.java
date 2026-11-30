package de.neitzel.fxdesigner.workflow;

import static org.junit.jupiter.api.Assertions.*;

import de.neitzel.fxdesigner.build.*;
import de.neitzel.fxdesigner.host.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Verifies component source behavior. */
class ComponentSourceTest {

  /** Creates the ComponentSourceTest fixture. */
  ComponentSourceTest() {}

  /** Root from which the search begins. */
  @TempDir Path root;

  /**
   * Verifies that jar source is read only persistent and unambiguous sources are preferred.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void jarSourceIsReadOnlyPersistentAndUnambiguousSourcesArePreferred() throws Exception {
    Path jar = root.resolve("components.jar");
    try (var zip = new java.util.zip.ZipOutputStream(Files.newOutputStream(jar))) {
      zip.putNextEntry(new java.util.zip.ZipEntry("example/Card.fxml"));
      zip.write("<VBox/>".getBytes());
      zip.closeEntry();
    }
    Path sources = Files.createDirectories(root.resolve("resources"));
    var store = new SnapshotStore(root.resolve(".neitzel-fx-designer/snapshots"));
    store.publish(
        "test",
        Map.of(),
        List.of(jar),
        Map.of(
            "sourceRoots",
            new com.fasterxml.jackson.databind.ObjectMapper()
                .writeValueAsString(List.of(sources.toString()))),
        () -> true);
    try (var scope = new SessionScope()) {
      var host =
          new HostServices(
              uri -> CompletableFuture.failedFuture(new UnsupportedOperationException()),
              (r, o) -> {
                throw new UnsupportedOperationException();
              },
              (n, r) -> CompletableFuture.failedFuture(new UnsupportedOperationException()),
              l -> CompletableFuture.completedFuture(null),
              d -> {},
              scope);
      try (var workflow =
          new DesignerWorkflow(
              host, root.resolve("neitzel-fx-designer.json"), "test", null, List.of(), s -> {})) {
        var result = workflow.componentSources("example.Card").toCompletableFuture().get();
        assertEquals(1, result.size());
        assertFalse(result.getFirst().editable());
        Path file = Path.of(result.getFirst().document());
        assertEquals("<VBox/>", Files.readString(file));
        assertFalse(Files.isWritable(file));
        assertTrue(result.getFirst().origin().contains("components.jar!/example/Card.fxml"));
        Path editable = sources.resolve("example/Card.fxml");
        Files.createDirectories(editable.getParent());
        Files.writeString(editable, "<VBox/>");
        assertEquals(
            editable.toRealPath().toUri(),
            workflow.componentSource("example.Card").toCompletableFuture().get());
      }
    }
  }
}
