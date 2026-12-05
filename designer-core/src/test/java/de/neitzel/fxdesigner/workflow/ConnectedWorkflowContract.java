package de.neitzel.fxdesigner.workflow;

import de.neitzel.fxdesigner.build.*;
import de.neitzel.fxdesigner.contracts.*;
import de.neitzel.fxdesigner.host.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** Shared assertions for the interaction between a host document and the target worker. */
public final class ConnectedWorkflowContract {

  /** Creates the ConnectedWorkflowContract fixture. */
  public ConnectedWorkflowContract() {}

  /** Count or collection of completed verification steps. */
  private int checks;

  /**
   * Fails the check when its condition is false.
   *
   * @param value value supplied to the operation
   * @param message message delivered to the caller
   */
  private void check(boolean value, String message) {
    if (!value) throw new AssertionError(message);
    checks++;
  }

  /**
   * Waits for the observed condition within the test's deadline.
   *
   * @param <T> type of value produced or consumed
   * @param stage JavaFX top-level window
   * @return value produced by the supplied operation
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static <T> T await(CompletionStage<T> stage) throws Exception {
    return stage.toCompletableFuture().get(120, TimeUnit.SECONDS);
  }

  /**
   * Checks {@code Discovery from snapshot} and {@code Nested Model path discovery}.
   *
   * @param host adapter providing document, navigation and diagnostic services
   * @param root root from which the search begins
   * @param fixture path to fixture
   * @return active execution whose cancellation and completion are tracked
   * @throws Exception if the fixture cannot be prepared or executed
   */
  public int run(HostServices host, Path root, Path fixture) throws Exception {
    var tools =
        List.of(
            root.resolve("designer-target-tools/target/designer-target-tools-" + DesignerVersion.value() + ".jar"),
            root.resolve("designer-contracts/target/designer-contracts-" + DesignerVersion.value() + ".jar"),
            root.resolve("designer-preview-api/target/designer-preview-api-" + DesignerVersion.value() + ".jar"));
    var workflow =
        new DesignerWorkflow(
            host,
            fixture.resolve("neitzel-fx-designer.json"),
            "fixture",
            root.resolve("mvnw"),
            tools,
            System.out::println);
    var built = await(workflow.build(Map.of()).completion());
    check(built.status() == BuildRefresh.Status.READY, "Build failed: " + built.message());
    var examples = await(workflow.discover(false));
    check(examples.size() == 11, "Discovery from snapshot");
    Path file = fixture.resolve("app/src/main/resources/fixture/components/Person.fxml"),
        child = fixture.resolve("app/src/main/resources/fixture/components/Card.fxml");
    try (var doc = await(host.documents().open(file.toUri()));
        var component = await(host.documents().open(child.toUri()))) {
      var initial = await(doc.snapshot());
      var bindings = await(workflow.bindings(false, initial, "name", "both"));
      check(
          bindings.attributes().stream().anyMatch(a -> a.path().equals("home.street")),
          "Nested Model path discovery");
      check(
          bindings.targets().stream()
              .anyMatch(
                  t ->
                      t.control().equals("name")
                          && t.property().equals("text")
                          && t.status().equals("COMPATIBLE")),
          "Compatible binding target discovery");
      check(
          bindings.viewModel().equals("fixture.components.PersonViewModel"),
          "Custom ViewModel identity lost in transport");
      check(
          bindings.computed().stream().anyMatch(m -> m.method().equals("#greeting")),
          "Computed methods lost in transport");
      try (var badge =
          await(host.documents().open(file.resolveSibling("BadgeCard.fxml").toUri()))) {
        var metadata =
            await(
                workflow.bindingDetails(
                    false, await(badge.snapshot()), "badge", "view", "badge", "text"));
        check(
            metadata.controller().equals("fixture.components.BadgeCard"),
            "Captured resource did not select Component Controller");
        check(
            metadata.viewModel().equals("fixture.components.BadgeViewModel"),
            "Component ViewModel not selected");
        check(metadata.problems().isEmpty(), "Component metadata rejected: " + metadata.problems());
      }
      var complex = await(workflow.bindings(false, initial, "home", "both"));
      check(
          complex.targets().stream()
              .anyMatch(
                  t ->
                      t.control().equals("card")
                          && t.property().equals("model")
                          && t.type().equals("fixture.model.Address")
                          && t.status().equals("COMPATIBLE")),
          "Component Model metadata compatibility");
      var first = await(workflow.render(false, "standard", "card", 310, 220, List.of(initial)));
      check(first.rgba().length == 310 * 220 * 4, "Image frame");
      long firstPid = workflow.renderingPid();
      check(first.metrics().prefWidth() >= 0, "Target measurements missing");
      var batch =
          await(
              workflow.renderImages(
                  false,
                  "standard",
                  Map.of(
                      "card",
                      new DesignerWorkflow.Size(310, 220),
                      "second",
                      new DesignerWorkflow.Size(310, 220)),
                  List.of(initial)));
      check(
          batch.size() == 2
              && batch.stream().allMatch(image -> image.snapshot().equals(first.snapshot())),
          "Shared parent render batch");
      check(workflow.renderingPid() == firstPid, "Same snapshot restarted worker");
      check(
          first
              .metrics()
              .occurrence()
              .equals(
                  batch.stream()
                      .filter(i -> i.node().equals("card"))
                      .findFirst()
                      .orElseThrow()
                      .metrics()
                      .occurrence()),
          "Occurrence identity changed");
      var process = ProcessHandle.of(firstPid).orElseThrow();
      process.destroyForcibly();
      process.onExit().get(5, TimeUnit.SECONDS);
      var retried = await(workflow.render(false, "standard", "card", 310, 220, List.of(initial)));
      check(
          workflow.renderingPid() != firstPid && !retried.session().equals(first.session()),
          "Crash retry did not replace session");
      check(
          Path.of(await(workflow.componentSource("fixture.components.Card")))
              .equals(child.toRealPath()),
          "Component navigation source");

      var changed =
          await(
              doc.apply(
                  new EditBatch(
                      initial.revision(),
                      "Caption",
                      List.of(
                          new EditBatch.Replacement(
                              0,
                              initial.text().length(),
                              initial.text().replace("FXML caption", "Draft caption"))))));
      var second = await(workflow.render(false, "standard", "card", 310, 220, List.of(changed)));
      check(workflow.renderingPid() != firstPid, "Draft change reused worker");
      check(!Arrays.equals(first.rgba(), second.rgba()), "Parent draft not rendered");
      check(first.snapshot().equals(second.snapshot()), "FXML edit rebuilt Java");
      var childInitial = await(component.snapshot());
      var childDraft =
          await(
              component.apply(
                  new EditBatch(
                      childInitial.revision(),
                      "Component",
                      List.of(
                          new EditBatch.Replacement(
                              0,
                              childInitial.text().length(),
                              childInitial
                                  .text()
                                  .replace(
                                      "<TextField",
                                      "<TextField style=\"-fx-background-color: red;\""))))));
      var third =
          await(workflow.render(false, "standard", "card", 310, 220, List.of(changed, childDraft)));
      check(!Arrays.equals(second.rgba(), third.rgba()), "Component draft not rendered");
      var undo = await(doc.undo());
      check(undo.text().equals(initial.text()), "Native host undo");
      var redo = await(doc.redo());
      check(redo.text().equals(changed.text()), "Native host redo");
      var obsolete = workflow.render(false, "standard", "card", 310, 220, List.of(redo));
      var newer =
          await(
              doc.apply(
                  new EditBatch(
                      redo.revision(),
                      "Concurrent edit",
                      List.of(
                          new EditBatch.Replacement(
                              0,
                              redo.text().length(),
                              redo.text().replace("Draft caption", "Concurrent caption"))))));
      try {
        await(obsolete);
        throw new AssertionError("Obsolete render accepted");
      } catch (Exception expected) {
        checks++;
      }
      redo = await(doc.undo());
      var bad =
          await(
              doc.apply(
                  new EditBatch(
                      redo.revision(),
                      "Broken source",
                      List.of(
                          new EditBatch.Replacement(
                              0,
                              redo.text().length(),
                              redo.text()
                                  .replace("prefWidth=\"310\"", "prefWidth=\"invalid\""))))));
      try {
        await(workflow.render(false, "standard", "card", 310, 220, List.of(bad)));
        throw new AssertionError("Invalid draft accepted");
      } catch (ExecutionException expected) {
        check(
            expected.getCause().getMessage().contains("LOAD_FAILED"), "Missing target diagnostic");
      }
      check(await(doc.snapshot()).writable(), "Failure disabled source");
      await(doc.undo());
      var saved = await(doc.save(await(doc.snapshot()).revision()));
      var savedChild = await(component.save(childDraft.revision()));
      var savedRender =
          await(workflow.render(false, "standard", "card", 310, 220, List.of(saved, savedChild)));
      check(
          savedRender.snapshot().equals(first.snapshot()),
          "Saving overlaid FXML required Java rebuild");
      var store = new SnapshotStore(fixture.resolve(".neitzel-fx-designer/snapshots"));
      try (var lease = store.lease(built.snapshot())) {
        check(lease.snapshot().id().equals(built.snapshot()), "Overlay mutated snapshot");
      }
      var pending =
          workflow.render(
              false,
              "timeout",
              "card",
              310,
              220,
              List.of(await(doc.snapshot()), await(component.snapshot())));
      Thread.sleep(500);
      workflow.cancel();
      try {
        await(pending);
        throw new AssertionError("Cancellation accepted result");
      } catch (Exception expected) {
        checks++;
      }
    }
    Path full = fixture.resolve("app/src/main/resources/fixture/components/Full.fxml");
    try (var fullDoc = await(host.documents().open(full.toUri()))) {
      var fullDraft = await(fullDoc.snapshot());
      var instrumented =
          new DocumentSnapshot(
              fullDraft.document(),
              fullDraft.revision(),
              fullDraft
                  .text()
                  .replace(
                      "id=\"different-css-id\"",
                      "id=\"different-css-id\""
                          + " de.neitzel.fxdesigner.target.Occurrences.key=\"home\""),
              fullDraft.writable(),
              fullDraft.dirty());
      var fullDrafts = new ArrayList<>(await(host.documents().snapshots()));
      var fixtureRoot = fixture.toRealPath();
      fullDrafts.removeIf(d -> !Path.of(d.document()).startsWith(fixtureRoot));
      fullDrafts.removeIf(d -> d.document().equals(fullDraft.document()));
      fullDrafts.add(instrumented);
      var frames =
          await(
              workflow.renderImages(
                  false,
                  "full",
                  Map.of(
                      "home",
                      new DesignerWorkflow.Size(220, 180),
                      "visits",
                      new DesignerWorkflow.Size(420, 240),
                      "table",
                      new DesignerWorkflow.Size(420, 250)),
                  fullDrafts));
      check(frames.size() == 3, "Nested/repeated/Table host render");
      long pid = workflow.renderingPid();
      var resized = await(workflow.render(false, "full", "home", 110, 180, fullDrafts));
      check(workflow.renderingPid() == pid, "Sizing replaced parent Model graph");
      check(
          resized.metrics().prefHeight()
              >= frames.stream()
                  .filter(f -> f.node().equals("home"))
                  .findFirst()
                  .orElseThrow()
                  .metrics()
                  .prefHeight(),
          "Host wrapping measurement");
      check(
          await(fullDoc.snapshot()).text().equals(fullDraft.text()),
          "Derived identity leaked into source");
    }
    workflow.close();
    return checks;
  }
}
