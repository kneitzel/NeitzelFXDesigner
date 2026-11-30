package qualification;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.input.ContextMenuEvent;
import javafx.stage.*;
import javax.imageio.ImageIO;

/** Acts on the actual controls in the interactive Archiver worker. */
public final class FolderActionsTargetProbe {

  /** Creates an instance of {@code FolderActionsTargetProbe}. */
  public FolderActionsTargetProbe() {}
  /**
   * Installs the observation hook before the instrumented application starts.
   *
   * @param dir working directory
   */
  public static void premain(String dir) {
    if (System.getProperty("sun.java.command", "")
        .startsWith("de.neitzel.fxdesigner.target.WorkerMain "))
      Thread.ofPlatform().daemon().start(() -> Worker.run(Path.of(dir)));
  }

  /** Fixture worker used to exercise folder actions target probe. */
  static final class Worker {

    /** Creates an instance of {@code Worker}. */
    Worker() {}
    /**
     * Runs the supplied operation on the JavaFX application thread.
     *
     * @param <T> type of value produced or consumed
     * @param action operation to execute on the required thread
     * @return value produced by the supplied operation
     * @throws Exception if the fixture cannot be prepared or executed
     */
    static <T> T fx(Callable<T> action) throws Exception {
      var task = new FutureTask<>(action);
      Platform.runLater(task);
      return task.get(10, TimeUnit.SECONDS);
    }

    /**
     * Waits for the observed condition within the test's deadline.
     *
     * @param description user-facing explanation of the selected item
     * @param test condition to await or fixture used for this check
     * @throws Exception if the fixture cannot be prepared or executed
     */
    static void await(String description, Callable<Boolean> test) throws Exception {
      long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(22);
      while (System.nanoTime() < end) {
        if (fx(test)) return;
        Thread.sleep(90);
      }
      throw new AssertionError(description);
    }

    /**
     * Raises an assertion error with the supplied explanation when the condition fails.
     *
     * @param value value supplied to the operation
     * @param message message delivered to the caller
     */
    static void require(boolean value, String message) {
      if (!value) throw new AssertionError(message);
    }

    /**
     * Locates the JavaFX window displaying the target preview.
     *
     * @return the JavaFX window displaying the target preview
     * @throws Exception if the fixture cannot be prepared or executed
     */
    static Stage previewStage() throws Exception {
      Stage stage = null;
      while (stage == null) {
        Thread.sleep(120);
        try {
          stage =
              fx(
                  () ->
                      Window.getWindows().stream()
                          .filter(
                              w ->
                                  w instanceof Stage s
                                      && s.isShowing()
                                      && s.getOpacity() > 0
                                      && s.getTitle() != null
                                      && s.getTitle().startsWith("Neitzel preview"))
                          .map(Stage.class::cast)
                          .findFirst()
                          .orElse(null));
        } catch (IllegalStateException starting) {
        }
      }
      return stage;
    }

    /**
     * Checks {@code Saved text field properties} and {@code onAction did not add tag}.
     *
     * @param dir working directory
     */
    private static void run(Path dir) {
      try {
        Stage shown = previewStage();
        var root =
            fx(
                () -> {
                  shown.setWidth(1250);
                  shown.setHeight(640);
                  var r = shown.getScene().getRoot();
                  r.applyCss();
                  r.layout();
                  return r;
                });
        if (fx(() -> root.lookup("#tag-input") != null)) {
          fx(
              () -> {
                var input = (TextField) root.lookup("#tag-input");
                require(
                    input.getPrefColumnCount() == 23
                        && "Belege verschlagworten".equals(input.getAccessibleText()),
                    "Saved text field properties");
                input.setText("Inspektorprobe");
                input.fireEvent(new ActionEvent());
                require(
                    root.lookupAll(".tag-chip").stream()
                        .anyMatch(
                            chip ->
                                chip.lookup(".label") instanceof Label l
                                    && l.getText().equals("Inspektorprobe")),
                    "onAction did not add tag");
                return null;
              });
          Files.writeString(
              dir.resolve("result-detail-action"),
              "23 columns and accessible name restored; #addTag added Inspektorprobe");
        } else checkFolder(dir, root);
      } catch (Throwable failure) {
        var trace = new java.io.StringWriter();
        failure.printStackTrace(new java.io.PrintWriter(trace));
        try {
          Files.writeString(dir.resolve("target-error.txt"), trace.toString());
        } catch (Exception ignored) {
        }
      }
    }

