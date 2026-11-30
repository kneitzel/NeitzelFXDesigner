package qualification;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import javafx.application.Platform;
import javafx.beans.value.ObservableValue;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.stage.Window;

/**
 * Measures the real Archiver controls in the interactive worker launched by the registered editor.
 */
public final class GridDockTargetProbe {

  /** Creates an instance of {@code GridDockTargetProbe}. */
  public GridDockTargetProbe() {}
  /**
   * Installs the observation hook before the instrumented application starts.
   *
   * @param dir working directory
   */
  public static void premain(String dir) {
    if (!System.getProperty("sun.java.command", "")
        .startsWith("de.neitzel.fxdesigner.target.WorkerMain ")) return;
    Thread.ofPlatform().daemon().start(() -> Probe.observe(Path.of(dir)));
  }

  /** Observes  in the running IntelliJ host. */
  private static final class Probe {

    /** Creates an instance of {@code Probe}. */
    private Probe() {}
    /**
     * Waits for the target and collects evidence from its live controls.
     *
     * @param dir working directory
     */
    private static void observe(Path dir) {
      try {
        while (true) {
          Thread.sleep(200);
          var check = new FutureTask<>(() -> inspect(dir));
          try {
            Platform.runLater(check);
          } catch (IllegalStateException starting) {
            continue;
          }
          if (check.get(10, TimeUnit.SECONDS)) return;
        }
      } catch (Throwable e) {
        try {
          Files.writeString(dir.resolve("target-error.txt"), e + " " + e.getCause());
        } catch (Exception ignored) {
          e.printStackTrace();
        }
      }
    }

    /**
     * Inspects the running fixture and records the observed state.
     *
     * @param dir working directory
     * @return whether the inspect condition holds
     * @throws Exception if the fixture cannot be prepared or executed
     */
    private static boolean inspect(Path dir) throws Exception {
      var windows = Window.getWindows().stream().filter(Window::isShowing).toList();
      if (windows.isEmpty() || !Files.exists(dir.resolve("attempt"))) return false;
      var root = windows.getFirst().getScene().getRoot();
      String attempt = Files.readString(dir.resolve("attempt"));
      if (attempt.equals("folder")) {
        var grid = root.lookup("#grid");
        if (grid == null) return false;
        var grouping = (ChoiceBox<?>) root.lookup("#grouping");
        if (!"Nach Ordner".equals(String.valueOf(grouping.getValue())))
          throw new AssertionError("Wrong grouping choice: " + grouping.getValue());
        var type = grid.getClass();
        var cols = (List<?>) type.getMethod("getColumns").invoke(grid);
        var first = cols.getFirst();
        if (!"Archivdatei".equals(first.getClass().getMethod("getHeader").invoke(first)))
          throw new AssertionError("Unexpected first column");
        var texts =
            root.lookupAll("*").stream()
                .filter(Labeled.class::isInstance)
                .map(n -> ((Labeled) n).getText())
                .filter(Objects::nonNull)
                .toList();
        for (String expected : List.of("Archivdatei", "Musterrechnung.pdf", "Lieferbrief.txt"))
          if (!texts.contains(expected))
            throw new AssertionError("Missing " + expected + " in " + texts);
        type.getMethod("select", Object.class).invoke(grid, "Musterrechnung.pdf");
        Object key =
            ((ObservableValue<?>) type.getMethod("selectedKeyProperty").invoke(grid)).getValue();
        Object row =
            ((ObservableValue<?>) type.getMethod("selectedElementProperty").invoke(grid))
                .getValue();
        if (!"Musterrechnung.pdf".equals(key)
            || !key.equals(row.getClass().getMethod("path").invoke(row)))
          throw new AssertionError("Unstable selection " + key);
        Files.writeString(
            dir.resolve("result-folder"),
            "Archivdatei · Musterrechnung.pdf · Lieferbrief.txt · selectedKey=" + key);
      } else {
        Node doc = null, details = null;
        for (var n : root.lookupAll(".label"))
          if (n instanceof Label label) {
            if ("Dokument im Beispielarchiv".equals(label.getText())) doc = n;
            if ("Belegnummer RE-2026-042".equals(label.getText())) details = n;
          }
        if (doc == null || details == null)
          throw new AssertionError("Missing visible example content");
        if (attempt.equals("bottom")) {
          var pane = root.lookup("#dockPane");
          var layout = pane.getClass().getMethod("getInitialLayout").invoke(pane);
          var center = layout.getClass().getMethod("getCenter").invoke(layout);
          var bottom = layout.getClass().getMethod("getBottom").invoke(layout);
          if (!"VERTICAL"
                  .equals(center.getClass().getMethod("getOrientation").invoke(center).toString())
              || !"beleg".equals(bottom.getClass().getMethod("getDestinationId").invoke(bottom)))
            throw new AssertionError("Target did not load the edited split and destination");
        }
        var a = doc.localToScene(doc.getBoundsInLocal());
        var b = details.localToScene(details.getBoundsInLocal());
        if (attempt.equals("right") ? b.getMinX() <= a.getMaxX() : b.getMinY() <= a.getMaxY())
          throw new AssertionError("Wrong " + attempt + " arrangement: " + a + " / " + b);
        Files.writeString(
            dir.resolve("result-" + attempt),
            "Dokument ("
                + (int) a.getMinX()
                + ","
                + (int) a.getMinY()
                + "), Belegnummer ("
                + (int) b.getMinX()
                + ","
                + (int) b.getMinY()
                + ")");
      }
      return true;
    }
  }
}
