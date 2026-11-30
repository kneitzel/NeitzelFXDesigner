package qualification;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.stage.Window;

/**
 * Test-only agent. Exercise the actual scene when the plugin opens its interactive target window.
 */
public final class ArchiveTargetProbe {

  /** Creates an instance of {@code ArchiveTargetProbe}. */
  public ArchiveTargetProbe() {}
  /**
   * Installs the observation hook before the instrumented application starts.
   *
   * @param directory filesystem directory used by this operation
   */
  public static void premain(String directory) {
    if (System.getProperty("sun.java.command", "")
        .startsWith("de.neitzel.fxdesigner.target.WorkerMain ")) {
      Thread.ofPlatform()
          .daemon()
          .name("archiver-preview-probe")
          .start(() -> Probe.observe(Path.of(directory)));
    }
  }

  /** Observes  in the running IntelliJ host. */
  private static class Probe {

    /** Creates an instance of {@code Probe}. */
    private Probe() {}
    /**
     * Waits for the target and collects evidence from its live controls.
     *
     * @param directory filesystem directory used by this operation
     */
    static void observe(Path directory) {
      try {
        while (true) {
          Thread.sleep(150);
          var check = new FutureTask<>(() -> inspect(directory));
          try {
            Platform.runLater(check);
          } catch (IllegalStateException toolkitStarting) {
            continue;
          }
          if (check.get(10, TimeUnit.SECONDS)) return;
        }
      } catch (Throwable error) {
        try {
          Files.writeString(directory.resolve("target-error.txt"), error.toString());
        } catch (java.io.IOException writeError) {
          error.printStackTrace();
        }
      }
    }

    /**
     * Exercises the archive scenario and checks its observable results.
     *
     * @param state state associated with the current operation
     * @param expected expected value for the check
     * @param commands available named actions in the target scene
     * @param trash control opening the archive's trash view
     * @param evidence observations written by the verification probe
     */
    static void verify(
        String state,
        String expected,
        Map<String, MenuItem> commands,
        Button trash,
        StringBuilder evidence) {
      var active = new TreeSet<String>();
      commands.forEach(
          (name, item) -> {
            if (!item.isDisable()) active.add(name);
          });
      if (!trash.isDisabled()) active.add("trash");
      if (commands.size() != 21 || !active.equals(Set.of(expected.trim().split(" +"))))
        throw new AssertionError(state + " expected [" + expected + "] actual " + active);
      evidence.append(state).append(" · enabled ").append(active).append("\n");
    }

