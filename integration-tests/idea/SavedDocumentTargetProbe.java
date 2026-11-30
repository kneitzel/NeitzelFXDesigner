package qualification;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.stage.*;
import org.w3c.dom.Document;

/** Observes the target JVM launched by the IDE. No application or WebKit classes enter the IDE. */
public final class SavedDocumentTargetProbe {

  /** Creates an instance of {@code SavedDocumentTargetProbe}. */
  public SavedDocumentTargetProbe() {}
  /**
   * Installs the observation hook before the instrumented application starts.
   *
   * @param directory filesystem directory used by this operation
   */
  public static void premain(String directory) {
    if (System.getProperty("sun.java.command", "")
        .startsWith("de.neitzel.fxdesigner.target.WorkerMain "))
      Thread.ofPlatform().daemon().start(() -> new Probe().run(Path.of(directory)));
  }

  /** Observes  in the running IntelliJ host. */
  private static final class Probe {

    /** Creates an instance of {@code Probe}. */
    private Probe() {}
    /** Observations written by the verification probe. */
    private Path evidence;
    /** Root from which the search begins. */
    private Parent root;
    /** Viewer control whose rendered state is inspected. */
    /** Engine used by probe. */
    private Object viewer, engine;
    /** Text field used to edit fixed. */
    /** Text field used to edit dynamic. */
    private TextField fixed, dynamic;

    /**
     * Runs the supplied operation on the JavaFX application thread.
     *
     * @param <T> type of value produced or consumed
     * @param action operation to execute on the required thread
     * @return value produced by the supplied operation
     * @throws Exception if the fixture cannot be prepared or executed
     */
    private <T> T fx(Callable<T> action) throws Exception {
      var task = new FutureTask<>(action);
      Platform.runLater(task);
      return task.get(10, TimeUnit.SECONDS);
    }

    /**
     * Waits for the observed condition within the test's deadline.
     *
     * @param check condition evaluated until it succeeds or times out
     * @throws Exception if the fixture cannot be prepared or executed
     */
    private void await(Callable<Boolean> check) throws Exception {
      long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
      while (System.nanoTime() < end) {
        if (fx(check)) return;
        Thread.sleep(80);
      }
      throw new AssertionError("Timed out waiting for " + check);
    }

