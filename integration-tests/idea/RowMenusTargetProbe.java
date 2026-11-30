package qualification;

import static qualification.FolderActionsTargetProbe.Worker.*;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import javafx.collections.ListChangeListener;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.input.ContextMenuEvent;
import javafx.stage.Window;

/** Observes row menus target in the running IntelliJ host. */
public final class RowMenusTargetProbe {

  /** Creates an instance of {@code RowMenusTargetProbe}. */
  public RowMenusTargetProbe() {}
  /**
   * Installs the observation hook before the instrumented application starts.
   *
   * @param dir working directory
   */
  public static void premain(String dir) {
    if (System.getProperty("sun.java.command", "")
        .startsWith("de.neitzel.fxdesigner.target.WorkerMain "))
      Thread.ofPlatform().daemon().start(() -> Check.run(Path.of(dir)));
  }

  /** Fixture check used to exercise row menus target probe. */
  private static final class Check {

    /** Creates an instance of {@code Check}. */
    private Check() {}
    /**
     * Executes the row menus scenario against the prepared fixture.
     *
     * @param dir working directory
     */
    static void run(Path dir) {
      try {
        var stage = previewStage();
        var root =
            fx(
                () -> {
                  stage.setWidth(1200);
                  stage.setHeight(660);
                  var r = stage.getScene().getRoot();
                  r.applyCss();
                  r.layout();
                  return r;
                });
        String which = Files.readString(dir.resolve("layout-case"));
        String result =
            switch (which) {
              case "original", "edited" -> {
                var grid = fx(() -> root.lookup("#grid"));
                await(
                    "Folder sample rows",
                    () -> displays(grid, "Lieferbrief.md") && displays(grid, "Musterrechnung.pdf"));
                yield fx(() -> folder(root, which.equals("edited")));
              }
              case "trash" -> fx(() -> trash(root));
              case "groups" -> groups(root, dir);
              default -> throw new AssertionError(which);
            };
        Files.writeString(dir.resolve("result-" + which), result);
      } catch (Throwable ex) {
        var trace = new java.io.StringWriter();
        ex.printStackTrace(new java.io.PrintWriter(trace));
        try {
          Files.writeString(dir.resolve("target-error.txt"), trace.toString());
        } catch (Exception failed) {
          failed.printStackTrace();
        }
      }
    }

    /**
     * Locates the named entry in the displayed menu or control.
     *
     * @param menu context menu whose actions are inspected
     * @param label label shown to the user
     * @return item selected in the current hierarchy
     */
    static MenuItem item(ContextMenu menu, String label) {
      return menu.getItems().stream()
          .filter(i -> label.equals(i.getText()))
          .findFirst()
          .orElseThrow(
              () ->
                  new AssertionError(
                      label + " in " + menu.getItems().stream().map(MenuItem::getText).toList()));
    }

    /**
     * Checks {@code Right-click outside selection} and {@code Old action still owns row}.
     *
     * @param root root from which the search begins
     * @param edited source or value after the proposed change
     * @return text produced for check
     * @throws Exception if the fixture cannot be prepared or executed
     */
    static String folder(Parent root, boolean edited) throws Exception {
      var grid = root.lookup("#grid");
      var feedback = (Label) root.lookup("#example-folder-result");
      var keys = new HashMap<String, String>();
      for (var row : rows(grid)) keys.put(attr(row, "path"), attr(row, "key"));
      var letter = keys.get("Lieferbrief.md");
      var invoice = keys.get("Musterrechnung.pdf");
      select(grid, List.of(invoice));
      var menu = move(grid, "Lieferbrief.md").getParentPopup();
      require(
          grid.getClass().getMethod("selectedKeysProperty").invoke(grid)
                  instanceof List<?> selection
              && selection.equals(List.of(letter)),
          "Right-click outside selection");
      String label = edited ? "Extern prüfen" : "Öffnen";
      var open = item(menu, label);
      open.fire();
      require(
          feedback.getText().equals((edited ? "Extern öffnen" : "Öffnen") + " · " + letter),
          "Wrong row " + feedback.getText());
      menu.hide();
      require(open.getOnAction() == null, "Old action still owns row");
      select(grid, List.of(invoice, letter));
      var move = move(grid, "Musterrechnung.pdf");
      var multi = move.getParentPopup();
      item(multi, label).fire();
      require(
          feedback.getText().equals((edited ? "Extern öffnen" : "Öffnen") + " · " + invoice),
          "Open on multi-selection");
      move.fire();
      String result = feedback.getText();
      require(
          result.startsWith("Verschieben · ")
              && Set.copyOf(Arrays.asList(result.substring("Verschieben · ".length()).split(", ")))
                  .equals(Set.of(invoice, letter)),
          result);
      multi.hide();
      return label
          + " targets the clicked file (Lieferbrief, then Musterrechnung); move preserves both"
          + " selected keys.";
    }

