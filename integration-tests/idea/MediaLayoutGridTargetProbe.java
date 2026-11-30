package qualification;

import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import javafx.application.Platform;
import javafx.beans.value.*;
import javafx.event.ActionEvent;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.*;
import javax.imageio.ImageIO;

/** Acts on the actual controls in the interactive Archiver worker. */
public final class MediaLayoutGridTargetProbe {

  /** Creates an instance of {@code MediaLayoutGridTargetProbe}. */
  public MediaLayoutGridTargetProbe() {}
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

  /** Fixture worker used to exercise media layout grid target probe. */
  private static final class Worker {

    /** Creates an instance of {@code Worker}. */
    private Worker() {}
    /**
     * Runs the supplied operation on the JavaFX application thread.
     *
     * @param <T> type of value produced or consumed
     * @param action operation to execute on the required thread
     * @return value produced by the supplied operation
     * @throws Exception if the fixture cannot be prepared or executed
     */
    private static <T> T fx(Callable<T> action) throws Exception {
      var task = new FutureTask<>(action);
      Platform.runLater(task);
      return task.get(10, TimeUnit.SECONDS);
    }

    /**
     * Raises an assertion error with the supplied explanation when the condition fails.
     *
     * @param value value supplied to the operation
     * @param message message delivered to the caller
     */
    private static void require(boolean value, String message) {
      if (!value) throw new AssertionError(message);
    }

