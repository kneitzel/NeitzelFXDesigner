package qualification;

import static qualification.WorkflowProbe.*;

import com.intellij.openapi.fileEditor.FileEditorManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.LocalFileSystem;
import de.neitzel.fxdesigner.workflow.DesignerWorkflow.Example;
import java.nio.file.*;
import java.util.List;
import java.util.concurrent.TimeUnit;
import javafx.embed.swing.SwingFXUtils;
import javafx.scene.control.*;
import javafx.scene.image.ImageView;
import javax.imageio.ImageIO;

/** Edits the real chip template and opens both child resources and the archive window. */
public final class DocumentTabsWorkflowProbe extends FormWorkflowProbe {

  /** Creates an instance of {@code DocumentTabsWorkflowProbe}. */
  public DocumentTabsWorkflowProbe() {}
  /** {@inheritDoc} */
  @Override
  void verify(Project project) throws Exception {
    edit(project, "DocumentTag", "TagChip #chip", "style", "-fx-background-color: #f2d58a;");
    edit(
        project,
        "DocumentDetails",
        "AutoCompleteTextField #input",
        "promptText",
        "Belegtag wählen");
    qualify("details-invoice", "details-delivery", "details-readonly", "details-busy");
    open(project, "HtmlDocument");
    qualify("html-invoice", "html-delivery");
    open(project, "ArchiveWindow");
    qualify("archive-window-documents");
    var ids = fx(this::available);
    if (!ids.contains("archive-window-media"))
      throw new AssertionError("Missing media example: " + ids);
    try {
      awaitExamples(List.of("missing-required-example"));
      throw new AssertionError("Missing descriptor was accepted");
    } catch (IllegalStateException expected) {
      String diagnostic = expected.getMessage();
      if (!diagnostic.contains(
          "ArchiveWindow.fxml · required [missing-required-example] · available " + ids))
        throw expected;
      step(diagnostic);
    }
    Files.writeString(output.resolve("SUCCESS.txt"), Files.readString(output.resolve("steps.txt")));
  }

  /**
   * Opens the requested fixture view or preview session.
   *
   * @param project project owning the resources
   * @param form identifier or source of the form under test
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private void open(Project project, String form) throws Exception {
    var path =
        Path.of(project.getBasePath(), "src/main/resources/de/neitzel/archiver/ui", form + ".fxml");
    file = edt(() -> LocalFileSystem.getInstance().refreshAndFindFileByNioFile(path));
    pane = openDesigner(project, file);
    fx(pane::flush).toCompletableFuture().get(10, TimeUnit.SECONDS);
    step("Opened " + form + ".fxml in Neitzel Designer");
  }

  /**
   * Applies the requested edit and observes the resulting state.
   *
   * @param project project owning the resources
   * @param form identifier or source of the form under test
   * @param control control referenced by the declaration
   * @param property property addressed on the selected object
   * @param value value supplied to the operation
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private void edit(Project project, String form, String control, String property, String value)
      throws Exception {
    open(project, form);
    controls(true);
    choose("form-control", control);
    set(property, value, value);
    click(pane, "Save");
    await(() -> Files.readString(Path.of(file.getPath())).contains(value));
    edt(
        () -> {
          FileEditorManager.getInstance(project).closeFile(file);
          return null;
        });
    open(project, form);
    if (!source().contains(value)) throw new AssertionError(form + " lost " + property);
    step("Saved and reopened " + control + "." + property + " = " + value);
  }

  /**
   * Tests whether the requested editor action or example is available.
   *
   * @return matching text entries for document tabs workflow probe
   */
  private List<String> available() {
    return ((ComboBox<?>) pane.lookup("#preview-example"))
        .getItems().stream().map(Example.class::cast).map(Example::id).toList();
  }

  /**
   * Reads the current state reported by the running fixture.
   *
   * @return state associated with the current operation
   */
  private String state() {
    return ((Label) pane.lookup("#preview-state")).getText();
  }

  /**
   * Reports the failed verification and captures its cause.
   *
   * @return whether the failed condition holds
   */
  private boolean failed() {
    String state = state();
    return state.startsWith("Preview failed")
        || state.startsWith("Preview blocked")
        || state.startsWith("Preview unavailable")
        || state.contains("correct the build");
  }

  /**
   * Reads the diagnostic currently presented by the editor.
   *
   * @param required features the peer must provide
   * @return problem and source location reported to the user
   */
  private String diagnostic(List<String> required) {
    return file.getName()
        + " · required "
        + required
        + " · available "
        + available()
        + " · "
        + state();
  }

  /**
   * Waits until discovery has populated the preview example choices.
   *
   * @param required features the peer must provide
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private void awaitExamples(List<String> required) throws Exception {
    try {
      // Discovery publishes the complete list at once. Additional providers may extend it.
      await(
          () ->
              fx(
                  () ->
                      failed()
                          || state().contains("register an example")
                          || !state().startsWith("Building") && !available().isEmpty()));
    } catch (AssertionError timeout) {
      throw new AssertionError(fx(() -> diagnostic(required)), timeout);
    }
    if (!fx(() -> !failed() && available().containsAll(required)))
      throw new IllegalStateException(fx(() -> diagnostic(required)));
  }

  /**
   * Runs the checks required for the selected document scenario.
   *
   * @param examples available application preview examples
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private void qualify(String... examples) throws Exception {
    var required = List.of(examples);
    click(pane, "Form preview");
    click(pane, "Build and Refresh");
    awaitExamples(required);
    step(file.getName() + " · available " + fx(this::available));
    for (String id : required) preview(id);
  }

  /**
   * Opens or inspects the target preview for the selected fixture.
   *
   * @param id identifier used to locate the requested entry
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private void preview(String id) throws Exception {
    String label =
        fx(
            () -> {
              var choices = (ComboBox<Example>) pane.lookup("#preview-example");
              var selected =
                  choices.getItems().stream()
                      .filter(example -> example.id().equals(id))
                      .findFirst()
                      .orElseThrow(() -> new IllegalStateException(diagnostic(List.of(id))));
              choices.getSelectionModel().select(selected);
              return selected.label();
            });
    try {
      await(
          () ->
              fx(
                  () ->
                      failed()
                          || ((ImageView) pane.lookup("#full-preview-image")).getImage() != null
                              && state().contains(label)));
    } catch (AssertionError timeout) {
      throw new AssertionError(fx(() -> diagnostic(List.of(id))), timeout);
    }
    if (fx(this::failed)) throw new AssertionError(fx(() -> diagnostic(List.of(id))));
    fx(
        () -> {
          var frame = ((ImageView) pane.lookup("#full-preview-image")).getImage();
          ImageIO.write(
              SwingFXUtils.fromFXImage(frame, null), "png", output.resolve(id + ".png").toFile());
          if (id.equals("archive-window-documents"))
            ImageIO.write(
                SwingFXUtils.fromFXImage(pane.snapshot(null, null), null),
                "png",
                output.resolve("intellij.png").toFile());
          return null;
        });
    Files.writeString(output.resolve("document-attempt"), id);
    click(pane, "Interactive preview");
    var result = "result-" + id;
    awaitTarget(result);
    step(Files.readString(output.resolve(result)));
    click(pane, "Stop preview");
  }
}