    /**
     * Checks {@code edited offline media labels} and {@code remaining media labels}.
     *
     * @param directory filesystem directory used by this operation
     */
    private void run(Path directory) {
      evidence = directory;
      try {
        // The same agent is present in discovery and off-screen render workers.
        while (true) {
          try {
            if (fx(
                () -> {
                  var stage =
                      Window.getWindows().stream()
                          .filter(Stage.class::isInstance)
                          .map(Stage.class::cast)
                          .filter(
                              w ->
                                  w.isShowing()
                                      && w.getOpacity() > 0
                                      && w.getTitle() != null
                                      && w.getTitle().startsWith("Neitzel preview"))
                          .findFirst();
                  if (stage.isEmpty()) return false;
                  stage.get().setWidth(800);
                  stage.get().setHeight(580);
                  stage.get().requestFocus();
                  root = stage.get().getScene().getRoot();
                  viewer = root.lookup("#article");
                  return viewer != null;
                })) break;
          } catch (IllegalStateException starting) {
          }
          Thread.sleep(120);
        }
        fx(
            () -> {
              var browser = root.lookup("WebView");
              engine = browser.getClass().getMethod("getEngine").invoke(browser);
              fixed = (TextField) root.lookup("#fixed");
              dynamic = (TextField) root.lookup("#dynamic");
              var media = (Button) root.lookup(".html-viewer-media-load");
              require(
                  media.getText().equals("Belegbilder laden")
                      && media.getTooltip().getText().equals("Keine externen Belegbilder")
                      && media.isDisabled(),
                  "edited offline media labels");
              require(
                  "Belegbilder erneut laden".equals(call("getMediaReloadText"))
                      && "Bilder dieses Belegs laden".equals(call("getMediaTooltipText")),
                  "remaining media labels");
              require(!Boolean.TRUE.equals(call("isExternalImagesAllowed")), "offline viewer");
              return null;
            });
        body("Rechnung RE-042");
        popup(fixed, "Pr", List.of("Prüfung", "Privat"));
        popup(dynamic, "Re", List.of("Rechnung", "Reise"));
        fx(
            () -> {
              var tags = tagSource();
              dynamic.setText("R");
              tags.add("Register");
              var choices =
                  Window.getWindows().stream()
                      .filter(w -> w instanceof Popup && w.isShowing())
                      .map(w -> (ListView<?>) w.getScene().lookup(".list-view"))
                      .filter(Objects::nonNull)
                      .findFirst()
                      .orElseThrow();
              require(
                  choices.getItems().equals(List.of("Rechnung", "Reise", "Register")),
                  "addition in open popup");
              tags.remove("Reise");
              require(
                  choices.getItems().equals(List.of("Rechnung", "Register")),
                  "removal in open popup");
              dynamic.fireEvent(
                  new KeyEvent(
                      KeyEvent.KEY_PRESSED, "", "", KeyCode.DOWN, false, false, false, false));
              dynamic.fireEvent(
                  new KeyEvent(
                      KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
              require(
                  dynamic.getText().equals("Rechnung")
                      && tags.equals(List.of("Rechnung", "Register")),
                  "pick leaves catalogue intact");
              dynamic.setText("Re");
              ((Button) root.lookup("#next")).fire();
              require(
                  Window.getWindows().stream().noneMatch(w -> w instanceof Popup && w.isShowing()),
                  "old matches dismissed on replacement");
              return null;
            });
        body("Lieferschein LS-018");
        require(
            fx(() -> tagSource().equals(List.of("Lieferung", "Lieferschein"))),
            "replacement removes old document tags");
        popup(dynamic, "Li", List.of("Lieferung", "Lieferschein"));
        popup(fixed, "Pr", List.of("Prüfung", "Privat"));
        fx(
            () -> {
              ((TextArea) root.lookup("#source"))
                  .setText("<html><body><h1>Geänderter Beleg</h1></body></html>");
              return null;
            });
        body("Geänderter Beleg");
        fx(
            () -> {
              viewer
                  .getClass()
                  .getMethod("load", Path.class)
                  .invoke(viewer, directory.resolve("missing-preview.html"));
              return null;
            });
        await(() -> !Boolean.TRUE.equals(call("isLoading")) && call("getError") != null);
        fx(
            () -> {
              ((Button) root.lookup("#next")).fire();
              return null;
            });
        body("Rechnung RE-042");
        Files.writeString(
            directory.resolve("saved-document-result"),
            "Rechnung RE-042 → Lieferschein LS-018 → Geänderter Beleg; load error and recovery;"
                + " popup Pr: Prüfung, Privat; Re: Rechnung, Reise; Li: Lieferung, Lieferschein."
                + " PID "
                + ProcessHandle.current().pid());
      } catch (Throwable ex) {
        try {
          var trace = new java.io.StringWriter();
          ex.printStackTrace(new java.io.PrintWriter(trace));
          Files.writeString(directory.resolve("target-error.txt"), trace.toString());
        } catch (Exception ignored) {
          ex.printStackTrace();
        }
      }
    }

    /**
     * Invokes the named method on the viewer under inspection.
     *
     * @param method method referenced by the declaration
     * @return object produced by the probe operation
     * @throws Exception if the fixture cannot be prepared or executed
     */
    private Object call(String method) throws Exception {
      return viewer.getClass().getMethod(method).invoke(viewer);
    }

    /**
     * Waits for the document viewer to display the expected body text.
     *
     * @param text text to read or replace
     * @throws Exception if the fixture cannot be prepared or executed
     */
    private void body(String text) throws Exception {
      await(
          () -> {
            if (call("getError") != null) throw new AssertionError(call("getError"));
            var doc = (Document) engine.getClass().getMethod("getDocument").invoke(engine);
            return !Boolean.TRUE.equals(call("isLoading"))
                && doc != null
                && doc.getDocumentElement().getTextContent().contains(text);
          });
    }

    /**
     * Reads the suggestion source exposed by the tag editor.
     *
     * @return the suggestion source exposed by the tag editor
     * @throws Exception if the fixture cannot be prepared or executed
     */
    @SuppressWarnings("unchecked")
    private List<String> tagSource() throws Exception {
      return (List<String>) dynamic.getClass().getMethod("getSuggestionsSource").invoke(dynamic);
    }

    /**
     * Finds the popup shown for the selected fixture control.
     *
     * @param field field addressed by the declaration
     * @param prefix prefix used when constructing or resolving names
     * @param expected expected ordered entries for the verification
     * @throws Exception if the fixture cannot be prepared or executed
     */
    private void popup(TextField field, String prefix, List<String> expected) throws Exception {
      await(
          () -> {
            if (field.isFocused()) return true;
            var stage = (Stage) root.getScene().getWindow();
            stage.toFront();
            stage.requestFocus();
            field.requestFocus();
            return field.isFocused();
          });
      fx(
          () -> {
            field.setText("");
            field.setText(prefix);
            return null;
          });
      await(
          () -> {
            for (var window : Window.getWindows()) {
              if (!(window instanceof Popup)
                  || !window.isShowing()
                  || !(window.getScene().lookup(".list-view") instanceof ListView<?> list)
                  || !list.getItems().equals(expected)) continue;
              var image = window.getScene().snapshot(null);
              int w = (int) image.getWidth(), h = (int) image.getHeight();
              var png =
                  new java.awt.image.BufferedImage(
                      w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
              var pixels = new int[w * h];
              image
                  .getPixelReader()
                  .getPixels(
                      0,
                      0,
                      w,
                      h,
                      javafx.scene.image.PixelFormat.getIntArgbInstance(),
                      pixels,
                      0,
                      w);
              png.setRGB(0, 0, w, h, pixels, 0, w);
              javax.imageio.ImageIO.write(
                  png, "png", evidence.resolve("tags-" + prefix + ".png").toFile());
              return true;
            }
            return false;
          });
      fx(
          () -> {
            field.fireEvent(
                new KeyEvent(
                    KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
            return null;
          });
    }

    /**
     * Raises an assertion error with the supplied explanation when the condition fails.
     *
     * @param condition required condition
     * @param label label shown to the user
     */
    private static void require(boolean condition, String label) {
      if (!condition) throw new AssertionError(label);
    }
  }
}
