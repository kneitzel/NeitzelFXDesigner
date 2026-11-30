package qualification;

import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.concurrent.*;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.stage.*;
import javax.imageio.ImageIO;

/** Reads the visible rows and drives the real import controls in the worker's interactive stage. */
public final class ImportTargetProbe {

  /** Creates an instance of {@code ImportTargetProbe}. */
  public ImportTargetProbe() {}
  /**
   * Installs the observation hook before the instrumented application starts.
   *
   * @param directory filesystem directory used by this operation
   */
  public static void premain(String directory) {
    if (System.getProperty("sun.java.command", "")
        .startsWith("de.neitzel.fxdesigner.target.WorkerMain "))
      Thread.ofPlatform().daemon().start(() -> Probe.run(Path.of(directory)));
  }

  /** Observes  in the running IntelliJ host. */
  private static final class Probe {

    /** Creates an instance of {@code Probe}. */
    private Probe() {}
    /**
     * Executes the import scenario against the prepared fixture.
     *
     * @param directory filesystem directory used by this operation
     */
    static void run(Path directory) {
      try {
        while (true) {
          Thread.sleep(150);
          var task = new FutureTask<>(() -> inspect(directory));
          try {
            Platform.runLater(task);
          } catch (IllegalStateException booting) {
            continue;
          }
          if (task.get(15, TimeUnit.SECONDS)) return;
        }
      } catch (Throwable failure) {
        var trace = new java.io.StringWriter();
        failure.printStackTrace(new java.io.PrintWriter(trace));
        try {
          Files.writeString(directory.resolve("target-error.txt"), trace.toString());
        } catch (Exception ex) {
          ex.printStackTrace();
        }
      }
    }

    /**
     * Checks {@code Initial free name} and {@code Folder/name write-back}.
     *
     * @param directory filesystem directory used by this operation
     * @return whether the inspect condition holds
     * @throws Exception if the fixture cannot be prepared or executed
     */
    static boolean inspect(Path directory) throws Exception {
      var stage =
          Window.getWindows().stream()
              .filter(Stage.class::isInstance)
              .map(Stage.class::cast)
              .filter(
                  w ->
                      w.isShowing()
                          && w.getTitle() != null
                          && w.getTitle().startsWith("Neitzel preview"))
              .findFirst();
      if (stage.isEmpty()) return false;
      Node root = stage.get().getScene().getRoot();
      String attempt = Files.readString(directory.resolve("import-attempt"));
      String result;
      if (attempt.equals("import-grid")) {
        var cells =
            root.lookupAll("*").stream()
                .filter(Labeled.class::isInstance)
                .map(n -> ((Labeled) n).getText())
                .toList();
        if (!cells.contains("Musterrechnung.pdf") || !cells.contains("Lieferbrief.txt"))
          return false;
        result = "Visible rows: Musterrechnung.pdf, Lieferbrief.txt";
      } else {
        var form = root.lookup("#form");
        if (form == null) return false;
        var name = (TextField) form.lookup("#name");
        var folders = (ComboBox<?>) form.lookup("#folders");
        var free = (Button) form.lookup("#useFreeName");
        var target = (Label) form.lookup("#target");
        var status = (Label) form.lookup("#status");
        if (attempt.equals("import-free")) {
          check(
              target.getText().equals("Archivwurzel")
                  && name.getText().equals("Rechnung.md")
                  && !form.isDisabled(),
              "Initial free name");
          name.setText("Entwurf.md");
          folders.getSelectionModel().select(1);
          check(
              target.getText().equals("Belege")
                  && name.getText().equals("Entwurf.md")
                  && !free.isVisible()
                  && !free.isManaged(),
              "Folder/name write-back");
          folders.getSelectionModel().select(0);
          check(
              target.getText().equals("Archivwurzel") && name.getText().equals("Entwurf.md"),
              "Return to root");
          result = "Edited name Entwurf.md retained across Archivwurzel -> Belege -> Archivwurzel";
        } else if (attempt.equals("import-busy")) {
          check(
              form.isDisabled()
                  && name.isDisabled()
                  && status.getText().contains("Datei wird abgelegt"),
              "Busy draft must block input");
          result = "Accepted draft entered busy state and disabled the form";
        } else {
          check(
              attempt.equals("import-collision")
                  && name.getText().equals("Rechnung.md")
                  && target.getText().equals("Belege")
                  && free.isVisible()
                  && free.isManaged()
                  && status.getText().contains("Dateiname belegt. Vorschlag: Rechnung (2).md"),
              "Expected initial collision: "
                  + name.getText()
                  + " / "
                  + target.getText()
                  + " / "
                  + status.getText());
          picture(form, directory.resolve("import-collision.png"));
          free.fire();
          check(
              name.getText().equals("Rechnung (2).md")
                  && !free.isVisible()
                  && !free.isManaged()
                  && !status.getText().contains("belegt"),
              "Accept free name");
          picture(form, directory.resolve("import-accepted.png"));
          result =
              "Belege/Rechnung.md -> Rechnung (2).md; collision cleared, button invisible and"
                  + " unmanaged";
        }
      }
      Files.writeString(directory.resolve("result-" + attempt), result);
      return true;
    }

    /**
     * Fails the check when its condition is false.
     *
     * @param condition required condition
     * @param message message delivered to the caller
     */
    static void check(boolean condition, String message) {
      if (!condition) throw new AssertionError(message);
    }

    /**
     * Obtains the picture shown by the imported viewer fixture.
     *
     * @param node node being inspected or manipulated
     * @param file file read or updated by the operation
     * @throws Exception if the fixture cannot be prepared or executed
     */
    static void picture(Node node, Path file) throws Exception {
      node.getScene().getRoot().applyCss();
      node.getScene().getRoot().layout();
      var image = node.snapshot(null, null);
      int width = (int) image.getWidth(), height = (int) image.getHeight();
      var buffer = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
      int[] pixels = new int[width * height];
      image
          .getPixelReader()
          .getPixels(
              0,
              0,
              width,
              height,
              javafx.scene.image.PixelFormat.getIntArgbInstance(),
              pixels,
              0,
              width);
      buffer.setRGB(0, 0, width, height, pixels, 0, width);
      ImageIO.write(buffer, "png", file.toFile());
    }
  }
}
