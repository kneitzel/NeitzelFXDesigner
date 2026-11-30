package qualification;

import static qualification.WorkflowProbe.*;

import com.intellij.openapi.project.Project;
import java.nio.file.Files;
import javafx.embed.swing.SwingFXUtils;
import javafx.scene.control.*;
import javax.imageio.ImageIO;

/** Observes viewer import workflow in the running IntelliJ host. */
public final class ViewerImportWorkflowProbe extends DeclarationWorkflowProbe {

  /** Creates an instance of {@code ViewerImportWorkflowProbe}. */
  public ViewerImportWorkflowProbe() {}
  /** Html binding identifier {@code control=\"article\" property=\"html\" path=\"html\"}. */
  private static final String HTML_BINDING = "control=\"article\" property=\"html\" path=\"html\"";

  /** {@inheritDoc} */
  @Override
  void verify(Project project) throws Exception {
    this.project = project;
    open("HtmlDocument");
    build("html-viewer-reference");
    interactive("html-viewer-reference", "article");
    controls(true);
    insert("HtmlViewer", "htmlViewer", 0);
    choose("form-control", "HtmlViewer #htmlViewer");
    set("prefWidth", "325", "prefWidth=\"325\"");
    set("prefHeight", "165", "prefHeight=\"165\"");
    set("mediaButtonVisible", "false", "<HtmlViewer fx:id=\"htmlViewer\"");
    set("mediaLoadText", "Lieferscheinbilder laden", "Lieferscheinbilder laden");
    set("mediaReloadText", "Lieferscheinbilder erneut laden", "Lieferscheinbilder erneut laden");
    set("mediaTooltipText", "Bildserver Lieferschein", "Bildserver Lieferschein");
    set("noExternalMediaText", "Lieferschein ohne Bilder", "Lieferschein ohne Bilder");
    insert("HtmlMediaButton", "htmlMediaButton", 2);
    target("media", "$article");
    assertRejected("$mediaToolbar");
    assertRejected("$fehlend");
    changeReference("$htmlViewer");
    target("htmlMediaButton", "");
    changeReference("$article");
    controls(false);
    interactive("html-viewer-reference", "alternate");
    controls(true);
    target("media", "$htmlViewer");
    String before = source();
    click(pane, "Reset property");
    await(() -> !source().contains("viewer=\"$htmlViewer\""));
    fx(pane::flush).toCompletableFuture().get();
    controls(false);
    interactive("html-viewer-reference", "removed");
    click(pane, "Undo");
    await(() -> source().equals(before));
    fx(pane::flush).toCompletableFuture().get();
    renameViewer();
    reopen("HtmlDocument", "viewer=\"$deliveryViewer\"");
    controls(true);
    target("media", "$deliveryViewer");
    fx(
        () -> {
          ImageIO.write(
              SwingFXUtils.fromFXImage(pane.snapshot(null, null), null),
              "png",
              output.resolve("intellij.png").toFile());
          return null;
        });
    if (!source().contains(HTML_BINDING)) throw new AssertionError("Model binding changed");
    controls(false);
    build("html-viewer-reference");
    interactive("html-viewer-reference", "renamed");
    open("ImportForm");
    build("import-retry");
    interactive("import-retry", "retry");
    interactive("import-collision", "collision");
    Files.writeString(output.resolve("SUCCESS.txt"), Files.readString(output.resolve("steps.txt")));
  }

  /**
   * Inserts a new declaration through the designer.
   *
   * @param type declared type or category
   * @param id identifier used to locate the requested entry
   * @param position insertion position within the destination
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private void insert(String type, String id, int position) throws Exception {
    choose("form-palette", type);
    choose("form-destination", "HBox #mediaToolbar / children");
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
   * Selects the viewer or other target addressed by the editor action.
   *
   * @param button action control or its lookup identifier
   * @param current state observed at the time of the operation
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private void target(String button, String current) throws Exception {
    choose("form-control", "HtmlMediaButton #" + button);
    choose("form-property", "viewer");
    fx(
        () -> {
          var targets = (ComboBox<?>) pane.lookup("#form-viewer-reference");
          if (targets.getItems().size() != 2
              || !targets.getItems().contains("$article")
              || !java.util.Objects.toString(targets.getValue(), "").equals(current))
            throw new AssertionError(targets.getItems() + " / " + targets.getValue());
          return null;
        });
  }

  /**
   * Checks that the invalid viewer-reference edit is rejected.
   *
   * @param invalid input expected to fail validation
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private void assertRejected(String invalid) throws Exception {
    String before = source();
    fx(
        () -> {
          ((ComboBox<String>) pane.lookup("#form-viewer-reference")).setValue(invalid);
          return null;
        });
    click(pane, "Set property");
    String diagnostic = fx(() -> ((Label) pane.lookup("#form-message")).getText());
    if (!before.equals(source())
        || !diagnostic.contains("unique HtmlViewer")
        || !diagnostic.contains(invalid)) throw new AssertionError(invalid + " " + diagnostic);
    step("Rejected " + invalid + " · " + diagnostic);
  }

  /**
   * Changes the referenced viewer through the form inspector.
   *
   * @param target destination of the operation
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private void changeReference(String target) throws Exception {
    choose("form-viewer-reference", target);
    String before = source();
    click(pane, "Set property");
    edited(before, "viewer=\"" + target + "\"");
    step("Viewer inspector · " + target);
  }

  /**
   * Renames the viewer and checks the affected references.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private void renameViewer() throws Exception {
    controls(false);
    fx(
        () -> {
          var bindings =
              (TitledPane)
                  pane.lookupAll(".titled-pane").stream()
                      .filter(n -> n instanceof TitledPane t && t.getText().equals("Bindings"))
                      .findFirst()
                      .orElseThrow();
          bindings.setAnimated(false);
          bindings.setExpanded(true);
          var tabs = (TabPane) bindings.getContent();
          tabs.getSelectionModel()
              .select(
                  tabs.getTabs().stream()
                      .filter(t -> t.getText().equals("Structure"))
                      .findFirst()
                      .orElseThrow());
          var nodes = (ListView<?>) pane.lookup("#structure-nodes");
          for (int i = 0; i < nodes.getItems().size(); i++) {
            if (nodes.getItems().get(i).toString().equals("htmlViewer : HtmlViewer"))
              nodes.getSelectionModel().select(i);
          }
          ((TextField) pane.lookup("#structure-name")).setText("deliveryViewer");
          return null;
        });
    String before = source();
    click(pane, "Rename identifier");
    await(
        () ->
            source().contains("viewer=\"$deliveryViewer\"")
                && source().contains("fx:id=\"deliveryViewer\""));
    String renamed = source();
    click(pane, "Undo");
    await(() -> source().equals(before));
    click(pane, "Redo");
    await(() -> source().equals(renamed));
    fx(pane::flush).toCompletableFuture().get();
    step("Renamed htmlViewer → deliveryViewer, including its reference; exact Undo and Redo");
  }
}