    /**
     * Executes the media layout grid scenario against the prepared fixture.
     *
     * @param dir working directory
     */
    private static void run(Path dir) {
      try {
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
        Stage shown = stage;
        var attempt = Files.readString(dir.resolve("layout-case"));
        fx(
            () -> {
              shown.setWidth(1180);
              shown.setHeight(660);
              return null;
            });
        await(
            "Resized interactive preview",
            () -> shown.getScene().getWidth() >= 1100 && shown.getScene().getHeight() >= 550);
        var root =
            fx(
                () -> {
                  var node = shown.getScene().getRoot();
                  node.applyCss();
                  node.layout();
                  return node;
                });
        String result =
            switch (attempt) {
              case "offline" -> fx(() -> offline(root));
              case "details" -> fx(() -> details(root, dir));
              case "trash" -> fx(() -> trash(root, dir));
              case "media" -> media(root, dir);
              case "grid" -> fx(() -> grid(root, dir));
              default -> throw new IllegalArgumentException(attempt);
            };
        Files.writeString(dir.resolve("result-" + attempt), result);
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
     * Checks {@code Offline tooltip}.
     *
     * @param root root from which the search begins
     * @return text produced for worker
     */
    private static String offline(Node root) {
      var media = (Button) root.lookup("#external-media-load");
      require(
          media.isDisabled() && media.getAccessibleText().equals("Belegbilder laden"),
          "Offline: " + media.getAccessibleText());
      require(media.getTooltip().getText().contains("Keine auflösbaren"), "Offline tooltip");
      return "Rechnung ohne Medien · gespeicherter Aktionsname, Tooltip und gesperrter Button";
    }

    /**
     * Checks {@code Tab order} and {@code Moved HBox}.
     *
     * @param root root from which the search begins
     * @param dir working directory
     * @return additional metadata accompanying the result
     * @throws Exception if the fixture cannot be prepared or executed
     */
    private static String details(Parent root, Path dir) throws Exception {
      var tabs = (TabPane) root;
      require(
          tabs.getTabs().stream()
              .map(Tab::getText)
              .toList()
              .equals(List.of("Tags", "Datei", "Belegprüfung")),
          "Tab order");
      var moved = tabs.getTabs().getLast();
      tabs.getSelectionModel().select(moved);
      root.applyCss();
      root.layout();
      var scroll = (ScrollPane) moved.getContent();
      var box = (HBox) scroll.getContent();
      var input = (TextField) box.lookup("#tag-input");
      require(input != null && tabs.getTabs().getFirst().getContent() == null, "Moved HBox");
      require(
          ((List<?>) input.getClass().getMethod("getSuggestionsSource").invoke(input))
              .contains("Beleg geprüft"),
          "Bound suggestions");
      input.setText("Beleg geprüft");
      input.fireEvent(new ActionEvent());
      require(box.lookupAll(".tag-chip").size() == 2, "Moved tag handler and Repeat");
      image(root, dir.resolve("details-moved.png"));
      return "Dritter Tab → ScrollPane → ursprüngliche HBox · Vorschlagsquelle, onAction und beide"
          + " TagChips wirksam";
    }

    /**
     * Checks {@code SplitPane order} and {@code Selected folder files}.
     *
     * @param root root from which the search begins
     * @param dir working directory
     * @return control opening the archive's trash view
     * @throws Exception if the fixture cannot be prepared or executed
     */
    private static String trash(Parent root, Path dir) throws Exception {
      var split = (SplitPane) root.lookup(".split-pane");
      require(
          split.getItems().size() == 3
              && "trash-items".equals(split.getItems().getFirst().getId())
              && split.getItems().get(1) instanceof Label l
              && "Dateien der Auswahl".equals(l.getText())
              && "trash-files".equals(split.getItems().getLast().getId()),
          "SplitPane order");
      require(
          ((TableView<?>) split.getItems().getLast()).getItems().size() == 2,
          "Selected folder files");
      image(root, dir.resolve("trash-split.png"));
      return "Beschriftung an Position 2 zwischen beiden Tabellen · zwei Dateien im markierten"
          + " Ordner";
    }

    /**
     * Waits for the observed condition within the test's deadline.
     *
     * @param name name used for lookup or display
     * @param test condition to await or fixture used for this check
     * @throws Exception if the fixture cannot be prepared or executed
     */
    private static void await(String name, Callable<Boolean> test) throws Exception {
      long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(14);
      while (System.nanoTime() < end) {
        if (fx(test)) return;
        Thread.sleep(60);
      }
      throw new AssertionError(name);
    }

    /**
     * Reads the selected property on the target object.
     *
     * @param target destination of the operation
     * @param method method referenced by the declaration
     * @return resulting object
     * @throws Exception if the fixture cannot be prepared or executed
     */
    private static Object get(Object target, String method) throws Exception {
      return target.getClass().getMethod(method).invoke(target);
    }

    /**
     * Checks {@code BorderPane and docking} and {@code Request before grant}.
     *
     * @param root root from which the search begins
     * @param dir working directory
     * @return text produced for worker
     * @throws Exception if the fixture cannot be prepared or executed
     */
    private static String media(Parent root, Path dir) throws Exception {
      var group =
          fx(
              () ->
                  root.lookupAll(".tab-pane").stream()
                      .map(TabPane.class::cast)
                      .filter(
                          p ->
                              p.getTabs().stream()
                                  .anyMatch(t -> t.getText().equals("Rechnung.html")))
                      .findFirst()
                      .orElseThrow());
      fx(
          () -> {
            require(
                root instanceof BorderPane p
                    && p.getLeft() instanceof Label l
                    && l.getText().equals("Medienprüfung")
                    && p.getCenter().lookup("#dockPane") != null,
                "BorderPane and docking");
            return null;
          });
      var invoice = select(group, "Rechnung.html");
      fx(() -> offline(invoice));
      var delivery = select(group, "Lieferschein.html");
      var viewer = fx(() -> delivery.lookup("#html-document"));
      var button = fx(() -> (Button) delivery.lookup("#external-media-load"));
      var blockedDuringLoad = new AtomicBoolean();
      fx(
          () -> {
            require(
                ((Label) root.lookup("#status")).getText().equals("Lokale Bildanfragen · 0"),
                "Request before grant");
            require(
                !button.isDisabled()
                    && button.getAccessibleText().equals("Belegbilder laden")
                    && button.getTooltip().getText().contains("Belegbilder laden")
                    && button.getTooltip().getText().contains("Kontaktiert die Bildserver"),
                "Delivery action");
            var loading = (ObservableBooleanValue) get(viewer, "loadingProperty");
            loading.addListener(
                (obs, old, active) -> {
                  if (active && button.isDisabled()) blockedDuringLoad.set(true);
                });
            button.fire();
            return null;
          });
      await(
          "Granted image and request",
          () -> {
            var engine = get(viewer.lookup("WebView"), "getEngine");
            var pixels =
                engine
                    .getClass()
                    .getMethod("executeScript", String.class)
                    .invoke(engine, "document.images.length ? document.images[0].naturalWidth : 0");
            return ((Label) root.lookup("#status")).getText().equals("Lokale Bildanfragen · 1")
                && !button.isDisabled()
                && ((Number) pixels).intValue() == 24;
          });
      fx(
          () -> {
            require(
                blockedDuringLoad.get()
                    && (boolean) get(viewer, "isExternalImagesAllowed")
                    && button.getAccessibleText().equals("Externe Medien erneut laden"),
                "Loading / reload states");
            image(root, dir.resolve("media-granted.png"));
            return null;
          });
      var other = select(group, "Rechnung.html");
      fx(
          () -> {
            offline(other);
            require(
                !(boolean) get(other.lookup("#html-document"), "isExternalImagesAllowed"),
                "Invoice inherited grant");
            return null;
          });
      select(group, "Lieferschein.html");
      fx(
          () -> {
            require(
                !button.isDisabled() && button.getAccessibleText().contains("erneut"),
                "Return to delivery");
            button.fire();
            return null;
          });
      await(
          "Reload reached loopback",
          () ->
              ((Label) root.lookup("#status")).getText().equals("Lokale Bildanfragen · 2")
                  && !button.isDisabled());
      return "BorderPane.left mit intaktem Docking · HTTP-Anfragen 0 → 1 → 2 · Bildbreite 24 px,"
          + " Ladesperre, erneutes Laden und tabbezogene Freigabe geprüft";
    }

    /**
     * Selects the requested entry in the live control.
     *
     * @param tabs tabs available in the running window
     * @param title title shown to the user
     * @return selected node
     * @throws Exception if the fixture cannot be prepared or executed
     */
    private static Node select(TabPane tabs, String title) throws Exception {
      return fx(
          () -> {
            var tab =
                tabs.getTabs().stream()
                    .filter(t -> title.equals(t.getText()))
                    .findFirst()
                    .orElseThrow();
            tabs.getSelectionModel().select(tab);
            tabs.applyCss();
            tabs.layout();
            return tab.getContent();
          });
    }

    /**
     * Checks {@code Initial path column} and {@code Rendered path column width limits}.
     *
     * @param root root from which the search begins
     * @param dir working directory
     * @return grid control or source declaration currently under inspection
     * @throws Exception if the fixture cannot be prepared or executed
     */
    private static String grid(Parent root, Path dir) throws Exception {
      Node grid = root.lookup("#grid");
      var setup = get(grid, "snapshotSetup");
      require(
          get(setup, "definitionId").equals("archiver-pruefung")
              && get(setup, "definitionVersion").equals(2),
          "Setup identity");
      var cols = (List<?>) get(setup, "columns");
      var order = new ArrayList<String>();
      for (var col : cols) order.add((String) get(col, "id"));
      var labels =
          grid.lookupAll(".label").stream().map(Label.class::cast).map(Label::getText).toList();
      require(
          labels.containsAll(List.of("Musterrechnung.pdf", "Lieferbrief.txt")),
          "Example rows: " + labels);
      var widthType =
          Class.forName("de.neitzel.grid.ColumnWidth", true, grid.getClass().getClassLoader());
      var resize = grid.getClass().getMethod("setColumnWidth", String.class, widthType);
      var explicit =
          Class.forName(widthType.getName() + "$Explicit", true, widthType.getClassLoader())
              .getConstructor(double.class);
      var defaultWidth = get(cols.getFirst(), "width");
      require(
          order.getFirst().equals("path")
              && defaultWidth.getClass().getSimpleName().equals("Default"),
          "Initial path column");
      require(
          resize.invoke(grid, "path", defaultWidth).equals(230d)
              && resize.invoke(grid, "path", explicit.newInstance(50d)).equals(150d)
              && resize.invoke(grid, "path", explicit.newInstance(600d)).equals(300d)
              && resize.invoke(grid, "path", defaultWidth).equals(230d),
          "Rendered path column width limits");
      require(order.get(1).equals("folder"), "Column position");
      Collections.swap(order, 0, 1);
      try {
        grid.getClass().getMethod("setColumnOrder", List.class).invoke(grid, order);
        throw new AssertionError("Fixed column displaced");
      } catch (InvocationTargetException ex) {
        require(
            ex.getCause() instanceof IllegalArgumentException
                && ex.getCause().getMessage().contains("Fixed"),
            "Fixed position check");
      }
      var heading =
          grid.lookupAll(".group-heading").stream()
              .map(Button.class::cast)
              .filter(b -> b.getText().contains("Posteingang"))
              .findFirst()
              .orElseThrow();
      require(
          grid.lookupAll(".group-heading").stream()
              .map(Button.class::cast)
              .anyMatch(b -> b.getText().contains("Rechnungen")),
          "Other group");
      image(root, dir.resolve("grid-group.png"));
      heading.fire();
      var grouping = get(get(grid, "snapshotSetup"), "grouping");
      var choice = ((List<?>) get(grouping, "choices")).getFirst();
      var segment = ((List<?>) get(get(choice, "path"), "segments")).getFirst();
      require(
          get(segment, "columnId").equals("folder")
              && get(get(segment, "value"), "value").equals("Post"),
          "Changed group key");
      for (String id : List.of("archive-folder", "archiver-pruefung")) {
        var fields = setup.getClass().getRecordComponents();
        Object[] values = new Object[fields.length];
        for (int i = 0; i < fields.length; i++)
          values[i] =
              switch (fields[i].getName()) {
                case "definitionId" -> id;
                case "definitionVersion" -> 1;
                default -> fields[i].getAccessor().invoke(setup);
              };
        var old =
            setup
                .getClass()
                .getConstructor(
                    Arrays.stream(fields).map(RecordComponent::getType).toArray(Class<?>[]::new))
                .newInstance(values);
        grid.getClass().getMethod("restoreSetup", setup.getClass()).invoke(grid, old);
        var state = ((ObservableValue<?>) get(grid, "stateProperty")).getValue();
        var error = (Throwable) get(state, "error");
        require(
            error != null
                && error
                    .getMessage()
                    .contains(
                        id.equals("archive-folder")
                            ? "another grid definition"
                            : "Missing definition migration"),
            "Wrong setup restore " + error);
      }
      return "path start 230 px, resize to 50/600 clamped to 150/300 px, reset 230 px · Setup"
          + " archiver-pruefung/2 · fremde ID und alte Version abgewiesen · folder fest an"
          + " Index 1 · Posteingang sichtbar, Gruppenschlüssel Post";
    }

    /**
     * Captures the live scene as image evidence.
     *
     * @param node node being inspected or manipulated
     * @param path filesystem path used for worker
     * @throws Exception if the fixture cannot be prepared or executed
     */
    private static void image(Node node, Path path) throws Exception {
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
