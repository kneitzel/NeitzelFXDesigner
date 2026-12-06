package de.neitzel.fxdesigner.standalone;

import static de.neitzel.fxdesigner.standalone.KitWorkflowSmoke.fx;

import de.neitzel.fxdesigner.build.SnapshotStore;
import de.neitzel.fxdesigner.kit.DesignerPane;
import de.neitzel.fxdesigner.workflow.HostLaunch;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TitledPane;
import javafx.scene.control.TreeView;
import javafx.stage.Stage;
import org.w3c.dom.Element;

/** Edits an external Record column and verifies both snapshots in the real target JVM. */
public final class DesignerGridSmoke {
  /** Classpath resource that the host edits and captures in the application snapshot. */
  private static final String CATALOG_VIEW = "fixture/grid/Catalog.fxml";

  /** Keeps the executable test stateless. */
  private DesignerGridSmoke() {}

  /**
   * Builds, edits and saves the real H2 consumer through the shared Designer UI.
   *
   * @param args host settings and Catalog.fxml path
   * @throws Exception if the Designer cannot edit or preview the application
   */
  public static void main(String[] args) throws Exception {
    var startup = new CountDownLatch(1);
    Platform.startup(startup::countDown);
    if (!startup.await(15, TimeUnit.SECONDS)) throw new IllegalStateException("JavaFX startup timed out");
    Platform.setImplicitExit(false);
    var launch = HostLaunch.load(Path.of(args[0]));
    Path fxml = Path.of(args[1]).toRealPath();
    var snapshots = new SnapshotStore(
        launch.configuration().getParent().resolve(".neitzel-fx-designer/snapshots"));
    try (var host = new StandaloneHost(launch.runtimes(),
        location -> CompletableFuture.completedFuture(null), diagnostic -> System.out.println(diagnostic.message()))) {
      var pane = fx(() -> new DesignerPane(host.services(), launch, fxml));
      var stage = fx(() -> {
        var window = new Stage();
        window.setScene(new Scene(pane, 1300, 900));
        window.show();
        return window;
      });
      try {
        fx(pane::flush).toCompletableFuture().get(15, TimeUnit.SECONDS);
        click(pane, "Build and Refresh");
        await(() -> currentSnapshot(snapshots) != null, "original JVM build");
        String original = currentSnapshot(snapshots);
        await(() -> fx(() -> ((ComboBox<?>) pane.lookup("#preview-example")).getValue() != null),
            "discovered H2 preview");
        click(pane, "Interactive preview");
        await(() -> fx(() -> log(pane).contains("H2 DataGrid rendered: Fjord Lantern")), "original rendered cell");
        click(pane, "Stop preview");

        fx(() -> {
          editColumn(pane);
          return null;
        });
        fx(pane::flush).toCompletableFuture().get(15, TimeUnit.SECONDS);
        click(pane, "Save");
        await(() -> Files.readString(fxml).contains("attribute=\"department\""), "saved column attribute");

        click(pane, "Build and Refresh");
        await(() -> {
          String current = currentSnapshot(snapshots);
          return current != null && !original.equals(current);
        }, "new JVM build");
        try (var captured = snapshots.lease(currentSnapshot(snapshots))) {
          Path compiled = captured.runtime().stream().map(path -> path.resolve(CATALOG_VIEW))
              .filter(Files::isRegularFile).findFirst().orElseThrow();
          if (Files.mismatch(fxml, compiled) != -1) {
            throw new AssertionError("The new snapshot did not capture the saved edit");
          }
        }
        click(pane, "Interactive preview");
        await(() -> fx(() -> log(pane).contains("H2 DataGrid rendered: Lighting Department")), "edited rendered cell");
      } catch (Exception | AssertionError failure) {
        System.err.println(fx(() -> log(pane)));
        throw failure;
      } finally {
        fx(() -> {
          pane.close();
          stage.close();
          return null;
        });
      }
    } finally {
      Platform.exit();
    }
    System.out.println("PASS Designer saved H2 DataGrid edit and rendered both JVM snapshots");
  }

  /**
   * Reads the current build identity once to distinguish successful refreshes from stale output.
   *
   * @param snapshots snapshot store for the fixture's reactor
   * @return the available build identity, or null until a build succeeds
   * @throws java.io.IOException if the stored state cannot be read
   */
  private static String currentSnapshot(SnapshotStore snapshots) throws java.io.IOException {
    var state = snapshots.state("fixture");
    return state.outdated() ? null : state.lastSuccessful();
  }

  /**
   * Changes the column through the same controls used by Desktop and IntelliJ.
   *
   * @param pane displayed Designer pane
   */
  private static void editColumn(DesignerPane pane) {
    var bindings = pane.lookupAll(".titled-pane").stream()
        .filter(TitledPane.class::isInstance)
        .map(TitledPane.class::cast)
        .filter(candidate -> candidate.getText().equals("Bindings"))
        .findFirst().orElseThrow();
    bindings.setExpanded(true);
    var tabs = (TabPane) bindings.getContent();
    tabs.getSelectionModel().select(tabs.getTabs().stream()
        .filter(tab -> tab.getText().equals("DataGrid / Docking")).findFirst().orElseThrow());
    pane.applyCss();
    pane.layout();
    @SuppressWarnings("unchecked")
    var tree = (TreeView<Element>) pane.lookup("#declaration-tree");
    var grid = tree.getRoot().getChildren().getFirst();
    grid.setExpanded(true);
    tree.getSelectionModel().select(grid.getChildren().getFirst());
    @SuppressWarnings("unchecked")
    var property = (ComboBox<String>) pane.lookup("#declaration-property");
    property.setValue("attribute");
    var value = (ComboBox<?>) pane.lookup("#declaration-value");
    value.getEditor().setText("department");
    button(pane, "Apply setting").fire();
  }

  /**
   * Activates an editor or preview command on the JavaFX application thread.
   *
   * @param pane displayed Designer pane
   * @param label command label
   * @throws Exception if the control cannot be operated
   */
  private static void click(DesignerPane pane, String label) throws Exception {
    fx(() -> {
      button(pane, label).fire();
      return null;
    });
  }

  /**
   * Finds a command in the displayed editor.
   *
   * @param pane displayed Designer pane
   * @param label command label
   * @return matching button
   */
  private static Button button(DesignerPane pane, String label) {
    return pane.lookupAll(".button").stream().filter(Button.class::isInstance).map(Button.class::cast)
        .filter(button -> button.getText().equals(label)).findFirst().orElseThrow();
  }

  /**
   * Captures the output of the Designer and its child process for assertions and diagnostics.
   *
   * @param pane displayed Designer pane
   * @return text visible in the editor's text areas
   */
  private static String log(DesignerPane pane) {
    return pane.lookupAll(".text-area").stream().filter(TextArea.class::isInstance)
        .map(TextArea.class::cast).map(TextArea::getText).collect(java.util.stream.Collectors.joining("\n"));
  }

  /**
   * Waits for an asynchronous UI or build condition.
   *
   * @param condition observation used to check completion
   * @param description operation reported if the check times out
   * @throws Exception if the observation fails
   */
  private static void await(Callable<Boolean> condition, String description) throws Exception {
    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(45);
    while (System.nanoTime() < deadline) {
      if (condition.call()) return;
      Thread.sleep(100);
    }
    throw new AssertionError("Timed out waiting for " + description);
  }
}
