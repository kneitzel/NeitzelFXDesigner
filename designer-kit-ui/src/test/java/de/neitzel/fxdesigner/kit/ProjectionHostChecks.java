package de.neitzel.fxdesigner.kit;

import com.oracle.javafx.scenebuilder.kit.fxom.*;
import de.neitzel.fxdesigner.contracts.*;
import de.neitzel.fxdesigner.host.DocumentSession;
import java.util.*;
import java.util.concurrent.*;
import javafx.application.Platform;
import javafx.scene.control.*;

/**
 * Identical live UI/document scenarios used by native standalone and the isolated IDE companion.
 */
public final class ProjectionHostChecks {

  /** Creates the ProjectionHostChecks fixture. */
  public ProjectionHostChecks() {}

  /**
   * Runs the supplied operation on the JavaFX application thread.
   *
   * @param <T> type of value produced or consumed
   * @param task work to execute on the selected thread
   * @return value produced by the supplied operation
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static <T> T fx(Callable<T> task) throws Exception {
    var f = new CompletableFuture<T>();
    Platform.runLater(
        () -> {
          try {
            f.complete(task.call());
          } catch (Throwable e) {
            f.completeExceptionally(e);
          }
        });
    return f.get(15, TimeUnit.SECONDS);
  }

  /**
   * Waits for the observed condition within the test's deadline.
   *
   * @param test condition to await or fixture used for this check
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static void await(Callable<Boolean> test) throws Exception {
    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(45);
    while (!test.call()) {
      if (System.nanoTime() > deadline) throw new AssertionError("Projection UI deadline");
      Thread.sleep(50);
    }
  }

  /**
   * Fails the check when its condition is false.
   *
   * @param ok whether ok applies
   * @param message message delivered to the caller
   */
  private static void check(boolean ok, String message) {
    if (!ok) throw new AssertionError(message);
  }

  /**
   * Locates the editable FXML source area in the running designer.
   *
   * @param pane running designer pane containing the controls to exercise
   * @return live source editor displayed by the host
   */
  private static TextArea source(DesignerPane pane) {
    return (TextArea) pane.lookup("#fxml-source");
  }

  /**
   * Finds the object declaration selected by the check.
   *
   * @param pane running designer pane containing the controls to exercise
   * @param id identifier used to locate the requested entry
   * @return instance whose state or signature is inspected
   */
  private static FXOMInstance object(DesignerPane pane, String id) {
    return (FXOMInstance) new FXOMFxIdIndex(pane.kit().editor().getFxomDocument()).lookup(id);
  }

  /**
   * Activates the requested control.
   *
   * @param pane running designer pane containing the controls to exercise
   * @param text text to read or replace
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static void click(DesignerPane pane, String text) throws Exception {
    fx(
        () -> {
          button(pane, text).fire();
          return null;
        });
  }

  /**
   * Locates the action in the running designer on the JavaFX application thread.
   *
   * @param pane running host pane
   * @param text label of the requested button
   * @return button whose label matches the requested action
   */
  private static Button button(DesignerPane pane, String text) {
    return pane.lookupAll(".button").stream()
        .filter(Button.class::isInstance)
        .map(Button.class::cast)
        .filter(button -> text.equals(button.getText()))
        .findFirst()
        .orElseThrow();
  }

