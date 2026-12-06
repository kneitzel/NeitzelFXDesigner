package qualification;

import com.oracle.javafx.scenebuilder.kit.fxom.*;
import de.neitzel.fxdesigner.host.DocumentSession;
import de.neitzel.fxdesigner.kit.*;
import de.neitzel.fxdesigner.standalone.TextSelectionChecks;
import de.neitzel.fxdesigner.workflow.HostLaunch;
import java.io.File;
import java.lang.instrument.Instrumentation;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.Pattern;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.scene.control.*;
import javafx.stage.*;

/** External qualification agent; never included in the distributable application. */
public final class PackageProbe {

  /** Creates an instance of {@code PackageProbe}. */
  public PackageProbe() {}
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
    return result.get(20, TimeUnit.SECONDS);
  }

  /**
   * Waits for the observed condition within the test's deadline.
   *
   * @param condition required condition
   * @throws Exception if the fixture cannot be prepared or executed
   */
  static void await(Callable<Boolean> condition) throws Exception {
    long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(100);
    while (System.nanoTime() < until) {
      if (condition.call()) return;
      Thread.sleep(100);
    }
    throw new AssertionError("Packaged workflow condition timed out");
  }

  /**
   * Checks the Kit resources and performs a source-preserving edit through its patched inspector.
   *
   * @param pane displayed Designer window
   * @param document host-owned FXML document
   * @param file source file edited by the inspector
   * @param evidence destination for the check results
   * @throws Exception if a displayed control, resource, edit or save fails
   */
  private static void checkInspector(DesignerPane pane, DocumentSession document, Path file,
                                     Path evidence) throws Exception {
    String kit = "/com/oracle/javafx/scenebuilder/kit/";
    String[] resources = {
        "editor/panel/inspector/Inspector.fxml", "css/ThemeDefault.css",
        "editor/panel/inspector/images/css-icon.png"
    };
    var report = new StringBuilder();
    for (String resource : resources) {
      var url = pane.kit().editor().getClass().getResource(kit + resource);
      if (url == null) throw new AssertionError("Missing Kit resource: " + resource);
      report.append(url).append('\n');
    }
    var bundle = ResourceBundle.getBundle("com.oracle.javafx.scenebuilder.kit.i18n.SceneBuilderKit",
        Locale.JAPANESE, pane.kit().editor().getClass().getClassLoader());
    if (!bundle.getLocale().equals(Locale.JAPANESE)
        || bundle.getString("inspector.message.no.properties").isBlank())
      throw new AssertionError("Japanese Kit inspector strings were not loaded");
    report.append("Inspector resource bundle: ").append(bundle.getLocale()).append('\n');
    String oldCaption = "FXML caption";
    String newCaption = "Caption from packaged Kit";
    fx(() -> {
      var card = new FXOMFxIdIndex(pane.kit().editor().getFxomDocument()).lookup("card");
      pane.kit().editor().getSelection().select(card);
      return null;
    });
    await(() -> fx(() -> inspectorCaption(pane, oldCaption).isPresent()));
    fx(() -> {
      TextField field = inspectorCaption(pane, oldCaption).orElseThrow();
      field.setText("alpha bravo charlie");
      pane.applyCss();
      pane.layout();
      TextSelectionChecks.run(field, report);
      field.setText(newCaption);
      field.fireEvent(new ActionEvent());
      return null;
    });
    String original = Files.readString(file);
    String expected = original.replace("caption=\"" + oldCaption + "\"", "caption=\"" + newCaption + "\"");
    await(() -> document.snapshot().toCompletableFuture().get().text().equals(expected));
    document.save(document.snapshot().toCompletableFuture().get().revision()).toCompletableFuture().get();
    if (expected.equals(original) || !Files.readString(file).equals(expected))
      throw new AssertionError("Kit inspector edit was not saved to the original FXML");
    Files.writeString(evidence.resolve("kit-inspector.txt"), report);
  }

  /**
   * Finds the Scene Builder caption editor separately from the Designer's Component editor.
   *
   * @param pane displayed Designer window
   * @param caption expected value in the text editor
   * @return matching Kit text editor, if the inspector has finished rendering
   */
  private static Optional<TextField> inspectorCaption(DesignerPane pane, String caption) {
    return pane.lookupAll(".text-field").stream()
        .filter(TextField.class::isInstance)
        .map(TextField.class::cast)
        .filter(field -> caption.equals(field.getText()))
        .filter(field -> field.getId() == null || !field.getId().startsWith("component-property-"))
        .findFirst();
  }

  /**
   * Opens a live preview and verifies the worker's executable and actual classpath or module path.
   *
   * @param pane displayed Designer window
   * @param evidence destination for the preview process evidence
   * @throws Exception if the worker cannot be started, identified or closed
   */
  private static void checkWorker(DesignerPane pane, Path evidence) throws Exception {
    fx(() -> { button(pane, "Interactive preview").fire(); return null; });
    await(() -> fx(() -> pane.interactivePid() > 0
        && ((Label) pane.lookup("#interactive-preview-status")).getText()
            .equals("Interactive preview running from captured drafts")));
    var worker = ProcessHandle.of(fx(pane::interactivePid)).orElseThrow();
    var executable = Path.of(worker.info().command().orElseThrow()).toRealPath();
    var expectedJava = Path.of(System.getProperty("package.targetJdk"), "bin", "java").toRealPath();
    if (!executable.equals(expectedJava)) throw new AssertionError("Wrong target executable: " + executable);
    var args = Arrays.asList(worker.info().arguments().orElseThrow());
    int pathOption = Math.max(args.indexOf("-cp"), args.indexOf("--module-path"));
    if (pathOption < 0 || args.stream().noneMatch(arg -> arg.endsWith("de.neitzel.fxdesigner.target.WorkerMain")))
      throw new AssertionError("Unexpected target JVM command: " + args);
    var paths = Arrays.stream(args.get(pathOption + 1).split(Pattern.quote(File.pathSeparator)))
        .map(Path::of).toList();
    var tools = Path.of(System.getProperty("package.tools")).toRealPath();
    var bundled = HostLaunch.workerToolPaths(tools);
    var report = new StringBuilder().append(worker.pid()).append('\n')
        .append(executable).append('\n').append(args.get(pathOption)).append('\n');
    for (int i = 0; i < bundled.size(); i++) {
      Path tool = bundled.get(i);
      Path actual = paths.get(i);
      if (!actual.getFileName().equals(tool.getFileName())
          || Files.isSameFile(tool, actual)
          || Files.mismatch(tool, actual) != -1)
        throw new AssertionError("Worker tool differs from the bundle: " + actual + " vs " + tool);
      report.append(actual).append(" = ").append(tool).append('\n');
    }
    fx(() -> { button(pane, "Stop preview").fire(); return null; });
    worker.onExit().get(15, TimeUnit.SECONDS);
    await(() -> fx(() -> pane.interactivePid() < 0));
    Files.writeString(evidence.resolve("target-worker.txt"), report);
  }

  /**
   * Finds a command button in the displayed host window.
   *
   * @param pane displayed Designer window
   * @param caption displayed button text
   * @return button for the requested command
   */
  private static Button button(DesignerPane pane, String caption) {
    return pane.lookupAll(".button").stream()
        .filter(Button.class::isInstance)
        .map(Button.class::cast)
        .filter(button -> caption.equals(button.getText()))
        .findFirst()
        .orElseThrow();
  }

  /**
   * Installs the observation hook before the instrumented application starts.
   *
   * @param ignored launcher argument unused by this probe
   * @param instrumentation Java agent instrumentation supplied during VM startup
   */
  public static void premain(String ignored, Instrumentation instrumentation) {
    Thread.ofPlatform()
        .daemon()
        .start(
            () -> {
              Path evidence = Path.of(System.getProperty("package.evidence"));
              try {
                // Main launches JavaFX normally; the probe only observes an existing application.
                for (int i = 0; i < 200; i++) {
                  try {
                    fx(() -> null);
                    break;
                  } catch (IllegalStateException e) {
                    Thread.sleep(100);
                  }
                }
                await(
                    () ->
                        fx(
                            () ->
                                Window.getWindows().stream()
                                    .anyMatch(w -> w instanceof Stage s && s.getScene() != null)));
                String home = System.getProperty("java.home");
                if (!home.contains("NeitzelFXDesigner.app/Contents/runtime"))
                  throw new AssertionError("External host JVM: " + home);
                if (!System.getProperty("javafx.runtime.version").split("\\+", 2)[0].equals("27.0.1.1"))
                  throw new AssertionError("Wrong JavaFX");
                String patch =
                    Class.forName(
                            "com.oracle.javafx.scenebuilder.kit.editor.panel.inspector.editors.I18nStringEditor")
                        .getProtectionDomain()
                        .getCodeSource()
                        .getLocation()
                        .toString();
                try {
                  Class.forName("de.neitzel.fxdesigner.preview.PreviewSession");
                  throw new AssertionError("Target API leaked into the host classpath");
                } catch (ClassNotFoundException expected) {
                }
                if (!patch.contains("designer-kit-ui-"))
                  throw new AssertionError("Unpatched Kit won classpath order: " + patch);
                if (Boolean.getBoolean("package.sourceOnly")) {
                  var source =
                      fx(
                          () ->
                              Window.getWindows().stream()
                                  .filter(w -> w instanceof Stage stage && stage.getScene() != null)
                                  .map(w -> w.getScene().getRoot())
                                  .findFirst()
                                  .orElseThrow());
                  if (!(source instanceof SourceOnlyPane fallback))
                    throw new AssertionError("Expected source-only window, got " + source.getClass());
                  String missingTool = System.getProperty("package.missingTool");
                  if (missingTool != null) {
                    String diagnostic = fx(() -> ((Label) fallback.getTop()).getText());
                    if (!diagnostic.contains("Bundled target tool missing") || !diagnostic.contains(missingTool))
                      throw new AssertionError("Missing worker JAR was not diagnosed: " + diagnostic);
                    Files.writeString(evidence.resolve("diagnostic.txt"), diagnostic + "\n");
                  }
                  await(() -> fx(() -> ((TextArea) fallback.getCenter()).isEditable()));
                  String original =
                      Files.readString(Path.of(System.getProperty("package.document")));
                  fx(
                      () -> {
                        ((TextArea) fallback.getCenter())
                            .appendText("<!-- packaged fallback edit -->");
                        return null;
                      });
                  fx(fallback::save).toCompletableFuture().get(10, TimeUnit.SECONDS);
                  if (!Files.readString(Path.of(System.getProperty("package.document")))
                      .equals(original + "<!-- packaged fallback edit -->"))
                    throw new AssertionError("Fallback did not save exact source");
                } else {
                  var pane =
                      fx(
                          () ->
                              (DesignerPane)
                                  Window.getWindows().stream()
                                      .filter(
                                          w ->
                                              w instanceof Stage s
                                                  && s.getScene().getRoot() instanceof DesignerPane)
                                      .map(w -> ((Stage) w).getScene().getRoot())
                                      .findFirst()
                                      .orElseThrow());
                  if (!fx(
                      () -> ((Stage) pane.getScene().getWindow()).getTitle().contains("[fixture]")))
                    throw new AssertionError("Active application context is not displayed");
                  await(() -> fx(() -> pane.kit().editor().getFxomDocument() != null));
                  fx(
                      () -> {
                        pane.lookupAll(".button").stream()
                            .filter(
                                n ->
                                    n instanceof Button b
                                        && b.getText().equals("Build and Refresh"))
                            .map(n -> (Button) n)
                            .findFirst()
                            .orElseThrow()
                            .fire();
                        return null;
                      });
                  if (Boolean.getBoolean("package.missingRuntime")) {
                    var member = DesignerPane.class.getDeclaredField("buildRun");
                    member.setAccessible(true);
                    var run =
                        fx(() -> (de.neitzel.fxdesigner.build.BuildRefresh.Run) member.get(pane));
                    var result = run.completion().toCompletableFuture().get(30, TimeUnit.SECONDS);
                    if (result.status() != de.neitzel.fxdesigner.build.BuildRefresh.Status.FAILED
                        || !result.message().contains("Invalid JDK installation"))
                      throw new AssertionError("Missing runtime not diagnosed: " + result);
                    var source = fx(() -> (TextArea) pane.lookup("#fxml-source"));
                    await(() -> fx(source::isEditable));
                    if (source == null) throw new AssertionError("Source editing unavailable");
                  } else {
                    await(
                        () ->
                            fx(
                                () -> {
                                  var object =
                                      new FXOMFxIdIndex(pane.kit().editor().getFxomDocument())
                                          .lookup("card");
                                  return object instanceof FXOMInstance i
                                      && i.getSceneGraphObject() instanceof SnapshotRegion r
                                      && r.image() != null
                                      && r.statusText().equals("Target runtime");
                                }));
                    Path file = Path.of(System.getProperty("package.document"));
                    try (var doc =
                        pane.kit()
                            .host()
                            .documents()
                            .open(file.toUri())
                            .toCompletableFuture()
                            .get()) {
                      checkInspector(pane, doc, file, evidence);
                      checkWorker(pane, evidence);
                      ProjectionHostChecks.run(pane, doc);
                    }
                  }
                }
                Files.writeString(
                    evidence.resolve("runtime.txt"),
                    home + "\n" + patch + "\n" + System.getProperty("javafx.runtime.version"));
                Files.writeString(
                    evidence.resolve("workers.txt"),
                    String.join(
                        "\n",
                        ProcessHandle.current()
                            .descendants()
                            .map(p -> Long.toString(p.pid()))
                            .toList()));
                fx(
                    () -> {
                      for (var window : List.copyOf(Window.getWindows()))
                        if (window instanceof Stage stage) {
                          // All checks save their drafts; exercise real onHidden cleanup without a
                          // confirmation dialog.
                          stage.setOnCloseRequest(null);
                          stage.close();
                        }
                      return null;
                    });
                Files.writeString(
                    evidence.resolve("SUCCESS.txt"),
                    "PASS packaged launcher, bundled runtime/Kit, workflow and window cleanup\n");
                Platform.exit();
              } catch (Throwable failure) {
                try (var out =
                    new java.io.PrintWriter(
                        Files.newBufferedWriter(evidence.resolve("FAILURE.txt")))) {
                  failure.printStackTrace(out);
                } catch (Exception ignoredError) {
                }
                failure.printStackTrace();
                System.exit(1);
              }
            });
  }
}
