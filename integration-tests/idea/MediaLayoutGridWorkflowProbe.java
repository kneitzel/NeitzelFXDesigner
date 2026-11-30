package qualification;

import static qualification.WorkflowProbe.*;

import com.intellij.openapi.project.Project;
import java.nio.file.*;
import java.util.*;
import javafx.embed.swing.SwingFXUtils;
import javafx.scene.control.*;
import javax.imageio.ImageIO;

/** Edits original Archiver forms in the registered IntelliJ designer. */
public final class MediaLayoutGridWorkflowProbe extends DeclarationWorkflowProbe {

  /** Creates an instance of {@code MediaLayoutGridWorkflowProbe}. */
  public MediaLayoutGridWorkflowProbe() {}

  /**
   * Exercises the media layout grid scenario and checks its observable results.
   *
   * @param project project owning the resources
   * @throws Exception if the fixture cannot be prepared or executed
   */
  void verify(Project project) throws Exception {
    this.project = project;
    open("HtmlDocument");
    controls(true);
    choose("form-control", "HtmlViewer #article");
    set("mediaLoadText", "Belegbilder laden", "mediaLoadText=\"Belegbilder laden\"");
    reopen("HtmlDocument", "Belegbilder laden");
    build("html-invoice");
    interactive("html-invoice", "offline");
    details();
    trash();
    window();
    folder();
    Files.writeString(output.resolve("SUCCESS.txt"), Files.readString(output.resolve("steps.txt")));
  }