    /**
     * Inspects the running fixture and records the observed state.
     *
     * @param directory filesystem directory used by this operation
     * @return whether the inspect condition holds
     * @throws Exception if the fixture cannot be prepared or executed
     */
    static boolean inspect(Path directory) throws Exception {
      var stage =
          Window.getWindows().stream()
              .filter(
                  w ->
                      w.isShowing()
                          && w.getOpacity() > 0
                          && w instanceof javafx.stage.Stage s
                          && Objects.toString(s.getTitle(), "").startsWith("Neitzel preview"))
              .filter(w -> w.getScene().lookup("#trash-button") instanceof Button)
              .findFirst();
      if (stage.isEmpty()) return false;
      var root = stage.get().getScene().getRoot();
      var status = (Label) root.lookup("#status");
      var trash = (Button) root.lookup("#trash-button");
      var menu = ((MenuBar) root.lookup(".menu-bar")).getMenus().getFirst();
      var menuCommands =
          ((MenuBar) root.lookup(".menu-bar"))
              .getMenus().stream()
                  .flatMap(group -> group.getItems().stream())
                  .filter(item -> !(item instanceof Menu))
                  .filter(item -> item.getOnAction() != null)
                  .count();
      if (menuCommands != 21 || trash.getOnAction() == null)
        throw new AssertionError(
            "Expected 21 menu commands and the trash button, got " + menuCommands);
      var open =
          menu.getItems().stream()
              .filter(m -> "Archiv öffnen …".equals(m.getText()))
              .findFirst()
              .orElseThrow();
      if (!trash.isDisabled() || !status.getText().equals("Vorschau · Bereit"))
        throw new AssertionError("Expected a fresh, closed example");
      trash.fire();
      if (!status.getText().equals("Vorschau · Bereit"))
        throw new AssertionError("Disabled command ran");
      if (root.lookup("#dockPane").lookupAll(".label").stream()
          .noneMatch(n -> n instanceof Label l && l.getText().equals("Dokument im Beispielarchiv")))
        return false;
      var commands = new LinkedHashMap<String, MenuItem>();
      for (var group : ((MenuBar) root.lookup(".menu-bar")).getMenus()) {
        for (var item : group.getItems()) {
          if (!(item instanceof Menu) && item.getOnAction() != null)
            commands.put(item == open ? "open" : item.getId(), item);
        }
      }
      var evidence = new StringBuilder();
      String idle = "open openReadOnly overview preferences";
      String ready = idle + " closeArchive refresh rebuild trash find slideshow";
      String write = " importFile singleFile naming pending manageMail";
      String readEntry = " showFile showPlace openFile";
      String editEntry = " tags move duplicate";
      verify("closed", idle, commands, trash, evidence);
      open.fire();
      String afterOpen = status.getText();
      if (trash.isDisabled() || !afterOpen.endsWith(" · 1")) throw new AssertionError(afterOpen);
      trash.fire();
      String afterTrash = status.getText();
      if (!afterTrash.equals("Vorschau · Beispielpapierkorb geöffnet · 2"))
        throw new AssertionError(afterTrash);
      var dialog =
          Window.getWindows().stream()
              .filter(w -> w.isShowing() && w.getScene().lookup("#archive-trash") != null)
              .findFirst()
              .orElseThrow();
      var content = dialog.getScene().getRoot();
      var items = (TableView<?>) content.lookup("#trash-items");
      String summary = ((Label) content.lookup("#summary")).getText();
      boolean writable = afterOpen.equals("Vorschau · Beispielarchiv geöffnet · 1");
      if (items.getItems().size() != 2
          || !summary.contains("3 Dateien")
          || ((Button) content.lookup("#trash-delete")).isDisabled() == writable)
        throw new AssertionError(summary);
      ((Button) ((DialogPane) content).lookupButton(ButtonType.CLOSE)).fire();
      if (dialog.isShowing()) throw new AssertionError("Trash dialog did not close");
      evidence.append(summary).append("\n");
      var folders = (TreeView<?>) root.lookup("#folders");
      var entries = (ChoiceBox<?>) root.lookup("#example-entry");
      var phase = (ChoiceBox<?>) root.lookup("#example-activity");
      String mode = writable ? "writable" : "read-only";
      String opened = writable ? ready + write : ready;
      verify(mode, opened, commands, trash, evidence);
      folders.getSelectionModel().select(0);
      entries.getSelectionModel().select(0);
      String selected = opened + " rules" + readEntry + (writable ? editEntry : "");
      verify(mode + ", invoice selected", selected, commands, trash, evidence);
      entries.getSelectionModel().select(1);
      verify("server-bound mail", selected.replace(" move", ""), commands, trash, evidence);
      entries.getSelectionModel().select(0);
      phase.getSelectionModel().select(1);
      verify("initial scan", "slideshow" + readEntry, commands, trash, evidence);
      phase.getSelectionModel().select(2);
      verify("background scan", "find slideshow" + readEntry, commands, trash, evidence);
      phase.getSelectionModel().select(3);
      verify("busy", "find", commands, trash, evidence);
      commands.get("importFile").fire();
      if (!status.getText().equals(afterTrash)) throw new AssertionError("Blocked import executed");
      phase.getSelectionModel().select(4);
      verify("foreground read", selected.replace(" closeArchive", ""), commands, trash, evidence);
      phase.getSelectionModel().select(0);
      entries.getSelectionModel().clearSelection();
      folders.getSelectionModel().clearSelection();
      verify("selection cleared", opened, commands, trash, evidence);
      commands.get("closeArchive").fire();
      verify("archive closed", idle, commands, trash, evidence);
      String closedStatus = status.getText();
      trash.fire();
      if (!status.getText().equals(closedStatus) || folders.getRoot() != null)
        throw new AssertionError(closedStatus);
      commands.get("openReadOnly").fire();
      verify("read-only reopened", ready, commands, trash, evidence);
      String run = Files.readString(directory.resolve("attempt")).trim();
      var image = root.snapshot(null, null);
      int width = (int) image.getWidth(), height = (int) image.getHeight();
      int[] argb = new int[width * height];
      image
          .getPixelReader()
          .getPixels(
              0,
              0,
              width,
              height,
              javafx.scene.image.PixelFormat.getIntArgbInstance(),
              argb,
              0,
              width);
      var screenshot =
          new java.awt.image.BufferedImage(
              width, height, java.awt.image.BufferedImage.TYPE_INT_ARGB);
      screenshot.setRGB(0, 0, width, height, argb, 0, width);
      javax.imageio.ImageIO.write(
          screenshot, "png", directory.resolve("preview-" + run + ".png").toFile());
      Files.writeString(
          directory.resolve("result-" + run),
          afterOpen + "\n" + afterTrash + "\n" + evidence + ProcessHandle.current().pid());
      return true;
    }
  }
}