    /**
     * Reads rows from the live table or grid.
     *
     * @param grid grid control or source declaration currently under inspection
     * @return rows in presentation order
     * @throws Exception if the fixture cannot be prepared or executed
     */
    static List<?> rows(Node grid) throws Exception {
      return (List<?>) grid.getClass().getMethod("getItems").invoke(grid);
    }

    /**
     * Obtains the requested property from the live target object.
     *
     * @param row row to inspect or edit
     * @param name name used for lookup or display
     * @return name or declaration of the inspected attribute
     * @throws Exception if the fixture cannot be prepared or executed
     */
    static String attr(Object row, String name) throws Exception {
      return (String) row.getClass().getMethod(name).invoke(row);
    }

    /**
     * Selects the requested entry in the live control.
     *
     * @param grid grid control or source declaration currently under inspection
     * @param keys keys in declaration order
     * @throws Exception if the fixture cannot be prepared or executed
     */
    static void select(Node grid, List<String> keys) throws Exception {
      grid.getClass().getMethod("selectKeys", Collection.class).invoke(grid, keys);
    }

    /**
     * Invokes the action that moves the selected item to its destination.
     *
     * @param grid grid control or source declaration currently under inspection
     * @param file file read or updated by the operation
     * @return menu item produced by the worker operation
     */
    static MenuItem move(Node grid, String file) {
      Node anchor =
          grid.lookupAll(".label").stream()
              .filter(n -> n instanceof Label l && l.getText().equals(file))
              .findFirst()
              .orElseThrow();
      while (anchor != null && anchor.getOnContextMenuRequested() == null)
        anchor = anchor.getParent();
      Objects.requireNonNull(anchor, "Product row context menu");
      var p = anchor.localToScreen(0, 0);
      anchor.fireEvent(
          new ContextMenuEvent(
              ContextMenuEvent.CONTEXT_MENU_REQUESTED, 0, 0, p.getX(), p.getY(), false, null));
      return Window.getWindows().stream()
          .filter(w -> w instanceof ContextMenu m && m.isShowing())
          .map(ContextMenu.class::cast)
          .flatMap(m -> m.getItems().stream())
          .filter(i -> "Verschieben …".equals(i.getText()))
          .findFirst()
          .orElseThrow();
    }

    /**
     * Checks whether the expected control is visible in the running scene.
     *
     * @param grid grid control or source declaration currently under inspection
     * @param column column to inspect or edit
     * @return whether the visible condition holds
     * @throws Exception if the fixture cannot be prepared or executed
     */
    static boolean visible(Node grid, String column) throws Exception {
      return (boolean)
          grid.getClass().getMethod("isColumnVisible", String.class).invoke(grid, column);
    }