  /**
   * Inserts a new declaration through the designer.
   *
   * @param type declared type or category
   * @param slot destination property receiving a source item
   * @param position insertion position within the destination
   * @param id identifier used to locate the requested entry
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private void insert(String type, String slot, int position, String id) throws Exception {
    choose("form-palette", type);
    choose("form-destination", slot);
    if (position >= 0)
      fx(
          () -> {
            ((Spinner<Integer>) pane.lookup("#form-position")).getValueFactory().setValue(position);
            return null;
          });
    String before = source();
    click(pane, "Insert control");
    edited(before, "fx:id=\"" + id + "\"");
  }

  /**
   * Checks that the editor refuses the invalid change.
   *
   * @param type declared type or category
   * @param slot destination property receiving a source item
   * @param reason human-readable explanation of the outcome
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private void reject(String type, String slot, String reason) throws Exception {
    choose("form-palette", type);
    choose("form-destination", slot);
    String before = source();
    click(pane, "Insert control");
    if (!before.equals(source())
        || !fx(() -> ((Label) pane.lookup("#form-message")).getText()).contains(reason))
      throw new AssertionError("Expected " + reason);
  }

  /**
   * Moves the host document through its undo or redo history.
   *
   * @param before state before the source edit
   * @param after state expected after the source edit
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private void history(String before, String after) throws Exception {
    click(pane, "Undo");
    await(() -> source().equals(before));
    click(pane, "Redo");
    await(() -> source().equals(after));
    fx(pane::flush).toCompletableFuture().get();
  }

  /**
   * Locates the declarations edited during the workflow.
   *
   * @return the declarations edited during the workflow
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private List<String> declarations() throws Exception {
    return source()
        .lines()
        .map(String::trim)
        .filter(
            l ->
                l.startsWith("<DirectBinding ")
                    || l.startsWith("<CommandBinding ")
                    || l.startsWith("<Repeat "))
        .toList();
  }

  /**
   * Opens the detail view used by the scenario.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private void details() throws Exception {
    open("DocumentDetails");
    controls(true);
    var original = declarations();
    reject("Label", "TabPane [", "TabPane.tabs accepts Tab");
    reject("Label", "ScrollPane [", "Occupied");
    insert("Tab", "TabPane [", -1, "tab");
    choose("form-control", "Tab #tab");
    set("text", "Belegprüfung", "text=\"Belegprüfung\"");
    insert("ScrollPane", "Tab #tab / content", 0, "scrollPane");
    choose("form-control", "HBox [");
    choose("form-destination", "ScrollPane #scrollPane / content");
    String before = source();
    click(pane, "Move to destination");
    edited(before, "onAction=\"#addTag\"");
    history(before, source());
    reopen("DocumentDetails", "Belegprüfung");
    if (!original.equals(declarations())) throw new AssertionError("Moved bindings");
    build("details-invoice");
    interactive("details-invoice", "details");
  }

  /**
   * Opens the trash view used by the scenario.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private void trash() throws Exception {
    open("TrashPane");
    controls(true);
    insert("Label", "SplitPane [", 1, "label");
    choose("form-control", "Label #label");
    set("text", "Dateien der Auswahl", "text=\"Dateien der Auswahl\"");
    reopen("TrashPane", "Dateien der Auswahl");
    build("trash-full");
    interactive("trash-full", "trash");
  }

  /**
   * Locates the fixture window in the running host.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private void window() throws Exception {
    open("ArchiveWindow");
    controls(true);
    String left =
        fx(
            () ->
                ((ComboBox<?>) pane.lookup("#form-destination"))
                    .getItems().stream()
                        .map(Object::toString)
                        .filter(v -> v.startsWith("BorderPane [") && v.endsWith(" / left"))
                        .findFirst()
                        .orElseThrow());
    String owner = left.substring(0, left.lastIndexOf(" / "));
    for (String region : List.of("center", "top", "bottom", "left", "right")) {
      choose("form-destination", owner + " / " + region);
    }
    reject("Label", owner + " / center", "Occupied");
    insert("Label", left, 0, "label");
    choose("form-control", "Label #label");
    set("text", "Medienprüfung", "text=\"Medienprüfung\"");
    reopen("ArchiveWindow", "Medienprüfung");
    build("archive-window-media");
    interactive("archive-window-media", "media");
  }

  /**
   * Measures the grid's column widths for comparison with the fixture.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private void columnWidths() throws Exception {
    select("DataGridColumn", "path");
    for (var pair : List.of(List.of("minimumWidth", "300"), List.of("maximumWidth", "100"))) {
      String before = source();
      combo("declaration-property", pair.getFirst());
      fx(
          () -> {
            ((ComboBox<?>) pane.lookup("#declaration-value")).getEditor().setText(pair.getLast());
            return null;
          });
      click(pane, "Apply setting");
      var message = fx(() -> ((Label) pane.lookup("#declaration-message")).getText());
      if (!source().equals(before)
          || !message.contains(pair.getFirst() + "=" + pair.getLast())
          || !message.contains("width=230"))
        throw new AssertionError("Invalid width edit: " + message);
      if (!fx(
          () ->
              ((javafx.scene.image.ImageView) pane.lookup("#full-preview-image")).getImage() != null
                  && ((Label) pane.lookup("#preview-state")).getText().contains("Beispieldateien")))
        throw new AssertionError("Lost the valid example preview");
      step("Rejected · valid FXML and example preview retained · " + message);
    }
    applySetting("minimumWidth", "150");
    applySetting("maximumWidth", "300");
    applySetting("width", "240");
    for (String field : List.of("width", "minimumWidth", "maximumWidth")) {
      String before = source();
      combo("declaration-property", field);
      fx(
          () -> {
            ((ComboBox<?>) pane.lookup("#declaration-value")).getEditor().clear();
            return null;
          });
      click(pane, "Apply setting");
      await(() -> !source().equals(before));
      String reset = source();
      history(before, reset);
      click(pane, "Undo");
      await(() -> source().equals(before));
      fx(pane::flush).toCompletableFuture().get();
    }
    applySetting("width", "230");
  }

  /**
   * Opens the folder view used by the scenario.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private void folder() throws Exception {
    open("FolderTab");
    build("archive-folder");
    choose("preview-example", "archive-folder");
    await(
        () ->
            fx(
                () ->
                    ((javafx.scene.image.ImageView) pane.lookup("#full-preview-image")).getImage()
                            != null
                        && ((Label) pane.lookup("#preview-state"))
                            .getText()
                            .contains("Beispieldateien")));
    inspector(true);
    var original = declarations();
    columnWidths();
    select("DataGrid", "grid");
    applySetting("setupId", "archiver-pruefung");
    applySetting("setupVersion", "2");
    for (var pair :
        List.of(List.of("setupId", "archiver-pruefung"), List.of("setupVersion", "2"))) {
      String before = source();
      combo("declaration-property", pair.getFirst());
      fx(
          () -> {
            ((ComboBox<?>) pane.lookup("#declaration-value")).getEditor().clear();
            return null;
          });
      click(pane, "Apply setting");
      await(() -> !source().contains(pair.getFirst() + "=\""));
      click(pane, "Undo");
      await(() -> source().equals(before));
    }
    applySetting("groupBy", "folder");
    select("DataGridColumn", "folder");
    applySetting("fixedPosition", "1");
    combo("declaration-property", "groupLabels");
    fx(
        () -> {
          ((ComboBox<?>) pane.lookup("#group-label-key")).getEditor().setText("Post");
          ((TextField) pane.lookup("#group-label-text")).setText("Posteingang");
          return null;
        });
    String before = source();
    edit("Set group label", "Post=\"Posteingang\"");
    String grouped = source();
    history(before, grouped);
    combo("declaration-property", "groupLabels");
    choose("group-label-key", "Post");
    click(pane, "Remove group label");
    await(() -> !source().contains("Post=\"Posteingang\""));
    click(pane, "Undo");
    await(() -> source().equals(grouped));
    reopen("FolderTab", "Posteingang");
    if (!original.equals(declarations())) throw new AssertionError("Grid bindings");
    inspector(true);
    select("DataGridColumn", "folder");
    combo("declaration-property", "groupLabels");
    if (!fx(() -> ((TextField) pane.lookup("#group-label-text")).getText().equals("Posteingang")))
      throw new AssertionError("Reopened mapping");
    fx(
        () -> {
          ImageIO.write(
              SwingFXUtils.fromFXImage(pane.snapshot(null, null), null),
              "png",
              output.resolve("intellij.png").toFile());
          return null;
        });
    build("archive-folder");
    interactive("archive-folder", "grid");
  }
}