    /**
     * Finds the popup shown for the selected fixture control.
     *
     * @param table table declaration currently selected
     * @param index zero-based position in the selection
     * @return the popup shown for the selected fixture control
     */
    static ContextMenu popup(TableView<?> table, int index) {
      table.applyCss();
      table.layout();
      var row =
          table.lookupAll(".table-row-cell").stream()
              .filter(n -> n instanceof TableRow<?> r && r.getIndex() == index && !r.isEmpty())
              .findFirst()
              .orElseThrow();
      var point = row.localToScreen(3, 3);
      row.fireEvent(
          new ContextMenuEvent(
              ContextMenuEvent.CONTEXT_MENU_REQUESTED,
              3,
              3,
              point.getX(),
              point.getY(),
              false,
              null));
      return Window.getWindows().stream()
          .filter(w -> w instanceof ContextMenu && w.isShowing())
          .map(ContextMenu.class::cast)
          .findFirst()
          .orElseThrow();
    }

    /**
     * Checks {@code Initial trash} and {@code Busy file open}.
     *
     * @param root root from which the search begins
     * @return control opening the archive's trash view
     */
    static String trash(Parent root) {
      var items = (TableView<?>) root.lookup("#trash-items");
      var files = (TableView<?>) root.lookup("#trash-files");
      var action = (Label) root.lookup("#example-trash-action");
      var busy = (CheckBox) root.lookup("#example-trash-busy");
      var readonly = (CheckBox) root.lookup("#example-trash-readonly");
      require(items.getItems().size() == 2 && files.getItems().size() == 2, "Initial trash");
      for (int index : List.of(1, 0)) {
        var menu = popup(files, index);
        var file = item(menu, "Diese Datei öffnen");
        file.fire();
        require(
            action
                .getText()
                .equals("Öffnen · " + (index == 1 ? "Lieferschein.md" : "Rechnung.pdf")),
            action.getText());
        busy.fire();
        require(file.isDisable(), "Busy file open");
        file.fire();
        busy.fire();
        menu.hide();
        require(file.getOnAction() == null, "File context retained");
      }
      for (var flag : List.of(busy, readonly)) {
        flag.fire();
        var menu = popup(items, 1);
        var restore = item(menu, "Auswahl zurückholen");
        require(restore.isDisable(), "Disabled restore");
        restore.fire();
        menu.hide();
        flag.fire();
        require(items.getItems().size() == 2, "Blocked restore ran");
      }
      var changes = new AtomicInteger();
      items.getItems().addListener((ListChangeListener<Object>) c -> changes.incrementAndGet());
      for (String name : List.of("Notiz.txt", "Belege")) {
        int index = name.equals("Notiz.txt") ? 1 : 0;
        var first = popup(items, index);
        var retired = item(first, "Auswahl zurückholen");
        first.hide();
        var next = popup(items, index);
        int before = changes.get();
        require(retired.getOnAction() == null, "Retired action");
        retired.fire();
        require(changes.get() == before, "Retired menu ran");
        var command =
            item(next, name.equals("Notiz.txt") ? "Auswahl zurückholen" : "Wiederherstellen …");
        require(!command.isDisable(), "Current restore");
        command.fire();
        next.hide();
        require(
            changes.get() == before + 1 && action.getText().equals("Wiederherstellen · " + name),
            "Restore count/target: " + changes + " " + action.getText());
        require(
            items.getItems().size() == index && files.getItems().size() == (index == 1 ? 2 : 0),
            "Remaining entries/files");
      }
      return "File menu opened Lieferschein.md and Rechnung.pdf; busy/read-only restore made no"
          + " change. Reopened menus restored Notiz.txt then Belege exactly once each (2"
          + " entries/3 files → 1/2 → 0/0).";
    }

