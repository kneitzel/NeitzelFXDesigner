package de.neitzel.fxdesigner.standalone;

import com.oracle.javafx.scenebuilder.kit.fxom.*;
import de.neitzel.fxdesigner.kit.*;
import de.neitzel.fxdesigner.workflow.*;
import java.nio.file.*;
import java.util.concurrent.*;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.stage.Stage;

/** Exercises kit workflow in the running integration scenario. */
public final class KitWorkflowSmoke {

  /** Creates the KitWorkflowSmoke fixture. */
  public KitWorkflowSmoke() {}

  /** Designer surface used by the operation. */
  static DesignerPane pane;
  /** JavaFX top-level window. */
  static Stage stage;
  /** Value used when no explicit declaration is present. */
  static de.neitzel.fxdesigner.kit.SourceOnlyPane fallback;

  /** Checks the standalone Help action with both editor variants. */
  private static void verifyAbout() {
    var bar = (MenuBar) stage.getScene().lookup(".menu-bar");
    if (bar.isUseSystemMenuBar() != System.getProperty("os.name").startsWith("Mac"))
      throw new AssertionError("Unexpected menu placement");
    bar.getMenus().getFirst().getItems().getFirst().fire();
    var dialog = javafx.stage.Window.getWindows().stream()
        .filter(Stage.class::isInstance)
        .map(Stage.class::cast)
        .filter(w -> w.getOwner() == stage && "About Neitzel FX Designer".equals(w.getTitle()))
        .findFirst().orElseThrow();
    if (!((DialogPane) dialog.getScene().getRoot()).getHeaderText()
        .endsWith(de.neitzel.fxdesigner.build.DesignerVersion.value()))
      throw new AssertionError("Wrong Designer version");
    dialog.close();
  }

  /**
   * Runs the supplied operation on the JavaFX application thread.
   *
   * @param <T> type of value produced or consumed
   * @param action operation to execute on the required thread
   * @return value produced by the supplied operation
   * @throws Exception if the fixture cannot be prepared or executed
   */
  static <T> T fx(Callable<T> action) throws Exception {
    var result = new CompletableFuture<T>();
    Platform.runLater(
        () -> {
          try {
            result.complete(action.call());
          } catch (Throwable e) {
            result.completeExceptionally(e);
          }
        });
    return result.get(15, TimeUnit.SECONDS);
  }

  /**
   * Activates the requested control.
   *
   * @param label label shown to the user
   * @throws Exception if the fixture cannot be prepared or executed
   */
  static void click(String label) throws Exception {
    fx(
        () -> {
          ((Button)
                  pane.lookupAll(".button").stream()
                      .filter(n -> n instanceof Button b && b.getText().equals(label))
                      .findFirst()
                      .orElseThrow())
              .fire();
          return null;
        });
  }

  /**
   * Waits for the requested text to appear in the running host.
   *
   * @param doc document session
   * @param text text to read or replace
   * @throws Exception if the fixture cannot be prepared or executed
   */
  static void waitText(de.neitzel.fxdesigner.host.DocumentSession doc, String text)
      throws Exception {
    long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
    while (System.nanoTime() < until) {
      if (doc.snapshot().toCompletableFuture().get().text().contains(text)) return;
      Thread.sleep(50);
    }
    throw new AssertionError("Document did not reach " + text);
  }