  /**
   * Samples the displayed interactive status and its live worker in one JavaFX pulse.
   *
   * @param pane running host pane
   * @return true when the interactive draft is shown by a live target process
   */
  private static boolean interactiveRunning(DesignerPane pane) {
    long pid = pane.interactivePid();
    var status = (Label) pane.lookup("#interactive-preview-status");
    return "Interactive preview running from captured drafts".equals(status.getText())
        && pid > 0
        && ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false);
  }

  /**
   * Waits for a live interactive window and includes host diagnostics if startup fails.
   *
   * @param pane running host pane
   * @throws Exception if the JavaFX thread cannot report the worker state
   */
  private static void awaitInteractivePreview(DesignerPane pane) throws Exception {
    try {
      await(() -> fx(() -> interactiveRunning(pane)));
    } catch (AssertionError deadline) {
      String state =
          fx(
              () -> {
                var interactive = (Label) pane.lookup("#interactive-preview-status");
                var status = (Label) field(pane, "status");
                return interactive.getText() + ", PID=" + pane.interactivePid() + ", " + status.getText();
              });
      throw new AssertionError("Interactive preview was unavailable: " + state, deadline);
    }
  }

  /**
   * Replaces the current host document using its authoritative revision.
   *
   * @param document authoritative host session for the fixture FXML
   * @param text text to read or replace
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static void set(DocumentSession document, String text) throws Exception {
    var current = document.snapshot().toCompletableFuture().get();
    document
        .apply(
            new EditBatch(
                current.revision(),
                "Fixture source edit",
                List.of(new EditBatch.Replacement(0, current.text().length(), text))))
        .toCompletableFuture()
        .get();
  }

  /**
   * Dispatches the mouse gesture used by the UI check.
   *
   * @param node node being inspected or manipulated
   * @param type declared type or category
   * @param dx horizontal movement in screen coordinates
   * @param dy vertical movement in screen coordinates
   * @param down whether down applies
   */
  private static void mouse(
      javafx.scene.Node node,
      javafx.event.EventType<javafx.scene.input.MouseEvent> type,
      double dx,
      double dy,
      boolean down) {
    mouse(node, type, dx, dy, down, node);
  }

  /**
   * Dispatches the mouse gesture used by the UI check.
   *
   * @param node node being inspected or manipulated
   * @param type declared type or category
   * @param dx horizontal movement in screen coordinates
   * @param dy vertical movement in screen coordinates
   * @param down whether down applies
   * @param receiver instance receiving the reflected method invocation
   */
  private static void mouse(
      javafx.scene.Node node,
      javafx.event.EventType<javafx.scene.input.MouseEvent> type,
      double dx,
      double dy,
      boolean down,
      javafx.scene.Node receiver) {
    var p =
        node.localToScene(
            node.getBoundsInLocal().getCenterX(), node.getBoundsInLocal().getCenterY(), true);
    var screen =
        node.localToScreen(
            node.getBoundsInLocal().getCenterX(), node.getBoundsInLocal().getCenterY());
    receiver.fireEvent(
        new javafx.scene.input.MouseEvent(
            type,
            p.getX() + dx,
            p.getY() + dy,
            screen.getX() + dx,
            screen.getY() + dy,
            javafx.scene.input.MouseButton.PRIMARY,
            1,
            false,
            false,
            false,
            false,
            down,
            false,
            false,
            false,
            false,
            type != javafx.scene.input.MouseEvent.MOUSE_DRAGGED,
            new javafx.scene.input.PickResult(node, p.getX() + dx, p.getY() + dy)));
  }

  /**
   * Resizes the host workspace before checking its layout.
   *
   * @param pane running designer pane containing the controls to exercise
   * @throws Exception if the fixture cannot be prepared or executed
   */
  public static void resizeWorkspace(DesignerPane pane) throws Exception {
    click(pane, "Split");
    fx(
        () -> {
          pane.applyCss();
          pane.layout();
          var views = (SplitPane) pane.lookup("#designer-view-split");
          var canvas = (SplitPane) pane.lookup("#designer-canvas-split");
          var workspace = (SplitPane) pane.lookup("#designer-workspace-split");
          dragDivider(pane, views, 0, 36);
          dragDivider(pane, canvas, 0, 36);
          dragDivider(pane, canvas, 1, -36);
          dragDivider(pane, workspace, 0, -36);
          dragDivider(pane, workspace, 1, -36);
          return null;
        });
    System.out.println("PASS mouse resizing of source, canvas, hierarchy, inspector, tools and output");
  }

  /**
   * Moves a workspace divider using a mouse drag.
   *
   * @param pane running designer pane containing the controls to exercise
   * @param split divider or branch selected for adjustment
   * @param index zero-based position in the selection
   * @param distance distance to move the selected fixture control
   */
  private static void dragDivider(DesignerPane pane, SplitPane split, int index, double distance) {
    boolean vertical = split.getOrientation() == javafx.geometry.Orientation.VERTICAL;
    var dividers =
        split.getChildrenUnmodifiable().stream()
            .filter(child -> child.getStyleClass().contains("split-pane-divider"))
            .sorted(
                Comparator.comparingDouble(
                    child ->
                        vertical
                            ? child.getBoundsInParent().getMinY()
                            : child.getBoundsInParent().getMinX()))
            .toList();
    var divider = dividers.get(index);
    var item = split.getItems().get(index);
    double before = vertical ? item.getLayoutBounds().getHeight() : item.getLayoutBounds().getWidth();
    double[] positions = split.getDividerPositions();
    double dx = vertical ? 0 : distance;
    double dy = vertical ? distance : 0;
    mouse(divider, javafx.scene.input.MouseEvent.MOUSE_PRESSED, 0, 0, true);
    mouse(divider, javafx.scene.input.MouseEvent.MOUSE_DRAGGED, dx, dy, true);
    mouse(divider, javafx.scene.input.MouseEvent.MOUSE_RELEASED, dx, dy, false);
    pane.layout();
    double after = vertical ? item.getLayoutBounds().getHeight() : item.getLayoutBounds().getWidth();
    check((after - before) * Math.signum(distance) > 12, split.getId() + " divider did not resize the pane");
    split.setDividerPositions(positions);
    pane.layout();
  }

  /**
   * Verifies that selecting a component exposes its properties, then expands the inspector.
   *
   * @param pane running designer pane containing the controls to exercise
   * @param id identifier used to locate the requested entry
   * @throws Exception if the fixture cannot be prepared or executed
   */
  public static void openComponentProperties(DesignerPane pane, String id) throws Exception {
    var propertyScroll = fx(
        () -> {
          var inspector = pane.lookup("#designer-inspector-sections");
          var properties = (TitledPane) inspector.lookup("#component-properties");
          var selection = pane.kit().editor().getSelection();
          selection.select(object(pane, "name"));
          check(
              !properties.isVisible() && !properties.isManaged(),
              "Component properties shown for a standard control");
          selection.select(object(pane, id));
          check(properties.isVisible() && properties.isManaged(), "Component properties missing");
          properties.setExpanded(true);
          pane.applyCss();
          pane.layout();
          var workspace = (SplitPane) pane.lookup("#designer-workspace-split");
          var tools = (ScrollPane) workspace.getItems().get(1);
          var toolSections = (javafx.scene.layout.VBox) tools.getContent();
          check(
              "form-controls-inspector".equals(toolSections.getChildren().getFirst().getId()),
              "Form controls must be the first section in the tool area");
          return (ScrollPane) properties.getContent();
        });
    await(() -> fx(() -> propertyScroll.getViewportBounds().getHeight() >= 80));
  }

  /**
   * Drags the native resize handle and verifies that only the selected component's dimensions change in source.
   *
   * @param pane running designer pane containing the controls to exercise
   * @param document authoritative host session for the fixture FXML
   * @throws Exception if the fixture cannot be prepared or executed
   */
  public static void resizeCorner(DesignerPane pane, DocumentSession document) throws Exception {
    String before = document.snapshot().toCompletableFuture().get().text();
    fx(
        () -> {
          pane.kit().editor().getSelection().select(object(pane, "second"));
          pane.applyCss();
          pane.layout();
          return null;
        });
    Thread.sleep(150);
    double initialWidth =
        fx(() -> ((SnapshotRegion) object(pane, "second").getSceneGraphObject()).getWidth());
    double initialHeight =
        fx(() -> ((SnapshotRegion) object(pane, "second").getSceneGraphObject()).getHeight());
    fx(
        () -> {
          var handles = pane.content().lookupHandles(object(pane, "second"));
          check(
              handles
                  instanceof
                  com.oracle.javafx.scenebuilder.kit.editor.panel.content.driver.handles
                          .AbstractGenericHandles<
                      ?>,
              "Native resize handles missing");
          var handle =
              ((com.oracle.javafx.scenebuilder.kit.editor.panel.content.driver.handles
                              .AbstractGenericHandles<
                          ?>)
                      handles)
                  .getHandleNode(
                      com.oracle.javafx.scenebuilder.kit.editor.panel.content.util.CardinalPoint
                          .SE);
          mouse(handle, javafx.scene.input.MouseEvent.MOUSE_PRESSED, 0, 0, true);
          mouse(handle, javafx.scene.input.MouseEvent.DRAG_DETECTED, 20, 15, true);
          mouse(handle, javafx.scene.input.MouseEvent.MOUSE_DRAGGED, 20, 15, true);
          mouse(handle, javafx.scene.input.MouseEvent.MOUSE_RELEASED, 20, 15, false);
          return null;
        });
    await(() -> !document.snapshot().toCompletableFuture().get().text().equals(before));
    String resized = document.snapshot().toCompletableFuture().get().text();
    check(
        resized.contains("prefHeight=") && resized.contains("Card"),
        "Resize must preserve real Component declaration");
    var parser = javax.xml.parsers.DocumentBuilderFactory.newInstance();
    parser.setNamespaceAware(true);
    parser.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
    var resizedXml =
        parser
            .newDocumentBuilder()
            .parse(new org.xml.sax.InputSource(new java.io.StringReader(resized)));
    var resizedNodes = resizedXml.getElementsByTagName("*");
    org.w3c.dom.Element resizedCard = null;
    for (int i = 0; i < resizedNodes.getLength(); i++) {
      var candidate = (org.w3c.dom.Element) resizedNodes.item(i);
      if (candidate.getAttributeNS("http://javafx.com/fxml/1", "id").equals("second"))
        resizedCard = candidate;
    }
    String storedHeight = resizedCard.getAttribute("prefHeight");
    check(
        !storedHeight.isBlank() && Double.parseDouble(storedHeight) > initialHeight,
        "Corner resize lost height: before="
            + initialHeight
            + " stored="
            + storedHeight
            + " source="
            + resized);
    String storedWidth = resizedCard.getAttribute("prefWidth");
    check(
        !storedWidth.isBlank() && Double.parseDouble(storedWidth) > initialWidth,
        "Corner resize lost width: before=" + initialWidth + " stored=" + storedWidth);
    await(
        () ->
            fx(
                () ->
                    source(pane).getText().equals(resized)
                        && ((SnapshotRegion) object(pane, "second").getSceneGraphObject())
                                .getHeight()
                            > initialHeight));
    click(pane, "Undo");
    await(() -> document.snapshot().toCompletableFuture().get().text().equals(before));
    await(() -> fx(() -> source(pane).getText().equals(before)));
    click(pane, "Redo");
    await(() -> document.snapshot().toCompletableFuture().get().text().equals(resized));
    await(() -> fx(() -> source(pane).getText().equals(resized)));
    click(pane, "Undo");
    await(() -> document.snapshot().toCompletableFuture().get().text().equals(before));
    await(() -> fx(() -> source(pane).getText().equals(before)));
  }

  /**
   * Selects the binding tab used by this verification.
   *
   * @param pane running designer pane containing the controls to exercise
   * @param name name used for lookup or display
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static void bindingTab(DesignerPane pane, String name) throws Exception {
    fx(
        () -> {
          pane.lookupAll(".tab-pane").stream()
              .filter(n -> n instanceof TabPane)
              .map(n -> (TabPane) n)
              .forEach(
                  t ->
                      t.getTabs().stream()
                          .filter(tab -> tab.getText().equals(name))
                          .findFirst()
                          .ifPresent(tab -> t.getSelectionModel().select(tab)));
          return null;
        });
  }

  /**
   * Enters a value in the named direct-binding text field.
   *
   * @param pane running designer pane containing the controls to exercise
   * @param field field addressed by the declaration
   * @param value text to enter in the specified inspector field
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static void directField(DesignerPane pane, String field, String value) throws Exception {
    fx(
        () -> {
          ((TextField) pane.lookup("#direct-" + field)).setText(value);
          return null;
        });
  }

  /**
   * Selects the direct declaration in the binding inspector.
   *
   * @param pane running designer pane containing the controls to exercise
   * @param control control referenced by the declaration
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static void selectDirect(DesignerPane pane, String control) throws Exception {
    fx(
        () -> {
          var list = (ListView<Object>) pane.lookup("#direct-bindings");
          list.getSelectionModel()
              .select(
                  list.getItems().stream()
                      .filter(e -> e.toString().startsWith(control + "."))
                      .findFirst()
                      .orElseThrow());
          return null;
        });
  }

  // The live IDE probe uses a separate plugin loader: assert exported UI and XML, not internals.
  /**
   * Reads the direct binding declarations from the fixture source.
   *
   * @param text text to read or replace
   * @return the direct binding declarations from the fixture source
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static List<org.w3c.dom.Element> directDeclarations(String text) throws Exception {
    var factory = javax.xml.parsers.DocumentBuilderFactory.newInstance();
    factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
    var parsed =
        factory
            .newDocumentBuilder()
            .parse(new org.xml.sax.InputSource(new java.io.StringReader(text)));
    var nodes = parsed.getElementsByTagName("*");
    var result = new ArrayList<org.w3c.dom.Element>();
    for (int i = 0; i < nodes.getLength(); i++) {
      var element = (org.w3c.dom.Element) nodes.item(i);
      if (Set.of("DirectBinding", "de.neitzel.fx.view.DirectBinding")
          .contains(element.getTagName())) result.add(element);
    }
    return result;
  }

  /**
   * Reads the authoritative host document after an editor action.
   *
   * @param doc document session
   * @return the authoritative host document after an editor action
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static String documentText(DocumentSession doc) throws Exception {
    return doc.snapshot().toCompletableFuture().get().text();
  }

  /**
   * Reads the validation status shown by the binding inspector.
   *
   * @param pane running designer pane containing the controls to exercise
   * @param text text to read or replace
   * @return whether the binding status condition holds
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static boolean bindingStatus(DesignerPane pane, String text) throws Exception {
    return fx(() -> ((Label) pane.lookup("#direct-status")).getText().contains(text));
  }

  /**
   * Checks target converter discovery, preview diagnostics, and source preservation when editing the converter.
   *
   * @param pane running designer pane containing the controls to exercise
   * @param document authoritative host session for the fixture FXML
   * @param full complete fixture FXML used as the reference text for source-preserving edits
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static void converterEdits(DesignerPane pane, DocumentSession document, String full)
      throws Exception {
    bindingTab(pane, "Direct bindings");
    selectDirect(pane, "rankInput");
    click(pane, "Find Converters / Validate");
    await(() -> fx(() -> !((ComboBox<?>) pane.lookup("#direct-converters")).getItems().isEmpty()));
    check(
        fx(
            () ->
                ((TextField) pane.lookup("#direct-converter"))
                    .getText()
                    .equals("fixture.components.RankConverter")),
        "Existing Converter changed");
    check(documentText(document).equals(full), "Validation altered source");
    directField(pane, "converter", "");
    click(pane, "Apply binding");
    await(() -> !documentText(document).equals(full));
    String invalid = documentText(document);
    await(() -> fx(() -> source(pane).getText().equals(invalid)));
    click(pane, "Render drafts");
    await(() -> bindingStatus(pane, "Incompatible value types"));
    await(
        () ->
            fx(
                () ->
                    pane.lookupAll(".label").stream()
                        .anyMatch(
                            n ->
                                n instanceof Label l
                                    && l.getText() != null
                                    && l.getText().startsWith("Preview blocked:"))));
    selectDirect(pane, "rankInput");
    click(pane, "Find Converters / Validate");
    await(
        () ->
            fx(
                () ->
                    ((TextField) pane.lookup("#direct-converter"))
                        .getText()
                        .equals("fixture.components.RankConverter")));
    check(documentText(document).equals(invalid), "Proposal applied without review");
    click(pane, "Apply binding");
    await(() -> !documentText(document).equals(invalid));
    String repaired = documentText(document);
    click(pane, "Undo");
    await(() -> documentText(document).equals(invalid));
    click(pane, "Redo");
    await(() -> documentText(document).equals(repaired));
    await(() -> fx(() -> source(pane).getText().equals(repaired)));
    selectDirect(pane, "rankInput");
    directField(pane, "converter", "fixture.components.LegacyRankConverter");
    click(pane, "Apply binding");
    await(() -> documentText(document).contains("LegacyRankConverter"));
    await(() -> fx(() -> source(pane).getText().contains("LegacyRankConverter")));
    selectDirect(pane, "rankInput");
    click(pane, "Find Converters / Validate");
    await(() -> bindingStatus(pane, "WARNING rankInput.text"));
    check(
        fx(
            () ->
                ((TextField) pane.lookup("#direct-converter"))
                    .getText()
                    .equals("fixture.components.LegacyRankConverter")),
        "Unverified explicit Converter replaced");
    set(document, full);
    await(() -> fx(() -> source(pane).getText().equals(full)));
    click(pane, "New binding");
    directField(pane, "control", "action");
    directField(pane, "property", "text");
    directField(pane, "path", "name");
    click(pane, "Find Converters / Validate");
    await(() -> fx(() -> ((ComboBox<?>) pane.lookup("#direct-converters")).getItems().size() > 1));
    check(
        fx(() -> ((TextField) pane.lookup("#direct-converter")).getText().isEmpty()),
        "Ambiguous candidates silently selected");
    check(documentText(document).equals(full), "Converter browsing altered source");
  }

  /**
   * Creates, edits and removes a direct binding through the inspector and verifies saved FXML and history.
   *
   * @param pane running designer pane containing the controls to exercise
   * @param document authoritative host session for the fixture FXML
   * @param full complete fixture FXML used as the reference text for source-preserving edits
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static void directBindingEdits(DesignerPane pane, DocumentSession document, String full)
      throws Exception {
    bindingTab(pane, "Direct bindings");
    click(pane, "New binding");
    directField(pane, "control", "action");
    directField(pane, "property", "text");
    directField(pane, "path", "name");
    fx(
        () -> {
          ((ComboBox<String>) pane.lookup("#direct-direction")).setValue("view");
          return null;
        });
    click(pane, "Apply binding");
    await(() -> !documentText(document).equals(full));
    String created = documentText(document);
    check(
        directDeclarations(created).stream()
            .anyMatch(
                e ->
                    e.getAttribute("control").equals("action")
                        && e.getAttribute("path").equals("name")),
        "Create binding failed");
    click(pane, "Undo");
    await(() -> documentText(document).equals(full));
    click(pane, "Redo");
    await(() -> documentText(document).equals(created));
    await(() -> fx(() -> source(pane).getText().equals(created)));
    selectDirect(pane, "action");
    directField(pane, "path", "home.street");
    click(pane, "Apply binding");
    String changed =
        created.replace(
            "path=\"name\" direction=\"view\"", "path=\"home.street\" direction=\"view\"");
    await(() -> documentText(document).equals(changed));
    click(pane, "Undo");
    await(() -> documentText(document).equals(created));
    click(pane, "Redo");
    await(() -> documentText(document).equals(changed));
    await(() -> fx(() -> source(pane).getText().equals(changed)));
    document
        .save(document.snapshot().toCompletableFuture().get().revision())
        .toCompletableFuture()
        .get();
    check(
        java.nio.file.Files.readString(
                java.nio.file.Path.of(document.snapshot().toCompletableFuture().get().document()))
            .equals(changed),
        "Binding save changed source");
    click(pane, "Render drafts");
    await(
        () ->
            fx(
                () ->
                    object(pane, "home").getSceneGraphObject() instanceof SnapshotRegion r
                        && r.image() != null
                        && r.statusText().equals("Target runtime")));
    selectDirect(pane, "action");
    click(pane, "Remove binding");
    await(() -> !documentText(document).equals(changed));
    String removed = documentText(document);
    check(
        directDeclarations(removed).stream()
            .noneMatch(e -> e.getAttribute("control").equals("action")),
        "Remove binding failed");
    click(pane, "Undo");
    await(() -> documentText(document).equals(changed));
    click(pane, "Redo");
    await(() -> documentText(document).equals(removed));
    await(() -> fx(() -> source(pane).getText().equals(removed)));
    // Conflicting creation requires explicit replacement and remains one history entry.
    click(pane, "New binding");
    directField(pane, "control", "rankInput");
    directField(pane, "property", "text");
    directField(pane, "path", "name");
    fx(
        () -> {
          ((ComboBox<String>) pane.lookup("#direct-direction")).setValue("view");
          return null;
        });
    click(pane, "Apply binding");
    check(documentText(document).equals(removed), "Conflict silently overwrote a binding");
    fx(
        () -> {
          ((CheckBox) pane.lookup("#direct-replace")).setSelected(true);
          return null;
        });
    click(pane, "Apply binding");
    await(() -> !documentText(document).equals(removed));
    String replaced = documentText(document);
    var rank =
        directDeclarations(replaced).stream()
            .filter(e -> e.getAttribute("control").equals("rankInput"))
            .toList();
    check(
        rank.size() == 1 && rank.getFirst().getAttribute("path").equals("name"),
        "Explicit replace failed");
    click(pane, "Undo");
    await(() -> documentText(document).equals(removed));
    click(pane, "Redo");
    await(() -> documentText(document).equals(replaced));
    await(() -> fx(() -> source(pane).getText().equals(replaced)));
    selectDirect(pane, "rankInput");
    directField(pane, "path", "invalid path");
    click(pane, "Apply binding");
    await(() -> documentText(document).contains("path=\"invalid path\""));
    String invalid = documentText(document);
    await(() -> fx(() -> source(pane).getText().equals(invalid)));
    document
        .save(document.snapshot().toCompletableFuture().get().revision())
        .toCompletableFuture()
        .get();
    check(
        java.nio.file.Files.readString(
                java.nio.file.Path.of(document.snapshot().toCompletableFuture().get().document()))
            .equals(invalid),
        "Invalid binding could not be saved");
    click(pane, "Render drafts");
    await(
        () ->
            fx(
                () ->
                    pane.lookupAll(".label").stream()
                        .anyMatch(
                            n ->
                                n instanceof Label l
                                    && l.getText() != null
                                    && l.getText().startsWith("Preview blocked:"))));
    click(pane, "Undo");
    await(() -> documentText(document).equals(replaced));
    set(document, full);
    await(() -> fx(() -> source(pane).getText().equals(full)));
  }

  /**
   * Enters a value in the named computed-binding text field.
   *
   * @param pane running designer pane containing the controls to exercise
   * @param field field addressed by the declaration
   * @param value text to enter in the specified inspector field
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static void computedField(DesignerPane pane, String field, String value)
      throws Exception {
    fx(
        () -> {
          ((TextField) pane.lookup("#computed-" + field)).setText(value);
          return null;
        });
  }

  /**
   * Selects the computed declaration in the binding inspector.
   *
   * @param pane running designer pane containing the controls to exercise
   * @param control control referenced by the declaration
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static void selectComputed(DesignerPane pane, String control) throws Exception {
    fx(
        () -> {
          var list = (ListView<Object>) pane.lookup("#computed-bindings");
          list.getSelectionModel()
              .select(
                  list.getItems().stream()
                      .filter(e -> e.toString().startsWith(control + "."))
                      .findFirst()
                      .orElseThrow());
          return null;
        });
  }

  /**
   * Checks method discovery and authors a computed binding against the fixture model.
   *
   * @param pane running designer pane containing the controls to exercise
   * @param document authoritative host session for the fixture FXML
   * @param full complete fixture FXML used as the reference text for source-preserving edits
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static void computedBindingEdits(DesignerPane pane, DocumentSession document, String full)
      throws Exception {
    bindingTab(pane, "Computed bindings");
    click(pane, "New Computed binding");
    computedField(pane, "control", "action");
    computedField(pane, "property", "text");
    click(pane, "Find methods / Validate");
    await(() -> fx(() -> !((ComboBox<?>) pane.lookup("#computed-sources")).getItems().isEmpty()));
    fx(
        () -> {
          var methods =
              (ComboBox<de.neitzel.fxdesigner.protocol.BindingMetadata.Computed>)
                  pane.lookup("#computed-sources");
          var greeting =
              methods.getItems().stream()
                  .filter(m -> m.method().equals("#greeting"))
                  .findFirst()
                  .orElseThrow();
          check(greeting.status().equals("COMPATIBLE"), "Computed method type comparison failed");
          methods.setValue(greeting);
          return null;
        });
    check(documentText(document).equals(full), "Method choice changed source before Apply");
    click(pane, "Apply Computed binding");
    await(() -> !documentText(document).equals(full));
    String created = documentText(document);
    check(
        created.contains(
            "ComputedBinding control=\"action\" property=\"text\" method=\"#greeting\""),
        "Computed creation failed");
    click(pane, "Undo");
    await(() -> documentText(document).equals(full));
    click(pane, "Redo");
    await(() -> documentText(document).equals(created));
    await(() -> fx(() -> source(pane).getText().equals(created)));
    selectComputed(pane, "action");
    computedField(pane, "property", "accessibleText");
    computedField(pane, "method", "greeting");
    click(pane, "Apply Computed binding");
    String changed =
        created.replace(
            "property=\"text\" method=\"#greeting\"",
            "property=\"accessibleText\" method=\"greeting\"");
    await(() -> documentText(document).equals(changed));
    click(pane, "Undo");
    await(() -> documentText(document).equals(created));
    click(pane, "Redo");
    await(() -> documentText(document).equals(changed));
    await(() -> fx(() -> source(pane).getText().equals(changed)));
    document
        .save(document.snapshot().toCompletableFuture().get().revision())
        .toCompletableFuture()
        .get();
    check(
        java.nio.file.Files.readString(
                java.nio.file.Path.of(document.snapshot().toCompletableFuture().get().document()))
            .equals(changed),
        "Computed save changed source");
    click(pane, "Render drafts");
    await(
        () ->
            fx(
                () ->
                    object(pane, "home").getSceneGraphObject() instanceof SnapshotRegion r
                        && r.image() != null
                        && r.statusText().equals("Target runtime")));
    selectComputed(pane, "action");
    click(pane, "Remove Computed binding");
    await(() -> !documentText(document).equals(changed));
    String removed = documentText(document);
    check(!removed.contains("ComputedBinding"), "Computed removal failed");
    click(pane, "Undo");
    await(() -> documentText(document).equals(changed));
    click(pane, "Redo");
    await(() -> documentText(document).equals(removed));
    await(() -> fx(() -> source(pane).getText().equals(removed)));
    click(pane, "New Computed binding");
    computedField(pane, "control", "rankInput");
    computedField(pane, "property", "text");
    computedField(pane, "method", "#greeting");
    click(pane, "Apply Computed binding");
    await(
        () ->
            fx(
                () ->
                    ((Label) pane.lookup("#computed-status"))
                        .getText()
                        .contains("Replace conflicting bindings")));
    check(documentText(document).equals(removed), "Computed silently replaced Direct binding");
    fx(
        () -> {
          ((CheckBox) pane.lookup("#computed-replace")).setSelected(true);
          return null;
        });
    click(pane, "Apply Computed binding");
    await(() -> !documentText(document).equals(removed));
    String replaced = documentText(document);
    check(
        directDeclarations(replaced).stream()
            .noneMatch(e -> e.getAttribute("control").equals("rankInput")),
        "Computed replacement retained Direct conflict");
    click(pane, "Undo");
    await(() -> documentText(document).equals(removed));
    click(pane, "Redo");
    await(() -> documentText(document).equals(replaced));
    await(() -> fx(() -> source(pane).getText().equals(replaced)));
    selectComputed(pane, "rankInput");
    computedField(pane, "method", "#invalidComputed");
    click(pane, "Apply Computed binding");
    await(() -> documentText(document).contains("method=\"#invalidComputed\""));
    String invalid = documentText(document);
    document
        .save(document.snapshot().toCompletableFuture().get().revision())
        .toCompletableFuture()
        .get();
    click(pane, "Render drafts");
    await(
        () ->
            fx(
                () ->
                    pane.lookupAll(".label").stream()
                        .anyMatch(
                            n ->
                                n instanceof Label l
                                    && l.getText() != null
                                    && l.getText().startsWith("Preview blocked:"))));
    check(
        java.nio.file.Files.readString(
                java.nio.file.Path.of(document.snapshot().toCompletableFuture().get().document()))
            .equals(invalid),
        "Invalid Computed draft not saved");
    click(pane, "Undo");
    await(() -> documentText(document).equals(replaced));
    click(pane, "Redo");
    await(() -> documentText(document).equals(invalid));
    set(document, full);
    await(() -> fx(() -> source(pane).getText().equals(full)));
  }

  /**
   * Enters a value in the named repeat-binding text field.
   *
   * @param pane running designer pane containing the controls to exercise
   * @param name name used for lookup or display
   * @param value text to enter in the specified inspector field
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static void repeatField(DesignerPane pane, String name, String value) throws Exception {
    fx(
        () -> {
          ((TextField) pane.lookup("#repeat-" + name)).setText(value);
          return null;
        });
  }

  /**
   * Selects the repeat declaration in the binding inspector.
   *
   * @param pane running designer pane containing the controls to exercise
   * @param name name used for lookup or display
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static void selectRepeat(DesignerPane pane, String name) throws Exception {
    fx(
        () -> {
          var list = (ListView<Object>) pane.lookup("#repeat-bindings");
          list.getSelectionModel()
              .select(
                  list.getItems().stream()
                      .filter(e -> e.toString().startsWith(name + " ←"))
                      .findFirst()
                      .orElseThrow());
          return null;
        });
  }

  /**
   * Verifies repeat changes through document undo and redo.
   *
   * @param pane running designer pane containing the controls to exercise
   * @param document authoritative host session for the fixture FXML
   * @param before state before the source edit
   * @param after state expected after the source edit
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static void repeatHistory(
      DesignerPane pane, DocumentSession document, String before, String after) throws Exception {
    click(pane, "Undo");
    await(() -> documentText(document).equals(before));
    click(pane, "Redo");
    await(() -> documentText(document).equals(after));
    await(() -> fx(() -> source(pane).getText().equals(after)));
  }

  /**
   * Selects the requested source item in the structure inspector.
   *
   * @param pane running designer pane containing the controls to exercise
   * @param id identifier used to locate the requested entry
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static void structureSelect(DesignerPane pane, String id) throws Exception {
    fx(
        () -> {
          var list = (ListView<Object>) pane.lookup("#structure-nodes");
          if (id.isEmpty()) list.getSelectionModel().select(0);
          else
            list.getSelectionModel()
                .select(
                    list.getItems().stream()
                        .filter(e -> e.toString().startsWith(id + " :"))
                        .findFirst()
                        .orElseThrow());
          return null;
        });
  }

  /**
   * Collects the problems associated with the current source.
   *
   * @param pane running designer pane containing the controls to exercise
   * @return problems available for display or navigation
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @SuppressWarnings("unchecked")
  private static java.util.List<de.neitzel.fxdesigner.host.HostServices.Diagnostic> diagnostics(
      DesignerPane pane) throws Exception {
    return fx(
        () ->
            java.util.List.copyOf(
                ((ListView<de.neitzel.fxdesigner.host.HostServices.Diagnostic>)
                        pane.lookup("#diagnostics-list"))
                    .getItems()));
  }

  /**
   * Checks navigation from binding diagnostics into the authoritative document.
   *
   * @param pane running designer pane containing the controls to exercise
   * @param document authoritative host session for the fixture FXML
   * @param full complete fixture FXML used as the reference text for source-preserving edits
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static void diagnosticsEdits(DesignerPane pane, DocumentSession document, String full)
      throws Exception {
    String invalid = full.replace("path=\"rank\"", "path=\"diagnosticMissing\"");
    set(document, invalid);
    await(() -> fx(() -> source(pane).getText().equals(invalid)));
    bindingTab(pane, "Problems");
    click(pane, "Validate View");
    await(
        () -> diagnostics(pane).stream().anyMatch(d -> d.message().contains("diagnosticMissing")));
    var problem =
        diagnostics(pane).stream()
            .filter(d -> d.message().contains("diagnosticMissing"))
            .findFirst()
            .orElseThrow();
    int offset = problem.location().orElseThrow().offset();
    check(
        invalid.substring(offset).startsWith("<DirectBinding"),
        "Diagnostic did not locate authoritative binding declaration");
    fx(
        () -> {
          ((ListView<de.neitzel.fxdesigner.host.HostServices.Diagnostic>)
                  pane.lookup("#diagnostics-list"))
              .getSelectionModel()
              .select(problem);
          return null;
        });
    click(pane, "Go to FXML");
    await(() -> fx(() -> source(pane).getCaretPosition() == offset));
    check(documentText(document).equals(invalid), "Diagnostic navigation mutated source");
    set(document, full);
    await(() -> fx(() -> source(pane).getText().equals(full)));
    await(
        () -> diagnostics(pane).stream().noneMatch(d -> d.message().contains("diagnosticMissing")));
    repeatHistory(pane, document, invalid, full);
    bindingTab(pane, "Problems");
    click(pane, "Validate View");
    await(
        () ->
            fx(
                () ->
                    ((Label) pane.lookup("#diagnostics-state"))
                        .getText()
                        .startsWith("Current successful build")));
    check(
        diagnostics(pane).stream()
            .noneMatch(d -> d.severity() == de.neitzel.fxdesigner.host.HostServices.Severity.ERROR),
        "Corrected source retained error diagnostics");
    set(document, "<VBox>\n<Label>\n</VBox>");
    await(() -> diagnostics(pane).stream().anyMatch(d -> d.operation().equals("FXML")));
    set(document, full);
    await(() -> fx(() -> source(pane).getText().equals(full)));
    await(() -> diagnostics(pane).isEmpty());
    click(pane, "Split");
    System.out.println(
        "PASS shared diagnostics: authoritative binding location, source navigation, stale"
            + " withdrawal, correction, exact undo/redo and malformed FXML recovery");
  }

  /**
   * Checks that diagnostic highlighting preserves the caret and reviewed fixes edit the intended source.
   *
   * @param pane running designer pane containing the controls to exercise
   * @param document authoritative host session for the fixture FXML
   * @param full complete fixture FXML used as the reference text for source-preserving edits
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @SuppressWarnings("unchecked")
  private static void diagnosticFixes(DesignerPane pane, DocumentSession document, String full)
      throws Exception {
    String bad = full.replaceFirst("direction=\"both\"", "direction = 'bad'");
    set(document, bad);
    await(() -> fx(() -> source(pane).getText().equals(bad)));
    bindingTab(pane, "Problems");
    var issue =
        diagnostics(pane).stream()
            .filter(d -> d.message().startsWith("Invalid or missing direction:"))
            .findFirst()
            .orElseThrow();
    fx(
        () -> {
          ((ListView<de.neitzel.fxdesigner.host.HostServices.Diagnostic>)
                  pane.lookup("#diagnostics-list"))
              .getSelectionModel()
              .select(issue);
          return null;
        });
    click(pane, "Go to FXML");
    await(() -> fx(() -> !pane.lookupAll(".diagnostic-highlight").isEmpty()));
    fx(
        () -> {
          var area = source(pane);
          int caret = area.getCaretPosition();
          area.setWrapText(true);
          area.setScrollTop(100);
          area.setScrollLeft(20);
          pane.applyCss();
          pane.layout();
          check(area.getCaretPosition() == caret, "Highlighting changed caret");
          var combo =
              (ComboBox<de.neitzel.fxdesigner.host.HostServices.QuickFix>)
                  pane.lookup("#diagnostic-fixes");
          combo
              .getSelectionModel()
              .select(
                  combo.getItems().stream()
                      .filter(f -> f.label().equals("Set binding direction to both"))
                      .findFirst()
                      .orElseThrow());
          return null;
        });
    fx(
        () -> {
          pane.applyCss();
          pane.layout();
          var area = source(pane);
          var text =
              area.lookupAll(".text").stream()
                  .filter(
                      n ->
                          n instanceof javafx.scene.text.Text t
                              && t.getText().equals(area.getText()))
                  .map(n -> (javafx.scene.text.Text) n)
                  .findFirst()
                  .orElseThrow();
          for (var mark : area.lookupAll(".diagnostic-highlight")) {
            var d = (de.neitzel.fxdesigner.host.HostServices.Diagnostic) mark.getUserData();
            var range = d.range().orElseThrow();
            var shape =
                new javafx.scene.shape.Path(text.underlineShape(range.start(), range.end()));
            shape.setStrokeWidth(1.5);
            var expected = text.localToScene(shape.getBoundsInLocal());
            var actual = mark.localToScene(mark.getBoundsInLocal());
            check(
                Math.abs(expected.getMinX() - actual.getMinX()) < .5
                    && Math.abs(expected.getMinY() - actual.getMinY()) < .5
                    && Math.abs(expected.getMaxX() - actual.getMaxX()) < .5
                    && Math.abs(expected.getMaxY() - actual.getMaxY()) < .5,
                "Underline is not aligned with wrapped source glyphs: "
                    + expected
                    + " / "
                    + actual);
          }
          var image = java.nio.file.Files.createTempFile("designer-source-highlights-", ".png");
          javax.imageio.ImageIO.write(
              javafx.embed.swing.SwingFXUtils.fromFXImage(pane.snapshot(null, null), null),
              "png",
              image.toFile());
          System.out.println("Diagnostic source image: " + image);
          return null;
        });
    click(pane, "Apply diagnostic fix");
    String fixed = bad.replace("direction = 'bad'", "direction = 'both'");
    await(() -> documentText(document).equals(fixed));
    repeatHistory(pane, document, bad, fixed);
    await(
        () ->
            diagnostics(pane).stream()
                .noneMatch(d -> d.message().startsWith("Invalid or missing direction:")));
    String duplicate =
        "<de.neitzel.fx.view.DirectBinding control=\"rankInput\" property=\"text\" path=\"rank\""
            + " direction=\"view\"/>";
    String duplicated =
        full.replace("</BindingList>", "<!--keep-->" + duplicate + "</BindingList>");
    set(document, duplicated);
    await(() -> fx(() -> source(pane).getText().equals(duplicated)));
    bindingTab(pane, "Problems");
    var conflict =
        diagnostics(pane).stream()
            .filter(d -> d.message().startsWith("Duplicate binding target:"))
            .findFirst()
            .orElseThrow();
    fx(
        () -> {
          ((ListView<de.neitzel.fxdesigner.host.HostServices.Diagnostic>)
                  pane.lookup("#diagnostics-list"))
              .getSelectionModel()
              .select(conflict);
          ((ComboBox<?>) pane.lookup("#diagnostic-fixes")).getSelectionModel().selectFirst();
          return null;
        });
    click(pane, "Apply diagnostic fix");
    String removed = duplicated.replace(duplicate, "");
    await(() -> documentText(document).equals(removed));
    repeatHistory(pane, document, duplicated, removed);
    set(document, full);
    await(() -> fx(() -> source(pane).getText().equals(full)));
    fx(
        () -> {
          source(pane).setWrapText(false);
          return null;
        });
    click(pane, "Split");
    System.out.println(
        "PASS diagnostic fixes: source underlines, wrap/scroll without caret edits, explicit"
            + " direction and duplicate removal, lexical preservation and single-step Undo/Redo");
  }

  /**
   * Copies and edits FXML subtrees with their bindings, checking identifiers, source and history.
   *
   * @param pane running designer pane containing the controls to exercise
   * @param document authoritative host session for the fixture FXML
   * @param full complete fixture FXML used as the reference text for source-preserving edits
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static void structureEdits(DesignerPane pane, DocumentSession document, String full)
      throws Exception {
    String base =
        full.replace(
                "<VBox fx:id=\"visits\"/>",
                "<VBox fx:id=\"group\"><VBox fx:id=\"visits\"/><javafx.scene.control.Label"
                    + " fx:id=\"summary\" text=\"untouched\"/></VBox>")
            .replace(
                "</BindingList>",
                "<de.neitzel.fx.view.ComputedBinding control=\"summary\" property=\"text\""
                    + " method=\"#greeting\"/></BindingList>");
    set(document, base);
    await(() -> fx(() -> source(pane).getText().equals(base)));
    bindingTab(pane, "Structure");
    structureSelect(pane, "summary");
    fx(
        () -> {
          ((TextField) pane.lookup("#structure-name")).setText("renamedSummary");
          return null;
        });
    click(pane, "Rename identifier");
    String renamed =
        base.replace("fx:id=\"summary\"", "fx:id=\"renamedSummary\"")
            .replace("control=\"summary\"", "control=\"renamedSummary\"");
    await(() -> documentText(document).equals(renamed));
    repeatHistory(pane, document, base, renamed);
    structureSelect(pane, "visits");
    fx(
        () -> {
          ((TextField) pane.lookup("#structure-name")).setText("visitList");
          return null;
        });
    click(pane, "Rename identifier");
    String repeatRenamed =
        renamed
            .replace("fx:id=\"visits\"", "fx:id=\"visitList\"")
            .replace("pane=\"visits\"", "pane=\"visitList\"");
    await(() -> documentText(document).equals(repeatRenamed));
    repeatHistory(pane, document, renamed, repeatRenamed);
    structureSelect(pane, "group");
    click(pane, "Copy subtree");
    check(documentText(document).equals(repeatRenamed), "Copy mutated source");
    structureSelect(pane, "");
    click(pane, "Paste subtree");
    await(() -> !documentText(document).equals(repeatRenamed));
    String pasted = documentText(document);
    check(
        pasted.contains("fx:id=\"groupCopy\"")
            && pasted.contains("pane=\"visitListCopy\"")
            && pasted.contains("control=\"renamedSummaryCopy\""),
        "Subtree/binding IDs not copied together");
    repeatHistory(pane, document, repeatRenamed, pasted);
    structureSelect(pane, "group");
    click(pane, "Delete subtree");
    await(() -> !documentText(document).equals(pasted));
    String deleted = documentText(document);
    check(
        !deleted.contains("pane=\"visitList\"")
            && !deleted.contains("control=\"renamedSummary\"")
            && deleted.contains("pane=\"visitListCopy\""),
        "Delete did not isolate descendant target bindings");
    repeatHistory(pane, document, pasted, deleted);
    document
        .save(document.snapshot().toCompletableFuture().get().revision())
        .toCompletableFuture()
        .get();
    check(
        java.nio.file.Files.readString(
                java.nio.file.Path.of(document.snapshot().toCompletableFuture().get().document()))
            .equals(deleted),
        "Structural save changed source");
    click(pane, "Interactive preview");
    awaitInteractivePreview(pane);
    click(pane, "Stop preview");
    await(() -> pane.interactivePid() < 0);
    structureSelect(pane, "rankInput");
    click(pane, "Copy subtree");
    var file = java.nio.file.Path.of(document.snapshot().toCompletableFuture().get().document());
    var root = file.getParent();
    while (root != null
        && !java.nio.file.Files.isRegularFile(root.resolve(".neitzel-fx-designer/host.properties")))
      root = root.getParent();
    check(root != null, "Fixture host configuration absent");
    var launch =
        de.neitzel.fxdesigner.workflow.HostLaunch.load(
            root.resolve(".neitzel-fx-designer/host.properties"));
    var destination = file.resolveSibling("AddressForm.fxml");
    try (var otherDocument =
        pane.kit().host().documents().open(destination.toUri()).toCompletableFuture().get()) {
      String original = documentText(otherDocument);
      var other = fx(() -> new DesignerPane(pane.kit().host(), launch, destination));
      var stage =
          fx(
              () -> {
                var window = new javafx.stage.Stage();
                window.setScene(new javafx.scene.Scene(other, 1200, 850));
                window.show();
                return window;
              });
      try {
        await(() -> fx(() -> other.kit().editor().getFxomDocument() != null));
        bindingTab(other, "Structure");
        structureSelect(other, "");
        click(other, "Paste subtree");
        await(() -> !documentText(otherDocument).equals(original));
        String cross = documentText(otherDocument);
        check(
            cross.contains("rankInputCopy") && cross.contains("path=\"rank\""),
            "Cross-View paste lost binding payload");
        check(
            fx(
                () ->
                    ((Label) other.lookup("#structure-status"))
                        .getText()
                        .contains("Model declarations differ")),
            "Cross-View context mismatch not exposed");
        bindingTab(other, "Direct bindings");
        await(
            () ->
                fx(
                    () ->
                        ((Label) other.lookup("#direct-status"))
                            .getText()
                            .contains("Unknown or unresolved Model path: rank")));
        repeatHistory(other, otherDocument, original, cross);
        click(other, "Render drafts");
        await(
            () ->
                fx(
                    () ->
                        other.lookupAll(".label").stream()
                            .anyMatch(
                                n ->
                                    n instanceof Label l
                                        && l.getText() != null
                                        && l.getText().startsWith("Preview blocked:")
                                        && l.getText().contains("rank"))));
        set(otherDocument, original);
        await(() -> fx(() -> source(other).getText().equals(original)));
      } finally {
        fx(
            () -> {
              other.close();
              stage.close();
              return null;
            });
      }
    }
    set(document, full);
    await(() -> fx(() -> source(pane).getText().equals(full)));
    System.out.println(
        "PASS reference-safe structure: rename, subtree copy/delete, single-step exact history,"
            + " save/load, cross-View paste and destination validation");
  }

  /**
   * Enters a value in the named table inspector field.
   *
   * @param pane running designer pane containing the controls to exercise
   * @param field field addressed by the declaration
   * @param value text to enter in the specified inspector field
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static void tableField(DesignerPane pane, String field, String value) throws Exception {
    fx(
        () -> {
          ((TextField) pane.lookup("#table-" + field)).setText(value);
          return null;
        });
  }

  /**
   * Selects the table or column declaration for editing.
   *
   * @param pane running designer pane containing the controls to exercise
   * @param list list property or source container selected by the fixture
   * @param index zero-based position in the selection
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static void tableSelect(DesignerPane pane, String list, int index) throws Exception {
    fx(
        () -> {
          ((ListView<?>) pane.lookup("#table-" + list)).getSelectionModel().select(index);
          return null;
        });
  }

  /**
   * Verifies target row and attribute choices, unsaved row overlays, and preview rejection for an invalid column.
   *
   * @param pane running designer pane containing the controls to exercise
   * @param document authoritative host session for the fixture FXML
   * @param full complete fixture FXML used as the reference text for source-preserving edits
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static void tableDiscovery(DesignerPane pane, DocumentSession document, String full)
      throws Exception {
    bindingTab(pane, "Table / Columns");
    tableSelect(pane, "bindings", 0);
    click(pane, "Discover / Validate Table");
    await(() -> fx(() -> !((ComboBox<?>) pane.lookup("#table-attributes")).getItems().isEmpty()));
    check(
        fx(
            () ->
                ((Label) pane.lookup("#table-status"))
                    .getText()
                    .contains("matches direct bindings")),
        "Declared Row alignment missing");
    fx(
        () -> {
          var rows =
              (ComboBox<de.neitzel.fxdesigner.protocol.BindingMetadata.RepeatOption>)
                  pane.lookup("#table-rows");
          check(
              rows.getItems().stream()
                  .anyMatch(
                      c ->
                          c.name().equals("fixture.components.VisitRow")
                              && c.status().equals("COMPATIBLE")),
              "Compatible Row absent");
          check(
              rows.getItems().stream()
                  .anyMatch(
                      c ->
                          c.name().equals("fixture.components.WrongRepeatCard")
                              && c.status().equals("INCOMPATIBLE")),
              "Wrong Model Row accepted");
          check(
              ((TextField) pane.lookup("#table-row"))
                  .getText()
                  .equals("fixture.components.VisitRow"),
              "Discovery replaced explicit Row");
          var attrs =
              (ComboBox<de.neitzel.fxdesigner.protocol.BindingMetadata.RepeatOption>)
                  pane.lookup("#table-attributes");
          attrs
              .getSelectionModel()
              .select(
                  attrs.getItems().stream()
                      .filter(c -> c.name().equals("street"))
                      .findFirst()
                      .orElseThrow());
          return null;
        });
    check(documentText(document).equals(full), "Table discovery changed source");
    // The Row draft must participate in discovery even though the parent source is unchanged.
    var rowFile =
        java.nio.file.Path.of(document.snapshot().toCompletableFuture().get().document())
            .resolveSibling("VisitRow.fxml");
    String disk = java.nio.file.Files.readString(rowFile);
    try (var row =
        pane.kit().host().documents().open(rowFile.toUri()).toCompletableFuture().get()) {
      String original = documentText(row);
      set(row, original.replace("path=\"street\"", "path=\"different\""));
      await(() -> fx(() -> ((ComboBox<?>) pane.lookup("#table-rows")).getItems().isEmpty()));
      click(pane, "Discover / Validate Table");
      await(
          () ->
              fx(
                  () ->
                      ((Label) pane.lookup("#table-status"))
                          .getText()
                          .contains("mismatch at Column")));
      check(
          java.nio.file.Files.readString(rowFile).equals(disk),
          "Row discovery saved or rewrote Row source");
      set(row, original);
      click(pane, "Discover / Validate Table");
      await(
          () ->
              fx(
                  () ->
                      ((Label) pane.lookup("#table-status"))
                          .getText()
                          .contains("matches direct bindings")));
    }
    tableSelect(pane, "columns", 0);
    tableField(pane, "attribute", "missing");
    click(pane, "Apply Column");
    await(() -> !documentText(document).equals(full));
    String invalid = documentText(document);
    await(() -> fx(() -> source(pane).getText().equals(invalid)));
    document
        .save(document.snapshot().toCompletableFuture().get().revision())
        .toCompletableFuture()
        .get();
    click(pane, "Render drafts");
    await(
        () ->
            fx(
                () ->
                    pane.lookupAll(".label").stream()
                        .anyMatch(
                            n ->
                                n instanceof Label l
                                    && l.getText() != null
                                    && l.getText().startsWith("Preview blocked:")
                                    && l.getText().contains("simple read/write Attribute"))));
    repeatHistory(pane, document, full, invalid);
    click(pane, "Undo");
    await(() -> documentText(document).equals(full));
    await(() -> fx(() -> source(pane).getText().equals(full)));
    System.out.println(
        "PASS Table discovery: choices, explicit selection, Row draft overlays/alignment, type"
            + " errors, preview gating and undo/redo");
  }

  /**
   * Creates and edits table declarations, verifying preview diagnostics, saved drafts and exact undo/redo.
   *
   * @param pane running designer pane containing the controls to exercise
   * @param document authoritative host session for the fixture FXML
   * @param full complete fixture FXML used as the reference text for source-preserving edits
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static void tableEdits(DesignerPane pane, DocumentSession document, String full)
      throws Exception {
    set(document, full);
    await(() -> fx(() -> source(pane).getText().equals(full)));
    bindingTab(pane, "Table / Columns");
    tableSelect(pane, "bindings", 0);
    tableSelect(pane, "columns", 0);
    tableField(pane, "header", "Street & address");
    tableField(pane, "width", "180");
    check(documentText(document).equals(full), "Table form changed source before Apply");
    click(pane, "Apply Column");
    await(() -> !documentText(document).equals(full));
    String edited = documentText(document);
    check(
        edited.contains("header=\"Street &amp; address\"") && edited.contains("width=\"180\""),
        "Column fields missing");
    repeatHistory(pane, document, full, edited);
    // A temporary duplicate is saveable, but cannot start a new preview.
    tableSelect(pane, "bindings", 0);
    click(pane, "New Column");
    tableField(pane, "attribute", "street");
    tableField(pane, "header", "Second");
    click(pane, "Apply Column");
    await(() -> !documentText(document).equals(edited));
    String duplicate = documentText(document);
    repeatHistory(pane, document, edited, duplicate);
    document
        .save(document.snapshot().toCompletableFuture().get().revision())
        .toCompletableFuture()
        .get();
    check(
        java.nio.file.Files.readString(
                java.nio.file.Path.of(document.snapshot().toCompletableFuture().get().document()))
            .equals(duplicate),
        "Table invalid draft not saved");
    click(pane, "Render drafts");
    await(
        () ->
            fx(
                () ->
                    pane.lookupAll(".label").stream()
                        .anyMatch(
                            n ->
                                n instanceof Label l
                                    && l.getText() != null
                                    && l.getText().startsWith("Preview blocked:")
                                    && l.getText().contains("Duplicate Column"))));
    tableSelect(pane, "bindings", 0);
    tableSelect(pane, "columns", 1);
    click(pane, "Column up");
    await(() -> !documentText(document).equals(duplicate));
    String moved = documentText(document);
    repeatHistory(pane, document, duplicate, moved);
    check(
        moved.indexOf("header=\"Second\"") < moved.indexOf("header=\"Street &amp; address\""),
        "Column order not changed");
    tableSelect(pane, "bindings", 0);
    tableSelect(pane, "columns", 0);
    click(pane, "Column down");
    await(() -> documentText(document).equals(duplicate));
    repeatHistory(pane, document, moved, duplicate);
    tableSelect(pane, "bindings", 0);
    tableSelect(pane, "columns", 1);
    click(pane, "Remove Column");
    await(() -> !documentText(document).equals(duplicate));
    String removed = documentText(document);
    repeatHistory(pane, document, duplicate, removed);
    tableSelect(pane, "bindings", 0);
    tableField(pane, "row", "fixture.components.AddressForm");
    click(pane, "Apply Table");
    await(() -> !documentText(document).equals(removed));
    String configured = documentText(document);
    repeatHistory(pane, document, removed, configured);
    tableSelect(pane, "bindings", 0);
    click(pane, "Remove Table");
    await(() -> !documentText(document).equals(configured));
    String noTable = documentText(document);
    repeatHistory(pane, document, configured, noTable);
    click(pane, "New Table");
    tableField(pane, "collection", "visits");
    tableField(pane, "row", "fixture.components.VisitRow");
    click(pane, "Apply Table");
    await(() -> !documentText(document).equals(noTable));
    String created = documentText(document);
    repeatHistory(pane, document, noTable, created);
    tableSelect(pane, "bindings", 0);
    click(pane, "New Column");
    tableField(pane, "attribute", "street");
    tableField(pane, "header", "Street");
    tableField(pane, "width", "160");
    click(pane, "Apply Column");
    await(() -> !documentText(document).equals(created));
    String valid = documentText(document);
    repeatHistory(pane, document, created, valid);
    document
        .save(document.snapshot().toCompletableFuture().get().revision())
        .toCompletableFuture()
        .get();
    check(
        java.nio.file.Files.readString(
                java.nio.file.Path.of(document.snapshot().toCompletableFuture().get().document()))
            .equals(valid),
        "Table save changed source");
    click(pane, "Interactive preview");
    awaitInteractivePreview(pane);
    // The IDE also reports edits to unrelated project files while a target window is starting.
    long interactiveRevision = fx(() -> (long) field(pane, "interactiveDraftRevision"));
    var sibling = java.nio.file.Path.of(document.snapshot().toCompletableFuture().get().document())
        .resolveSibling("Full.fxml");
    try (var unrelated = pane.kit().host().documents().open(sibling.toUri()).toCompletableFuture().get()) {
      String savedSibling = documentText(unrelated);
      try {
        set(unrelated, savedSibling + "<!-- unrelated draft -->");
        check(
            fx(() -> (long) field(pane, "interactiveDraftRevision") == interactiveRevision),
            "An unrelated host document marked the current interactive preview as outdated");
      } finally {
        set(unrelated, savedSibling);
      }
    }
    // A host may save the previously edited parent when its preview window receives focus.
    awaitInteractivePreview(pane);
    // Starting again invalidates the first process before its replacement can accept the draft.
    fx(
        () -> {
          button(pane, "Interactive preview").fire();
          var status = (Label) pane.lookup("#interactive-preview-status");
          check(
              !"Interactive preview running from captured drafts".equals(status.getText()),
              "Restart still presents the previous interactive preview as running");
          return null;
        });
    awaitInteractivePreview(pane);
    click(pane, "Stop preview");
    await(() -> pane.interactivePid() < 0);
    set(document, full);
    await(() -> fx(() -> source(pane).getText().equals(full)));
    System.out.println(
        "PASS Table/Column inspector: CRUD, reorder, exact undo/redo, invalid save, preview gating"
            + " and target load");
  }

  /**
   * Creates, edits and removes repeat declarations, then checks history, save and target validation.
   *
   * @param pane running designer pane containing the controls to exercise
   * @param document authoritative host session for the fixture FXML
   * @param full complete fixture FXML used as the reference text for source-preserving edits
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static void repeatBindingEdits(DesignerPane pane, DocumentSession document, String full)
      throws Exception {
    String base =
        full.replace(
            "<VBox fx:id=\"visits\"/>",
            "<VBox fx:id=\"visits\"/><VBox fx:id=\"otherVisits\"/><!-- Repeat edit sentinel -->");
    check(!base.equals(full), "Repeat fixture pane missing");
    set(document, base);
    await(() -> fx(() -> source(pane).getText().equals(base)));
    bindingTab(pane, "Repeat bindings");
    selectRepeat(pane, "visits");
    click(pane, "Remove Repeat binding");
    String removed =
        base.replace(
            "<Repeat pane=\"visits\" component=\"fixture.components.AddressForm\""
                + " collection=\"visits\"/>",
            "");
    await(() -> documentText(document).equals(removed));
    repeatHistory(pane, document, base, removed);
    click(pane, "New Repeat binding");
    repeatField(pane, "pane", "visits");
    repeatField(pane, "component", "fixture.components.AddressForm");
    repeatField(pane, "collection", "visits");
    check(documentText(document).equals(removed), "Repeat form changed source before Apply");
    click(pane, "Apply Repeat binding");
    await(() -> !documentText(document).equals(removed));
    String created = documentText(document);
    check(
        created.contains(
            "de.neitzel.fx.view.Repeat pane=\"visits\" component=\"fixture.components.AddressForm\""
                + " collection=\"visits\""),
        "Repeat creation failed");
    repeatHistory(pane, document, removed, created);
    selectRepeat(pane, "visits");
    repeatField(pane, "pane", "otherVisits");
    repeatField(pane, "component", "fixture.components.VisitRow");
    click(pane, "Apply Repeat binding");
    String changed =
        created.replace(
            "Repeat pane=\"visits\" component=\"fixture.components.AddressForm\"",
            "Repeat pane=\"otherVisits\" component=\"fixture.components.VisitRow\"");
    await(() -> documentText(document).equals(changed));
    repeatHistory(pane, document, created, changed);
    document
        .save(document.snapshot().toCompletableFuture().get().revision())
        .toCompletableFuture()
        .get();
    check(
        java.nio.file.Files.readString(
                java.nio.file.Path.of(document.snapshot().toCompletableFuture().get().document()))
            .equals(changed),
        "Repeat save changed source");
    selectRepeat(pane, "otherVisits");
    click(pane, "Discover / Validate Repeat");
    await(
        () ->
            fx(
                () ->
                    ((Label) pane.lookup("#repeat-status"))
                        .getText()
                        .contains("Compatibility uses declarations")));
    await(() -> fx(() -> !((ComboBox<?>) pane.lookup("#repeat-components")).getItems().isEmpty()));
    fx(
        () -> {
          var choices =
              (ComboBox<de.neitzel.fxdesigner.protocol.BindingMetadata.RepeatOption>)
                  pane.lookup("#repeat-components");
          check(
              choices.getItems().stream()
                  .anyMatch(
                      c ->
                          c.name().equals("fixture.components.AddressForm")
                              && c.status().equals("COMPATIBLE")),
              "Compatible Component choice absent");
          check(
              choices.getItems().stream()
                  .anyMatch(
                      c ->
                          c.name().equals("fixture.components.WrongRepeatCard")
                              && c.status().equals("INCOMPATIBLE")),
              "Incompatible Component not explained");
          var panes =
              (ComboBox<de.neitzel.fxdesigner.protocol.BindingMetadata.RepeatOption>)
                  pane.lookup("#repeat-panes");
          check(
              panes.getItems().stream()
                  .anyMatch(c -> c.name().equals("action") && c.status().equals("INCOMPATIBLE")),
              "Non-Pane target accepted");
          check(
              ((TextField) pane.lookup("#repeat-component"))
                  .getText()
                  .equals("fixture.components.VisitRow"),
              "Discovery replaced explicit Component");
          var collections =
              (ComboBox<de.neitzel.fxdesigner.protocol.BindingMetadata.RepeatOption>)
                  pane.lookup("#repeat-collections");
          collections.setValue(
              collections.getItems().stream()
                  .filter(c -> c.name().equals("visits"))
                  .findFirst()
                  .orElseThrow());
          return null;
        });
    await(() -> fx(() -> !((ComboBox<?>) pane.lookup("#repeat-components")).getItems().isEmpty()));
    check(documentText(document).equals(changed), "Repeat discovery changed source");
    fx(
        () -> {
          var choices =
              (ComboBox<de.neitzel.fxdesigner.protocol.BindingMetadata.RepeatOption>)
                  pane.lookup("#repeat-components");
          choices.setValue(
              choices.getItems().stream()
                  .filter(c -> c.name().equals("fixture.components.WrongRepeatCard"))
                  .findFirst()
                  .orElseThrow());
          return null;
        });
    check(documentText(document).equals(changed), "Component choice applied without review");
    click(pane, "Apply Repeat binding");
    String mismatched =
        changed.replace(
            "component=\"fixture.components.VisitRow\"",
            "component=\"fixture.components.WrongRepeatCard\"");
    await(() -> documentText(document).equals(mismatched));
    await(() -> fx(() -> source(pane).getText().equals(mismatched)));
    document
        .save(document.snapshot().toCompletableFuture().get().revision())
        .toCompletableFuture()
        .get();
    click(pane, "Render drafts");
    await(
        () ->
            fx(
                () ->
                    ((Label) pane.lookup("#repeat-status"))
                        .getText()
                        .contains("incompatible with Component Model")));
    await(
        () ->
            fx(
                () ->
                    pane.lookupAll(".label").stream()
                        .anyMatch(
                            n ->
                                n instanceof Label l
                                    && l.getText() != null
                                    && l.getText().startsWith("Preview blocked:"))));
    repeatHistory(pane, document, changed, mismatched);
    click(pane, "Undo");
    await(() -> documentText(document).equals(changed));
    await(() -> fx(() -> source(pane).getText().equals(changed)));
    click(pane, "Render drafts");
    await(
        () ->
            fx(
                () ->
                    object(pane, "home").getSceneGraphObject() instanceof SnapshotRegion r
                        && r.image() != null
                        && r.statusText().equals("Target runtime")));
    click(pane, "New Repeat binding");
    repeatField(pane, "pane", "otherVisits");
    repeatField(pane, "component", "fixture.components.AddressForm");
    repeatField(pane, "collection", "visits");
    click(pane, "Apply Repeat binding");
    await(
        () ->
            fx(
                () ->
                    ((Label) pane.lookup("#repeat-status"))
                        .getText()
                        .contains("Replace conflicting bindings")));
    check(documentText(document).equals(changed), "Repeat conflict silently replaced");
    fx(
        () -> {
          ((CheckBox) pane.lookup("#repeat-replace")).setSelected(true);
          return null;
        });
    click(pane, "Apply Repeat binding");
    await(() -> !documentText(document).equals(changed));
    String replaced = documentText(document);
    check(
        !replaced.contains("component=\"fixture.components.VisitRow\""),
        "Repeat replacement retained old declaration");
    repeatHistory(pane, document, changed, replaced);
    selectRepeat(pane, "otherVisits");
    repeatField(pane, "collection", "invalid path");
    click(pane, "Apply Repeat binding");
    String invalid = replaced.replace("collection=\"visits\"/>", "collection=\"invalid path\"/>");
    await(() -> documentText(document).equals(invalid));
    await(() -> fx(() -> source(pane).getText().equals(invalid)));
    document
        .save(document.snapshot().toCompletableFuture().get().revision())
        .toCompletableFuture()
        .get();
    check(
        java.nio.file.Files.readString(
                java.nio.file.Path.of(document.snapshot().toCompletableFuture().get().document()))
            .equals(invalid),
        "Invalid Repeat was not saved");
    click(pane, "Render drafts");
    await(
        () ->
            fx(
                () ->
                    pane.lookupAll(".label").stream()
                        .anyMatch(
                            n ->
                                n instanceof Label l
                                    && l.getText() != null
                                    && l.getText().startsWith("Preview blocked:")
                                    && l.getText().contains("Repeat collection"))));
    repeatHistory(pane, document, replaced, invalid);
    set(document, full);
    await(() -> fx(() -> source(pane).getText().equals(full)));
    System.out.println(
        "PASS Repeat inspector: create, change, remove, conflict, exact undo/redo, save, target"
            + " load and invalid draft");
  }

  /**
   * Checks discovery and editing against the view-model fixture without changing unrelated FXML.
   *
   * @param pane running designer pane containing the controls to exercise
   * @param document authoritative host session for the fixture FXML
   * @param original original file or source before the proposed edit
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static void viewModelBindings(
      DesignerPane pane, DocumentSession document, String original) throws Exception {
    bindingTab(pane, "Discover targets");
    click(pane, "Discover bindings");
    await(
        () ->
            fx(
                () ->
                    ((ComboBox<de.neitzel.fxdesigner.protocol.BindingMetadata.Attribute>)
                            pane.lookup("#binding-path"))
                        .getItems().stream().anyMatch(a -> a.path().equals("badge"))));
    check(
        fx(
            () ->
                ((ListView<de.neitzel.fxdesigner.protocol.BindingMetadata.Computed>)
                        pane.lookup("#computed-methods"))
                    .getItems().stream().anyMatch(m -> m.method().equals("#greeting"))),
        "Computed inventory missing");
    check(documentText(document).equals(original), "ViewModel discovery altered FXML");
    String invalid = original.replace("method=\"#greeting\"", "method=\"#invalidComputed\"");
    check(!invalid.equals(original), "Computed fixture missing");
    set(document, invalid);
    await(() -> fx(() -> source(pane).getText().equals(invalid)));
    bindingTab(pane, "Direct bindings");
    click(pane, "Render drafts");
    await(() -> bindingStatus(pane, "Computed return type"));
    await(
        () ->
            fx(
                () ->
                    pane.lookupAll(".label").stream()
                        .anyMatch(
                            n ->
                                n instanceof Label l
                                    && l.getText() != null
                                    && l.getText().startsWith("Preview blocked:"))));
    document
        .save(document.snapshot().toCompletableFuture().get().revision())
        .toCompletableFuture()
        .get();
    check(
        java.nio.file.Files.readString(
                java.nio.file.Path.of(document.snapshot().toCompletableFuture().get().document()))
            .equals(invalid),
        "Invalid Computed draft could not be saved");
    click(pane, "Undo");
    await(() -> documentText(document).equals(original));
    click(pane, "Redo");
    await(() -> documentText(document).equals(invalid));
    click(pane, "Undo");
    await(() -> documentText(document).equals(original));
    String replacement =
        java.nio.file.Files.readString(
            java.nio.file.Path.of(document.snapshot().toCompletableFuture().get().document())
                .resolveSibling("Replacement.fxml"));
    set(document, replacement);
    await(() -> fx(() -> source(pane).getText().equals(replacement)));
    bindingTab(pane, "Discover targets");
    click(pane, "Discover bindings");
    await(
        () ->
            fx(
                () ->
                    ((Label) pane.lookup("#binding-status"))
                        .getText()
                        .contains("fixture.components.ReplacementViewModel")));
    check(
        fx(
            () ->
                ((ComboBox<de.neitzel.fxdesigner.protocol.BindingMetadata.Attribute>)
                        pane.lookup("#binding-path"))
                    .getItems().stream().noneMatch(a -> a.path().equals("name"))),
        "Replacement inherited Model attributes");
    check(documentText(document).equals(replacement), "Replacement discovery altered FXML");
    set(document, original);
    await(() -> fx(() -> source(pane).getText().equals(original)));
  }

  /**
   * Finds the named input or member used by the fixture.
   *
   * @param pane running designer pane containing the controls to exercise
   * @param name name used for lookup or display
   * @return field selected for the current inspection
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static Object field(DesignerPane pane, String name) throws Exception {
    var field = DesignerPane.class.getDeclaredField(name);
    field.setAccessible(true);
    return field.get(pane);
  }

  /**
   * Force a host revision to arrive after validation starts, with identical final text.
   *
   * @param pane running designer pane containing the controls to exercise
   * @param document authoritative host session for the fixture FXML
   * @throws Exception if the fixture cannot be prepared or executed
   */
  public static void renderRevisionRace(DesignerPane pane, DocumentSession document)
      throws Exception {
    String original = document.snapshot().toCompletableFuture().get().text();
    var poll = (javafx.animation.Timeline) field(pane, "poll");
    var resize = (javafx.animation.PauseTransition) field(pane, "resize");
    fx(
        () -> {
          poll.stop();
          resize.stop();
          return null;
        });
    try {
      set(document, original + "<!-- transient external edit -->");
      set(document, original);
      long revision = document.snapshot().toCompletableFuture().get().revision();
      fx(
          () -> {
            resize.stop();
            pane.render();
            check(original.equals(field(pane, "validatingSource")), "Validation was not in flight");
            // Deliver the real host-poll callback before the worker validation reply.
            poll.getKeyFrames().getFirst().getOnFinished().handle(new javafx.event.ActionEvent());
            return null;
          });
      await(() -> fx(() -> ((DocumentSnapshot) field(pane, "draft")).revision() == revision));
      // Validation and rendering can each open a cold target JVM. Use the same deadline as
      // the other end-to-end projection checks and finish as soon as fresh pixels arrive.
      await(
          () -> fx(() -> List.of("card", "second").stream().allMatch(id -> {
            var region = (SnapshotRegion) object(pane, id).getSceneGraphObject();
            return region.image() != null && region.statusText().equals("Target runtime");
          })));
      check(
          document.snapshot().toCompletableFuture().get().text().equals(original),
          "Render edited source");
      System.out.println(
          "PASS host revision during validation: identical text, fresh target pixels, no extra"
              + " action");
    } finally {
      fx(
          () -> {
            poll.playFromStart();
            return null;
          });
    }
  }

  /**
   * Selects an option in the view-generation pane.
   *
   * @param pane running designer pane containing the controls to exercise
   * @param path location or property path to resolve
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @SuppressWarnings("unchecked")
  private static void generationSelect(DesignerPane pane, String path) throws Exception {
    fx(
        () -> {
          var list =
              (ListView<de.neitzel.fxdesigner.generation.ViewGeneration.Field>)
                  pane.lookup("#generate-fields");
          list.getSelectionModel()
              .select(
                  list.getItems().stream()
                      .filter(f -> f.path().equals(path))
                      .findFirst()
                      .orElseThrow());
          return null;
        });
  }

  /**
   * Reads or enters text in the view-generation pane.
   *
   * @param pane running designer pane containing the controls to exercise
   * @param id identifier used to locate the requested entry
   * @param text text to read or replace
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static void generationText(DesignerPane pane, String id, String text) throws Exception {
    fx(
        () -> {
          var node = pane.lookup("#generate-" + id);
          if (node instanceof ComboBox<?> box) box.getEditor().setText(text);
          else ((TextInputControl) node).setText(text);
          return null;
        });
  }

  /**
   * Reviews the current generation choices and waits until creation of the reviewed view is available.
   *
   * @param pane running designer pane containing the controls to exercise
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static void generationReady(DesignerPane pane) throws Exception {
    click(pane, "Review generated View");
    await(
        () ->
            fx(
                () ->
                    ((Label) pane.lookup("#generate-status"))
                        .getText()
                        .startsWith("Review ready")));
    check(fx(() -> !pane.lookup("#generate-create").isDisabled()), "Reviewed creation unavailable");
  }

  /**
   * Exercises metadata-backed generation, validation of field choices and reviewed view creation.
   *
   * @param pane running designer pane containing the controls to exercise
   * @param document authoritative host session for the fixture FXML
   * @throws Exception if the fixture cannot be prepared or executed
   */
  public static void generation(DesignerPane pane, DocumentSession document) throws Exception {
    String original = documentText(document);
    bindingTab(pane, "Generate View");
    generationText(pane, "model", "fixture.model.Person");
    generationText(pane, "controller", "");
    click(pane, "Load Model fields");
    await(() -> fx(() -> ((ListView<?>) pane.lookup("#generate-fields")).getItems().size() == 4));
    check(
        fx(
            () ->
                ((Label) pane.lookup("#generate-status"))
                    .getText()
                    .contains("Generated Model metadata")),
        "Generator did not use shared generated metadata");
    click(pane, "Review generated View");
    check(
        fx(() -> pane.lookup("#generate-create").isDisabled()),
        "Unconfigured nested field allowed creation");
    generationSelect(pane, "home");
    click(pane, "Discover field choices");
    await(
        () ->
            fx(
                () ->
                    ((TextArea) pane.lookup("#generate-choices"))
                        .getText()
                        .contains(
                            "fixture.components.AddressForm : fixture.model.Address —"
                                + " COMPATIBLE")));
    generationText(pane, "component", "fixture.components.AddressForm");
    generationSelect(pane, "visits");
    generationText(pane, "component", "fixture.components.AddressForm");
    generationSelect(pane, "name");
    generationText(pane, "label", "Name & <display>");
    click(pane, "Move field up");
    generationSelect(pane, "rank");
    click(pane, "Discover field choices");
    await(
        () ->
            fx(
                () ->
                    ((TextArea) pane.lookup("#generate-choices"))
                        .getText()
                        .contains("fixture.components.RankConverter")));
    click(pane, "Review generated View");
    await(
        () ->
            fx(
                () ->
                    ((Label) pane.lookup("#generate-status"))
                        .getText()
                        .startsWith("Review blocked")));
    check(
        fx(() -> pane.lookup("#generate-create").isDisabled()),
        "Numeric text without a Converter accepted");
    generationText(pane, "converter", "fixture.components.LegacyRankConverter");
    generationReady(pane);
    check(
        fx(() -> ((Label) pane.lookup("#generate-status")).getText().contains("WARNING")),
        "Unverified Converter warning hidden");
    generationText(pane, "converter", "fixture.components.RankConverter");
    generationReady(pane);
    String repeat = fx(() -> ((TextArea) pane.lookup("#generate-preview")).getText());
    check(
        repeat.contains("<Repeat") && repeat.contains("Name &amp; &lt;display&gt;"),
        "Repeat/label generation lost choices");
    check(documentText(document).equals(original), "Review modified the parent View");
    generationText(pane, "label", "Rank reviewed");
    check(
        fx(() -> pane.lookup("#generate-create").isDisabled()),
        "Edited proposal retained creation approval");
    generationText(pane, "converter", "missing.Converter");
    fx(
        () -> {
          ((CheckBox) pane.lookup("#generate-include")).setSelected(false);
          return null;
        });
    generationReady(pane);
    check(
        !fx(() -> ((TextArea) pane.lookup("#generate-preview")).getText())
            .contains("path=\"rank\""),
        "Omitted invalid field emitted");
    generationText(pane, "converter", "fixture.components.RankConverter");
    fx(
        () -> {
          ((CheckBox) pane.lookup("#generate-include")).setSelected(true);
          return null;
        });
    generationSelect(pane, "visits");
    fx(
        () -> {
          @SuppressWarnings("unchecked")
          var control =
              (ComboBox<de.neitzel.fxdesigner.generation.ViewGeneration.Control>)
                  pane.lookup("#generate-control");
          control.setValue(de.neitzel.fxdesigner.generation.ViewGeneration.Control.Table);
          return null;
        });
    generationText(pane, "component", "fixture.components.VisitRow");
    generationText(pane, "columns", "street | Street & road | 160");
    click(pane, "Discover field choices");
    await(
        () ->
            fx(
                () ->
                    ((TextArea) pane.lookup("#generate-choices"))
                        .getText()
                        .contains("fixture.components.VisitRow")));
    generationReady(pane);
    String table = fx(() -> ((TextArea) pane.lookup("#generate-preview")).getText());
    check(
        table.contains("<Table") && table.contains("attribute=\"street\""),
        "Table generation lost Columns");
    // Load both reviewed variants through the actual target-runtime sample provider.
    for (String xml : List.of(repeat, table)) {
      set(document, xml);
      await(() -> fx(() -> source(pane).getText().equals(xml)));
      fx(
          () -> {
            for (var n : pane.lookupAll(".combo-box"))
              if (n instanceof ComboBox<?> box) {
                for (Object value : box.getItems())
                  if (value
                          instanceof de.neitzel.fxdesigner.workflow.DesignerWorkflow.Example example
                      && example.id().equals("standard")) {
                    @SuppressWarnings("unchecked")
                    var examples = (ComboBox<Object>) box;
                    examples.setValue(example);
                    break;
                  }
              }
            return null;
          });
      click(pane, "Interactive preview");
      awaitInteractivePreview(pane);
      click(pane, "Stop preview");
      await(() -> pane.interactivePid() < 0);
    }
    set(document, original);
    await(() -> fx(() -> source(pane).getText().equals(original)));
    document
        .save(document.snapshot().toCompletableFuture().get().revision())
        .toCompletableFuture()
        .get();
    bindingTab(pane, "Generate View");
    generationText(pane, "file", "../escape.fxml");
    click(pane, "Review generated View");
    check(fx(() -> pane.lookup("#generate-create").isDisabled()), "Traversal filename accepted");
    generationText(pane, "file", "ReviewedView.fxml");
    generationReady(pane);
    set(document, original + "<!-- review invalidation -->");
    await(() -> fx(() -> pane.lookup("#generate-create").isDisabled()));
    set(document, original);
    await(() -> fx(() -> source(pane).getText().equals(original)));
    document
        .save(document.snapshot().toCompletableFuture().get().revision())
        .toCompletableFuture()
        .get();
    generationReady(pane);
    String reviewed = fx(() -> ((TextArea) pane.lookup("#generate-preview")).getText());
    click(pane, "Create reviewed View");
    await(
        () ->
            fx(
                () ->
                    ((Label) pane.lookup("#generate-status"))
                        .getText()
                        .startsWith("Created and opened ReviewedView.fxml")));
    var path =
        java.nio.file.Path.of(document.snapshot().toCompletableFuture().get().document())
            .resolveSibling("ReviewedView.fxml");
    check(
        java.nio.file.Files.readString(path).equals(reviewed),
        "Created bytes differ from reviewed FXML");
    check(documentText(document).equals(original), "Creation changed parent");
    try (var created =
        pane.kit().host().documents().open(path.toUri()).toCompletableFuture().get()) {
      var before = created.snapshot().toCompletableFuture().get();
      String edited = before.text() + "<!-- normal generated-View edit -->";
      set(created, edited);
      check(
          created.undo().toCompletableFuture().get().text().equals(before.text()),
          "Generated View Undo lost source");
      check(
          created.redo().toCompletableFuture().get().text().equals(edited),
          "Generated View Redo lost source");
      created
          .save(created.snapshot().toCompletableFuture().get().revision())
          .toCompletableFuture()
          .get();
      try {
        pane.kit().host().documents().create(path.toUri(), "overwrite").toCompletableFuture().get();
        throw new AssertionError("Generated View overwritten");
      } catch (ExecutionException expected) {
        check(
            expected.getCause() instanceof java.nio.file.FileAlreadyExistsException,
            "Wrong collision failure");
      }
      check(java.nio.file.Files.readString(path).equals(edited), "Collision changed existing file");
    }
    // Add an ordinary sample descriptor in this disposable fixture, so the newly
    // created resource itself (not only an overlay at the parent URI) is loaded.
    var launch = (de.neitzel.fxdesigner.workflow.HostLaunch) field(pane, "launch");
    var root = launch.configuration().getParent();
    var catalog =
        root.resolve("app/src/test/resources/META-INF/neitzel-fx-designer/examples.properties");
    if (!java.nio.file.Files.exists(catalog))
      catalog =
          root.resolve(
              "preview/src/main/resources/META-INF/neitzel-fx-designer/examples.properties");
    String catalogText = java.nio.file.Files.readString(catalog);
    var properties = new java.util.Properties();
    properties.load(new java.io.StringReader(catalogText));
    int count = Integer.parseInt(properties.getProperty("count"));
    String key = "example." + count + ".";
    catalogText =
        catalogText.replaceFirst("(?m)^count=\\d+", "count=" + (count + 1))
            + "\n"
            + key
            + "id=reviewed\n"
            + key
            + "label=Reviewed View\n"
            + key
            + "modelType=fixture.model.Person\n"
            + key
            + "providerClass=fixture.preview.Examples\n"
            + key
            + "viewResource=fixture/components/ReviewedView.fxml\n"
            + key
            + "componentPackage=fixture.components\n";
    java.nio.file.Files.writeString(catalog, catalogText);
    click(pane, "Build and Refresh");
    var build = (de.neitzel.fxdesigner.build.BuildRefresh.Run) fx(() -> field(pane, "buildRun"));
    check(
        build.completion().toCompletableFuture().get(90, TimeUnit.SECONDS).status()
            == de.neitzel.fxdesigner.build.BuildRefresh.Status.READY,
        "Build after new View failed");
    await(
        () ->
            fx(
                () ->
                    object(pane, "card").getSceneGraphObject() instanceof SnapshotRegion r
                        && r.image() != null
                        && r.statusText().equals("Target runtime")));
    try (var generatedWorkflow =
            new de.neitzel.fxdesigner.workflow.DesignerWorkflow(
                pane.kit().host(),
                launch.configuration(),
                launch.context(),
                launch.maven(),
                launch.tools(),
                s -> {});
        var created =
            pane.kit().host().documents().open(path.toUri()).toCompletableFuture().get()) {
      generatedWorkflow
          .interactive(false, "reviewed", List.of(created.snapshot().toCompletableFuture().get()))
          .toCompletableFuture()
          .get(30, TimeUnit.SECONDS);
      check(
          generatedWorkflow.renderingPid() > 0,
          "New generated resource did not load through NeitzelLib");
    }
    System.out.println(
        "PASS reviewed View generation: metadata, choices, invalid/omitted fields, Repeat/Table"
            + " target loading, immutable review, create/open, collision protection, normal"
            + " Undo/Redo and rebuild");
  }

  /**
   * Exercises native selection, binding editors, source history, diagnostics and target previews against shared host documents.
   *
   * @param pane running designer pane containing the controls to exercise
   * @param document authoritative host session for the fixture FXML
   * @throws Exception if the fixture cannot be prepared or executed
   */
  public static void run(DesignerPane pane, DocumentSession document) throws Exception {
    resizeWorkspace(pane);
    renderRevisionRace(pane, document);
    String original = document.snapshot().toCompletableFuture().get().text();
    // The same real application, now with nested, fully-qualified Component declarations.
    String nested =
        "<?import javafx.scene.layout.AnchorPane?>\n"
            + original
                .replace(
                    "<Card fx:id=\"second\"",
                    "<javafx.scene.layout.AnchorPane prefHeight='260'><fixture.components.Card"
                        + " fx:id=\"second\" AnchorPane.leftAnchor='12' AnchorPane.topAnchor='8'")
                .replace(
                    "caption=\"Second\"/>",
                    "caption=\"Second\"/></javafx.scene.layout.AnchorPane>");
    check(!nested.equals(original), "Fixture must add nested Component");
    set(document, nested);
    await(() -> fx(() -> source(pane).getText().equals(nested) && object(pane, "second") != null));
    openComponentProperties(pane, "second");
    await(() -> fx(() -> pane.lookup("#component-property-caption") != null));
    fx(
        () -> {
          var text = source(pane);
          int at = text.getText().indexOf("path=\"home\"");
          text.selectRange(at, at + 11);
          var field = (TextField) pane.lookup("#component-property-caption");
          field.setText("Nested & selected");
          field.fireEvent(new javafx.event.ActionEvent());
          return null;
        });
    String changed = nested.replace("caption=\"Second\"", "caption=\"Nested &amp; selected\"");
    await(() -> document.snapshot().toCompletableFuture().get().text().equals(changed));
    await(() -> fx(() -> source(pane).getText().equals(changed)));
    check(
        fx(() -> source(pane).getSelectedText().equals("path=\"home\"")),
        "Unaffected source selection lost");
    click(pane, "Undo");
    await(() -> document.snapshot().toCompletableFuture().get().text().equals(nested));
    click(pane, "Redo");
    await(() -> document.snapshot().toCompletableFuture().get().text().equals(changed));
    await(() -> fx(() -> source(pane).getText().equals(changed)));
    click(pane, "Source");
    click(pane, "Design");
    click(pane, "Split");
    check(fx(() -> source(pane).getText().equals(changed)), "Mode switch changed source");
    click(pane, "Render drafts");
    await(
        () ->
            fx(
                () ->
                    object(pane, "second").getSceneGraphObject() instanceof SnapshotRegion r
                        && r.image() != null
                        && r.statusText().equals("Target runtime")));
    fx(
        () -> {
          var item = object(pane, "second");
          var node = (javafx.scene.Node) item.getSceneGraphObject();
          var point = node.localToScene(node.getBoundsInLocal().getCenterX(), 5, true);
          check(
              pane.content().pick(point.getX(), point.getY()) == item, "Native Component picking");
          pane.kit().editor().getSelection().select(item);
          pane.applyCss();
          pane.layout();
          return null;
        });
    resizeCorner(pane, document);
    // Exercise the exact Kit relocation command used after a canvas move. Native OS
    // dragboard delivery is a separate manual/platform qualification, not synthesized here.
    fx(
        () -> {
          var item = object(pane, "second");
          pane.kit().editor().getSelection().select(item);
          pane.kit()
              .editor()
              .getJobManager()
              .push(
                  new com.oracle.javafx.scenebuilder.kit.editor.job.RelocateSelectionJob(
                      Map.of(item, new javafx.geometry.Point2D(42, 18)), pane.kit().editor()));
          return null;
        });
    await(() -> !document.snapshot().toCompletableFuture().get().text().equals(changed));
    check(
        document.snapshot().toCompletableFuture().get().text().contains("AnchorPane.leftAnchor"),
        "Attached constraints lost during move");
    click(pane, "Undo");
    await(() -> document.snapshot().toCompletableFuture().get().text().equals(changed));
    await(() -> fx(() -> source(pane).getText().equals(changed)));
    var snapshot = document.snapshot().toCompletableFuture().get();
    document.save(snapshot.revision()).toCompletableFuture().get();
    check(
        java.nio.file.Files.readString(java.nio.file.Path.of(snapshot.document())).equals(changed),
        "Save reformatted source: expected=["
            + changed
            + "] actual=["
            + java.nio.file.Files.readString(java.nio.file.Path.of(snapshot.document()))
            + "]");
    try (var reopened =
        pane.kit().host().documents().open(snapshot.document()).toCompletableFuture().get()) {
      check(
          reopened.snapshot().toCompletableFuture().get().text().equals(changed),
          "Reopen lost source");
    }
    String anonymous =
        changed.replace(
            "</javafx.scene.layout.AnchorPane>",
            "<fixture.components.Card caption='Anonymous'"
                + " layoutY='240'/></javafx.scene.layout.AnchorPane>");
    var anonymousProjection = new FxmlProjection(anonymous);
    anonymousProjection.project();
    String anonymousId =
        anonymousProjection.components().keySet().stream()
            .filter(id -> id.startsWith("__designer_"))
            .findFirst()
            .orElseThrow();
    set(document, anonymous);
    await(
        () ->
            fx(
                () ->
                    source(pane).getText().equals(anonymous) && object(pane, anonymousId) != null));
    click(pane, "Render drafts");
    await(
        () ->
            fx(
                () ->
                    object(pane, anonymousId).getSceneGraphObject() instanceof SnapshotRegion r
                        && r.image() != null
                        && r.statusText().equals("Target runtime")));
    check(
        !document.snapshot().toCompletableFuture().get().text().contains("__designer_"),
        "Preview identity leaked into source");
    set(document, changed);
    await(() -> fx(() -> source(pane).getText().equals(changed)));
    // Incomplete source retains the old canvas, but blocks visual editing until recovery.
    set(document, changed + "<");
    await(() -> fx(() -> source(pane).getText().equals(changed + "<")));
    check(
        fx(() -> ((javafx.scene.Node) object(pane, "second").getSceneGraphObject()).isDisabled()),
        "Invalid source leaves canvas editable");
    set(document, original);
    await(
        () ->
            fx(
                () ->
                    source(pane).getText().equals(original)
                        && !((javafx.scene.Node) object(pane, "second").getSceneGraphObject())
                            .isDisabled()));
    // fx:root Component editing needs no application class in this host.
    String root =
        "<?import javafx.scene.layout.VBox?><?import javafx.scene.control.Label?><fx:root"
            + " type='javafx.scene.layout.VBox' xmlns:fx='http://javafx.com/fxml/1'><Label"
            + " text='root text'/></fx:root>";
    set(document, root);
    await(
        () ->
            fx(
                () ->
                    source(pane).getText().equals(root)
                        && pane.kit()
                            .editor()
                            .getFxomDocument()
                            .getFxmlText(false)
                            .contains("root text")));
    fx(
        () -> {
          var item = object(pane, "__designer_1");
          pane.kit().editor().getSelection().select(item);
          return null;
        });
    await(
        () ->
            fx(
                () ->
                    pane.lookupAll(".text-field").stream()
                        .anyMatch(
                            n -> n instanceof TextField t && t.getText().equals("root text"))));
    fx(
        () -> {
          var field =
              (TextField)
                  pane.lookupAll(".text-field").stream()
                      .filter(n -> n instanceof TextField t && t.getText().equals("root text"))
                      .findFirst()
                      .orElseThrow();
          field.setText("root changed");
          field.fireEvent(new javafx.event.ActionEvent());
          source(pane).appendText("<!-- queued source edit -->");
          return null;
        });
    await(
        () ->
            document
                .snapshot()
                .toCompletableFuture()
                .get()
                .text()
                .equals(root.replace("root text", "root changed") + "<!-- queued source edit -->"));
    var fullFile =
        java.nio.file.Path.of(document.snapshot().toCompletableFuture().get().document())
            .resolveSibling("Full.fxml");
    String full = java.nio.file.Files.readString(fullFile);
    set(document, full);
    await(() -> fx(() -> source(pane).getText().equals(full) && object(pane, "home") != null));
    click(pane, "Render drafts");
    await(
        () ->
            fx(
                () ->
                    java.util.List.of("home", "visits", "table").stream()
                        .allMatch(
                            id ->
                                object(pane, id).getSceneGraphObject() instanceof SnapshotRegion r
                                    && r.image() != null
                                    && r.statusText().equals("Target runtime"))));
    check(
        document.snapshot().toCompletableFuture().get().text().equals(full),
        "Runtime sizing changed source");
    fx(
        () -> {
          pane.lookupAll(".titled-pane").stream()
              .filter(n -> n instanceof TitledPane t && t.getText().equals("Bindings"))
              .map(n -> (TitledPane) n)
              .forEach(t -> t.setExpanded(true));
          return null;
        });
    bindingTab(pane, "Discover targets");
    click(pane, "Discover bindings");
    await(
        () ->
            fx(
                () ->
                    ((TableView<?>) pane.lookup("#binding-targets"))
                        .getItems().stream()
                            .anyMatch(
                                v ->
                                    v
                                            instanceof
                                            de.neitzel.fxdesigner.protocol.BindingMetadata.Target t
                                        && t.control().equals("rankInput")
                                        && t.property().equals("text")
                                        && t.status().equals("COMPATIBLE"))));
    fx(
        () -> {
          var paths =
              (ComboBox<de.neitzel.fxdesigner.protocol.BindingMetadata.Attribute>)
                  pane.lookup("#binding-path");
          check(
              paths.getItems().stream().anyMatch(a -> a.path().equals("home.street")),
              "Binding browser lacks nested path");
          paths.setValue(
              paths.getItems().stream()
                  .filter(a -> a.path().equals("rank"))
                  .findFirst()
                  .orElseThrow());
          return null;
        });
    await(
        () ->
            fx(
                () ->
                    ((TableView<?>) pane.lookup("#binding-targets"))
                        .getItems().stream()
                            .anyMatch(
                                v ->
                                    v
                                            instanceof
                                            de.neitzel.fxdesigner.protocol.BindingMetadata.Target t
                                        && t.control().equals("rankInput")
                                        && t.property().equals("text")
                                        && t.status().equals("CONVERTER_REQUIRED"))));
    check(
        document.snapshot().toCompletableFuture().get().text().equals(full),
        "Binding discovery altered source");
    fx(
        () -> {
          var targets =
              (TableView<de.neitzel.fxdesigner.protocol.BindingMetadata.Target>)
                  pane.lookup("#binding-targets");
          targets
              .getSelectionModel()
              .select(
                  targets.getItems().stream()
                      .filter(t -> t.control().equals("rankInput") && t.property().equals("text"))
                      .findFirst()
                      .orElseThrow());
          return null;
        });
    click(pane, "Use selected target");
    check(
        fx(
            () ->
                ((TextField) pane.lookup("#direct-control")).getText().equals("rankInput")
                    && ((TextField) pane.lookup("#direct-path")).getText().equals("rank")),
        "Discovery did not populate binding form");
    check(documentText(document).equals(full), "Discovery handoff changed source before Apply");
    check(
        fx(
            () ->
                ((Label) pane.lookup("#binding-status"))
                    .getText()
                    .contains("Generated Model metadata 1.0: fixture.model.Person")),
        "Host discovery did not use generated Person metadata");
    System.out.println(
        "PASS generated Model metadata: shared discovery and source-preserving binding authoring");
    converterEdits(pane, document, full);
    directBindingEdits(pane, document, full);
    computedBindingEdits(pane, document, full);
    repeatBindingEdits(pane, document, full);
    tableDiscovery(pane, document, full);
    tableEdits(pane, document, full);
    structureEdits(pane, document, full);
    diagnosticsEdits(pane, document, full);
    diagnosticFixes(pane, document, full);
    document
        .save(document.snapshot().toCompletableFuture().get().revision())
        .toCompletableFuture()
        .get();
    click(pane, "Interactive preview");
    await(
        () ->
            pane.interactivePid() > 0
                && ProcessHandle.of(pane.interactivePid())
                    .map(ProcessHandle::isAlive)
                    .orElse(false));
    long interactivePid = pane.interactivePid();
    String editedFull = full + "<!-- unsaved interactive draft -->";
    set(document, editedFull);
    await(() -> fx(() -> source(pane).getText().equals(editedFull)));
    Thread.sleep(500);
    check(pane.interactivePid() == interactivePid, "Unsaved edit restarted interactive sample");
    document
        .save(document.snapshot().toCompletableFuture().get().revision())
        .toCompletableFuture()
        .get();
    await(() -> pane.interactivePid() > 0 && pane.interactivePid() != interactivePid);
    await(() -> ProcessHandle.of(interactivePid).map(p -> !p.isAlive()).orElse(true));
    long restarted = pane.interactivePid();
    click(pane, "Stop preview");
    await(() -> ProcessHandle.of(restarted).map(p -> !p.isAlive()).orElse(true));

    set(document, original);
    await(() -> fx(() -> source(pane).getText().equals(original) && object(pane, "card") != null));
    viewModelBindings(pane, document, original);
    String generated =
        java.nio.file.Files.readString(
            java.nio.file.Path.of(document.snapshot().toCompletableFuture().get().document())
                .resolveSibling("Generated.fxml"));
    set(document, generated);
    await(() -> fx(() -> source(pane).getText().equals(generated)));
    bindingTab(pane, "Discover targets");
    click(pane, "Discover bindings");
    await(
        () ->
            fx(
                () ->
                    ((Label) pane.lookup("#binding-status"))
                        .getText()
                        .contains("fixture.components.CustomGeneratedPerson")));
    check(documentText(document).equals(generated), "Generated registry discovery changed source");
    set(document, original);
    await(() -> fx(() -> source(pane).getText().equals(original)));
    System.out.println(
        "PASS generated ViewModel registry discovery in shared host without source mutation");
    document
        .save(document.snapshot().toCompletableFuture().get().revision())
        .toCompletableFuture()
        .get();
    click(pane, "Render drafts");
    await(
        () ->
            fx(
                () ->
                    object(pane, "card").getSceneGraphObject() instanceof SnapshotRegion r
                        && r.image() != null
                        && r.statusText().equals("Target runtime")));
    generation(pane, document);
    System.out.println(
        "PASS shared projection: exact source, picking/resize/relocation, nested/FQ/anonymous"
            + " Components, declared properties, selection, undo/redo, modes, target load,"
            + " save/reopen, invalid recovery, fx:root");
  }
}