    /**
     * Finds the control for the requested group heading.
     *
     * @param grid grid control or source declaration currently under inspection
     * @param name name used for lookup or display
     * @return group heading selected for inspection
     */
    static Button heading(Node grid, String name) {
      return grid.lookupAll(".group-heading").stream()
          .map(Button.class::cast)
          .filter(b -> b.getText().contains(": " + name + " — "))
          .findFirst()
          .orElseThrow(() -> new AssertionError("Heading " + name));
    }

    /**
     * Checks whether the grid displays the requested text.
     *
     * @param grid grid control or source declaration currently under inspection
     * @param name name used for lookup or display
     * @return whether the displays condition holds
     */
    static boolean displays(Node grid, String name) {
      return grid.lookupAll(".label").stream()
          .anyMatch(n -> n instanceof Label l && name.equals(l.getText()));
    }

    /**
     * Toggles a group heading and checks the visibility of its rows.
     *
     * @param grid grid control or source declaration currently under inspection
     * @param group group that owns the item
     * @param inside inside in declaration order
     * @param outside item that should remain outside the folded group
     */
    static void fold(Node grid, String group, List<String> inside, String outside) {
      var button = heading(grid, group);
      require(inside.stream().allMatch(s -> displays(grid, s)), group + " initially expanded");
      button.fire();
      require(
          inside.stream().noneMatch(s -> displays(grid, s)) && displays(grid, outside),
          "Collapse " + group);
      heading(grid, group).fire();
      require(
          inside.stream().allMatch(s -> displays(grid, s)) && displays(grid, outside),
          "Expand " + group);
    }

    /**
     * Exercises the grouping state of the live grid.
     *
     * @param root root from which the search begins
     * @param dir working directory
     * @return text produced for check
     * @throws Exception if the fixture cannot be prepared or executed
     */
    static String groups(Parent root, Path dir) throws Exception {
      var grid = fx(() -> root.lookup("#grid"));
      await("Four distinct folders", () -> grid.lookupAll(".group-heading").size() == 4);
      fx(
          () -> {
            fold(grid, "Archivwurzel", List.of("README"), "Brief.txt");
            fold(grid, "Eingangspost", List.of("Brief.txt"), "Antwort.txt");
            fold(grid, "Westpost", List.of("Antwort.txt"), "Brief.txt");
            fold(grid, "Postfach", List.of("Index"), "README");
            image(root, dir.resolve("row-folders.png"));
            var choice = (ChoiceBox<?>) root.lookup("#grouping");
            int index =
                choice.getItems().stream().map(Object::toString).toList().indexOf("Nach Dateityp");
            choice.getSelectionModel().select(index);
            return null;
          });
      await("Two type groups", () -> grid.lookupAll(".group-heading").size() == 2);
      fx(
          () -> {
            fold(grid, "Endungslose Dateien", List.of("README", "Index"), "Brief.txt");
            fold(grid, "Text", List.of("Brief.txt", "Antwort.txt"), "README");
            image(root, dir.resolve("row-types.png"));
            return null;
          });
      return "Collapsed/expanded / (README), Post/Eingang (Brief.txt), Post/Eingang West"
          + " (Antwort.txt), Post (Index). Ohne Endung grouped README and Index only; Text"
          + " kept both .txt files.";
    }
  }
}