    /**
     * Checks {@code Empty selection enabled actions} and {@code Single selection blocked}.
     *
     * @param dir working directory
     * @param root root from which the search begins
     * @throws Exception if the fixture cannot be prepared or executed
     */
    @SuppressWarnings("unchecked")
    private static void checkFolder(Path dir, Parent root) throws Exception {
      Node grid = fx(() -> root.lookup("#grid"));
      var search = fx(() -> (TextField) root.lookup("#search"));
      var feedback = fx(() -> (Label) root.lookup("#example-folder-result"));
      var places = fx(() -> (Button) root.lookup("#places"));
      var profiles = fx(() -> (ComboBox<String>) root.lookup("#folder-view-profile"));
      var save = fx(() -> (Button) root.lookup("#save-folder-view-profile"));
      fx(
          () -> {
            search.setText("Archivbeleg");
            search.fireEvent(new ActionEvent());
            return null;
          });
      await(
          "Two distinguishable full-text hits for Archivbeleg",
          () -> {
            if (rows(grid).size() != 2) return false;
            for (var row : rows(grid))
              if (!attr(row, "snippet").toLowerCase(Locale.ROOT).contains("archivbeleg"))
                return false;
            return grid.lookupAll(".label").stream()
                .anyMatch(n -> n instanceof Label l && l.getText().equals("Lieferbrief.md"));
          });
      var keys =
          fx(
              () -> {
                var result = new TreeMap<String, String>();
                for (var row : rows(grid)) result.put(attr(row, "path"), attr(row, "key"));
                return result;
              });
      var invoice = keys.get("Musterrechnung.pdf");
      var letter = keys.get("Lieferbrief.md");
      require(
          invoice != null && letter != null && !invoice.equals(letter),
          "Distinct archive entry keys: " + keys);
      fx(
          () -> {
            var action = move(grid, "Lieferbrief.md");
            select(grid, List.of());
            require(action.isDisable() && places.isDisabled(), "Empty selection enabled actions");
            select(grid, List.of(letter));
            require(!action.isDisable() && !places.isDisabled(), "Single selection blocked");
            places.fire();
            require(
                feedback.getText().contains("Lieferbrief.md")
                    && feedback.getText().contains("Wareneingang"),
                "Wrong place: " + feedback.getText());
            action.fire();
            require(feedback.getText().equals("Verschieben · " + letter), "Wrong single key");
            select(grid, List.of(invoice, letter));
            require(!action.isDisable() && places.isDisabled(), "Multiple selection availability");
            action.fire();
            String message = feedback.getText();
            require(
                message.startsWith("Verschieben · ")
                    && Set.copyOf(
                            Arrays.asList(message.substring("Verschieben · ".length()).split(", ")))
                        .equals(Set.of(invoice, letter)),
                "Wrong affected keys: " + message);
            image(root, dir.resolve("folder-search.png"));
            search.setText("Wareneingang");
            search.fireEvent(new ActionEvent());
            String before = feedback.getText();
            action.fire();
            require(
                places.isDisabled() && before.equals(feedback.getText()),
                "Stale action during new search");
            return null;
          });
      await(
          "Only Lieferbrief matches Wareneingang",
          () -> rows(grid).size() == 1 && attr(rows(grid).getFirst(), "key").equals(letter));
      fx(
          () -> {
            ((Button) root.lookup(".tool-bar-dismiss")).fire();
            Node bar = root.lookup("#search-toolbar");
            require(
                !bar.isVisible() && !bar.isManaged() && search.getText().isEmpty(),
                "onDismiss did not close/reset the search");
            return null;
          });
      await(
          "Normal folder rows and profiles ready",
          () -> rows(grid).size() == 2 && !profiles.isDisabled());
      fx(
          () -> {
            var menu = (MenuButton) grid.lookup(".data-grid-column-menu");
            menu.show();
            var type =
                (CheckMenuItem)
                    menu.getItems().stream()
                        .filter(it -> "Dateityp".equals(it.getText()))
                        .findFirst()
                        .orElseThrow();
            require(type.isSelected(), "Initially hidden type");
            type.setSelected(false);
            type.fire();
            menu.hide();
            profiles.getEditor().setText("Kurzansicht");
            require(!save.isDisabled(), "Save unavailable");
            save.fire();
            require(profiles.getItems().contains("Kurzansicht"), "Profile not saved");
            String standard =
                profiles.getItems().stream()
                    .filter(it -> it.endsWith("STANDARD"))
                    .findFirst()
                    .orElseThrow();
            profiles.getSelectionModel().select(standard);
            return null;
          });
      await(
          "Standard restores visible type", () -> visible(grid, "type") && !profiles.isDisabled());
      fx(
          () -> {
            profiles.getSelectionModel().select("Kurzansicht");
            return null;
          });
      await(
          "Reapplied profile hides type",
          () ->
              !visible(grid, "type")
                  && !profiles.isDisabled()
                  && "Kurzansicht".equals(profiles.getEditor().getText()));
      fx(
          () -> {
            image(root, dir.resolve("folder-profile.png"));
            return null;
          });
      Files.writeString(
          dir.resolve("result-folder-actions"),
          "Archivbeleg → two hits; Wareneingang → Lieferbrief. Fundstelle and move verified for"
              + " zero, one, both keys "
              + keys
              + "; new search invalidated actions. Dismiss cleared search. Standard showed"
              + " Dateityp; Kurzansicht restored hidden Dateityp.");
    }

    /**
     * Captures the live scene as image evidence.
     *
     * @param node node being inspected or manipulated
     * @param path filesystem path used for worker
     * @throws Exception if the fixture cannot be prepared or executed
     */
    static void image(Node node, Path path) throws Exception {
      var img = node.snapshot(null, null);
      int w = (int) img.getWidth(), h = (int) img.getHeight();
      var out = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
      int[] pixels = new int[w * h];
      img.getPixelReader()
          .getPixels(0, 0, w, h, javafx.scene.image.PixelFormat.getIntArgbInstance(), pixels, 0, w);
      out.setRGB(0, 0, w, h, pixels, 0, w);
      ImageIO.write(out, "png", path.toFile());
    }
  }
}