  /**
   * Runs the kit workflow smoke integration scenario.
   *
   * @param args arguments passed by the launcher
   * @throws Exception if the fixture cannot be prepared or executed
   */
  public static void main(String[] args) throws Exception {
    var started = new CountDownLatch(1);
    Platform.startup(started::countDown);
    started.await();
    Platform.setImplicitExit(false);
    var launch = HostLaunch.load(Path.of(args[0]));
    var application = new DesignerApplication();
    var launchField = DesignerApplication.class.getDeclaredField("launch");
    launchField.setAccessible(true);
    launchField.set(application, launch);
    var hostField = DesignerApplication.class.getDeclaredField("host");
    hostField.setAccessible(true);
    var windowsField = DesignerApplication.class.getDeclaredField("windows");
    windowsField.setAccessible(true);
    windowsField.set(application, 1);
    var navigate =
        DesignerApplication.class.getDeclaredMethod(
            "navigate", de.neitzel.fxdesigner.host.HostServices.Location.class, boolean.class);
    navigate.setAccessible(true);
    try (var host =
        new StandaloneHost(
            launch.runtimes(),
            l -> {
              if (!l.document().toString().endsWith("ReviewedView.fxml"))
                return CompletableFuture.completedFuture(null);
              try {
                @SuppressWarnings("unchecked")
                var result = (CompletableFuture<Void>) navigate.invoke(application, l, false);
                return result;
              } catch (Exception e) {
                return CompletableFuture.failedFuture(e);
              }
            },
            d -> System.out.println(d.message()))) {
      hostField.set(application, host);
      fx(
          () -> {
            pane = new DesignerPane(host.services(), launch, Path.of(args[1]));
            stage = new Stage();
            stage.setTitle("Neitzel FX Designer — workflow qualification");
            DesignerApplication.installMenu(stage, pane);
            stage.setScene(new Scene(pane, 1300, 850));
            stage.show();
            verifyAbout();
            return null;
          });
      long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
      while (!fx(() -> pane.kit().editor().getFxomDocument() != null)
          && System.nanoTime() < deadline) Thread.sleep(100);
      fx(
          () -> {
            if (pane.kit().editor().getFxomDocument() == null)
              throw new AssertionError("Kit projection unavailable");
            return null;
          });
      click("Build and Refresh");
      deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(90);
      boolean rendered = false;
      while (System.nanoTime() < deadline) {
        rendered =
            fx(
                () ->
                    java.util.List.of("card", "second").stream()
                        .allMatch(
                            id -> {
                              var obj =
                                  new FXOMFxIdIndex(pane.kit().editor().getFxomDocument())
                                      .lookup(id);
                              return obj instanceof FXOMInstance instance
                                  && instance.getSceneGraphObject() instanceof SnapshotRegion region
                                  && region.image() != null
                                  && region.statusText().equals("Target runtime");
                            }));
        if (rendered) break;
        Thread.sleep(100);
      }
      if (!rendered) {
        System.err.println(
            fx(
                () ->
                    pane.lookupAll(".label").stream()
                        .filter(n -> n instanceof Label)
                        .map(n -> ((Label) n).getText())
                        .toList()));
        throw new AssertionError("Shared Kit did not render target pixels");
      }
      if (Boolean.getBoolean("designer.check.generationOnly")) {
        try (var document =
            host.services()
                .documents()
                .open(Path.of(args[1]).toUri())
                .toCompletableFuture()
                .get()) {
          ProjectionHostChecks.generation(pane, document);
        }
        return;
      }
      if (Boolean.getBoolean("designer.check.racesOnly")) {
        try (var document =
            host.services()
                .documents()
                .open(Path.of(args[1]).toUri())
                .toCompletableFuture()
                .get()) {
          ProjectionHostChecks.renderRevisionRace(pane, document);
        }
        return;
      }
      fx(
          () -> {
            var card = new FXOMFxIdIndex(pane.kit().editor().getFxomDocument()).lookup("card");
            pane.kit().editor().getSelection().select(card);
            return null;
          });
      Thread.sleep(400);
      fx(
          () -> {
            var card =
                (FXOMInstance)
                    new FXOMFxIdIndex(pane.kit().editor().getFxomDocument()).lookup("card");
            String caption = ((SnapshotRegion) card.getSceneGraphObject()).getCaption();
            var field =
                (TextField)
                    pane.lookupAll(".text-field").stream()
                        .filter(
                            n ->
                                n instanceof TextField t
                                    && t.getText().equals(caption)
                                    && (t.getId() == null
                                        || !t.getId().startsWith("component-property-")))
                        .findFirst()
                        .orElseThrow();
            field.setText("alpha bravo charlie");
            pane.applyCss();
            pane.layout();
            var result = new StringBuilder();
            try {
              TextSelectionChecks.run(field, result);
            } finally {
              System.out.print(result);
              System.out.println(
                  "Caption field: "
                      + field.getId()
                      + " width="
                      + field.getWidth()
                      + " text="
                      + field.getText());
            }
            field.setText(caption);
            field.fireEvent(new javafx.event.ActionEvent());
            return null;
          });
      fx(
          () -> {
            var type =
                com.oracle.javafx.scenebuilder.kit.editor.panel.inspector.editors.I18nStringEditor
                    .class;
            if (!type.getProtectionDomain()
                .getCodeSource()
                .getLocation()
                .toString()
                .contains("designer-kit-ui"))
              throw new AssertionError("Unpatched Kit editor loaded");
            var snapshot = pane.snapshot(null, null);
            javax.imageio.ImageIO.write(
                javafx.embed.swing.SwingFXUtils.fromFXImage(snapshot, null),
                "png",
                Path.of(args[2]).toFile());
            return null;
          });
      String originalCaption =
          fx(
              () -> {
                var editor = pane.kit().editor();
                var card =
                    (FXOMInstance) new FXOMFxIdIndex(editor.getFxomDocument()).lookup("card");
                var property =
                    (FXOMPropertyT)
                        card.getProperties()
                            .get(
                                new com.oracle.javafx.scenebuilder.kit.metadata.util.PropertyName(
                                    "caption"));
                String old = property.getValue();
                editor
                    .getJobManager()
                    .push(
                        new com.oracle.javafx.scenebuilder.kit.editor.job.Job(editor) {
                          public boolean isExecutable() {
                            return true;
                          }

                          public String getDescription() {
                            return "Caption";
                          }

                          public void execute() {
                            set("Native canvas edit");
                          }

                          public void undo() {
                            set(old);
                          }

                          public void redo() {
                            execute();
                          }

                          private void set(String value) {
                            var document = editor.getFxomDocument();
                            document.beginUpdate();
                            try {
                              property.setValue(value);
                            } finally {
                              document.endUpdate();
                            }
                          }
                        });
                return old;
              });
      try (var document =
          host.services().documents().open(Path.of(args[1]).toUri()).toCompletableFuture().get()) {
        waitText(document, "Native canvas edit");
        click("Undo");
        waitText(document, originalCaption);
        click("Redo");
        waitText(document, "Native canvas edit");
        if (!document.snapshot().toCompletableFuture().get().text().contains("path=\"home\""))
          throw new AssertionError("Binding metadata lost");
        click("Save");
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!Files.readString(Path.of(args[1])).contains("Native canvas edit")
            && System.nanoTime() < until) Thread.sleep(50);
        if (!Files.readString(Path.of(args[1])).contains("Native canvas edit"))
          throw new AssertionError("Host save missing");
      }
      try (var document =
          host.services().documents().open(Path.of(args[1]).toUri()).toCompletableFuture().get()) {
        ProjectionHostChecks.run(pane, document);
      }
      fx(
          () -> {
            pane.close();
            fallback =
                new de.neitzel.fxdesigner.kit.SourceOnlyPane(
                    host.services(), Path.of(args[1]), "Unsupported configuration fixture");
            DesignerApplication.installMenu(stage, fallback);
            stage.setScene(new Scene(fallback, 1000, 700));
            verifyAbout();
            return null;
          });
      long readyUntil = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
      while (!fx(() -> ((TextArea) fallback.getCenter()).isEditable())
          && System.nanoTime() < readyUntil) Thread.sleep(50);
      fx(
          () -> {
            var text = (TextArea) fallback.getCenter();
            text.appendText("<!-- source remains editable -->");
            ((Button)
                    fallback.lookupAll(".button").stream()
                        .filter(n -> n instanceof Button b && b.getText().equals("Save"))
                        .findFirst()
                        .orElseThrow())
                .fire();
            return null;
          });
      long savedUntil = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
      while (!Files.readString(Path.of(args[1])).contains("source remains editable")
          && System.nanoTime() < savedUntil) Thread.sleep(50);
      if (!Files.readString(Path.of(args[1])).contains("source remains editable"))
        throw new AssertionError("Source fallback did not save");
      System.out.println(
          "PASS native shared Kit: projection, Build and Refresh, worker pixels, selection, patched"
              + " class and snapshot");
    } finally {
      fx(
          () -> {
            for (var window : java.util.List.copyOf(javafx.stage.Window.getWindows()))
              if (window instanceof Stage child
                  && child != stage
                  && child.getScene() != null
                  && child.getScene().getRoot() instanceof DesignerPane) child.close();
            if (pane != null) pane.close();
            if (fallback != null) fallback.close();
            if (stage != null) stage.close();
            return null;
          });
      Platform.exit();
    }
  }
}
