package de.neitzel.fxdesigner.standalone;

import de.neitzel.fxdesigner.build.DesignerVersion;
import de.neitzel.fxdesigner.kit.DesignerPane;
import de.neitzel.fxdesigner.workflow.ConfigurationDraft;
import de.neitzel.fxdesigner.workflow.HostLaunch;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/** Standalone document windows and lifecycle, shared by development and packaged launch. */
public final class DesignerApplication extends Application {

  /** Creates an instance of {@code DesignerApplication}. */
  public DesignerApplication() {}

  /** Configured build and target launch environment. */
  private HostLaunch launch;
  /** Adapter providing document, navigation and diagnostic services. */
  private StandaloneHost host;
  /** Windows used by designer application. */
  private int windows;
  /** Editors retained for designer application. */
  private final java.util.Map<Path, Stage> editors = new java.util.HashMap<>();

  /** {@inheritDoc} */
  @Override
  public void start(Stage stage) throws Exception {
    var options = StandaloneOptions.parse(getParameters().getRaw());
    Path file = options.document();
    if (file == null) {
      var chooser = new javafx.stage.FileChooser();
      chooser.setTitle("Open FXML View");
      chooser
          .getExtensionFilters()
          .add(new javafx.stage.FileChooser.ExtensionFilter("FXML Views", "*.fxml"));
      var selected = chooser.showOpenDialog(stage);
      if (selected == null) {
        javafx.application.Platform.exit();
        return;
      }
      file = selected.toPath();
    }
    try {
      launch = options.load(file, DesignerApplication::setupChoice, DesignerApplication::reviewDraft);
      open(stage, file);
    } catch (Exception setup) {
      if (host != null) host.close();
      host =
          new StandaloneHost(
              (name, role) -> CompletableFuture.failedFuture(setup),
              location -> CompletableFuture.failedFuture(setup),
              diagnostic -> System.err.println(diagnostic.message()));
      var source =
          new de.neitzel.fxdesigner.kit.SourceOnlyPane(
              host.services(), file, String.valueOf(setup.getMessage()));
      stage.setTitle("Neitzel FX Designer — source");
      installMenu(stage, source);
      stage.setScene(new Scene(source, 1000, 700));
      stage.setOnCloseRequest(
          event -> {
            if (!source.dirty()) return;
            event.consume();
            var save = new javafx.scene.control.ButtonType("Save");
            var discard = new javafx.scene.control.ButtonType("Discard");
            var choice =
                new javafx.scene.control.Alert(
                        javafx.scene.control.Alert.AlertType.CONFIRMATION,
                        "Unsaved FXML draft",
                        save,
                        discard,
                        javafx.scene.control.ButtonType.CANCEL)
                    .showAndWait()
                    .orElse(javafx.scene.control.ButtonType.CANCEL);
            if (choice == discard) {
              stage.setOnCloseRequest(null);
              stage.close();
            } else if (choice == save)
              source
                  .save()
                  .whenComplete(
                      (v, error) ->
                          javafx.application.Platform.runLater(
                              () -> {
                                if (error == null) {
                                  stage.setOnCloseRequest(null);
                                  stage.close();
                                }
                              }));
          });
      stage.setOnHidden(
          event -> {
            source.close();
            host.close();
          });
      stage.show();
    }
  }

  /**
   * Adds standalone commands above the toolbar or source-only banner, keeping the editor as root.
   *
   * @param owner standalone document window
   * @param editor designer or source-only pane
   */
  static void installMenu(Stage owner, BorderPane editor) {
    var about = new MenuItem("About Neitzel FX Designer");
    about.setOnAction(
        event -> {
          var dialog = new Alert(Alert.AlertType.INFORMATION);
          dialog.initOwner(owner);
          dialog.setTitle(about.getText());
          dialog.setHeaderText("Neitzel FX Designer " + DesignerVersion.value());
          dialog.setContentText(
              "Standalone FXML editor and preview for NeitzelLib FX."
                  + "\n\n© 2026 Konrad Neitzel · MIT"
                  + "\nJava " + System.getProperty("java.version")
                  + " · JavaFX " + System.getProperty("javafx.version"));
          dialog.show();
        });
    var menu = new MenuBar(new Menu("Help", null, about));
    menu.setUseSystemMenuBar(System.getProperty("os.name").startsWith("Mac"));
    var header = editor.getTop();
    editor.setTop(null);
    editor.setTop(new VBox(menu, header));
  }

  /**
   * Requests the user's selection among the available project setup options.
   *
   * @param question setup decision presented to the user before opening the project
   * @param candidates eligible alternatives in the current selection
   * @return text produced for designer application
   */
  private static String setupChoice(String question, List<String> candidates) {
    var dialog = new javafx.scene.control.Dialog<String>();
    dialog.setTitle("Neitzel FX Designer setup");
    dialog.setHeaderText(question);
    var input = new javafx.scene.control.ComboBox<String>();
    input.getItems().setAll(candidates);
    input.setEditable(true);
    input.setPrefWidth(500);
    dialog.getDialogPane().setContent(input);
    var ok = javafx.scene.control.ButtonType.OK;
    dialog.getDialogPane().getButtonTypes().setAll(ok, javafx.scene.control.ButtonType.CANCEL);
    dialog.setResultConverter(button -> button == ok ? input.getEditor().getText() : null);
    return dialog.showAndWait().orElse(null);
  }

  /**
   * Presents the proposed project setup for the user's approval.
   *
   * @param draft in-memory source before saving
   * @return whether the review draft condition holds
   */
  private static boolean reviewDraft(ConfigurationDraft draft) {
    var dialog = new javafx.scene.control.Dialog<javafx.scene.control.ButtonType>();
    dialog.setTitle("Set up Neitzel FX Designer");
    var text = new javafx.scene.control.TextArea(draft.reviewText());
    text.setEditable(false);
    text.setPrefSize(720, 480);
    dialog.getDialogPane().setContent(text);
    var create = new javafx.scene.control.ButtonType(draft.scaffold().isEmpty()
        ? "Create configuration" : "Create configuration and provider scaffold",
        javafx.scene.control.ButtonBar.ButtonData.OK_DONE);
    dialog.getDialogPane().getButtonTypes().setAll(create, javafx.scene.control.ButtonType.CANCEL);
    return dialog.showAndWait().filter(create::equals).isPresent();
  }

  /**
   * Opens the requested source or component in the standalone host.
   *
   * @param location source position available for navigation
   * @param source input source for the operation
   * @return callback used to open a source location
   */
  private CompletableFuture<Void> navigate(
      de.neitzel.fxdesigner.host.HostServices.Location location, boolean source) {
    var result = new CompletableFuture<Void>();
    javafx.application.Platform.runLater(
        () -> {
          try {
            Path file = Path.of(location.document()).toRealPath();
            open(new Stage(), file);
            if (source)
              ((DesignerPane) editors.get(file).getScene().getRoot()).showSource(location.offset());
            result.complete(null);
          } catch (Exception e) {
            result.completeExceptionally(e);
          }
        });
    return result;
  }

  /**
   * Opens a selected FXML document using the project configuration.
   *
   * @param stage JavaFX top-level window
   * @param file file read or updated by the operation
   * @throws Exception if the selected file or its launch configuration cannot be loaded
   */
  private void open(Stage stage, Path file) throws Exception {
    Path identity = file.toRealPath();
    var existing = editors.get(identity);
    if (existing != null) {
      existing.show();
      existing.toFront();
      existing.requestFocus();
      return;
    }
    if (host == null)
      host =
          new StandaloneHost(
              launch.runtimes(),
              new de.neitzel.fxdesigner.host.HostServices.Navigation() {
                public java.util.concurrent.CompletionStage<Void> open(
                    de.neitzel.fxdesigner.host.HostServices.Location location) {
                  return navigate(location, false);
                }

                public java.util.concurrent.CompletionStage<Void> openSource(
                    de.neitzel.fxdesigner.host.HostServices.Location location) {
                  return navigate(location, true);
                }
              },
              d -> System.err.println(d.message()));
    var pane = new DesignerPane(host.services(), launch, file);
    stage.setTitle("Neitzel FX Designer — " + file.getFileName() + " [" + launch.context() + "]");
    installMenu(stage, pane);
    stage.setScene(new Scene(pane, 1300, 850));
    windows++;
    editors.put(identity, stage);
    boolean[] closing = {false};
    stage.setOnCloseRequest(
        event -> {
          event.consume();
          if (closing[0]) return;
          closing[0] = true;
          pane.flush()
              .thenCompose(v -> host.services().documents().unsaved())
              .whenComplete(
                  (drafts, error) ->
                      javafx.application.Platform.runLater(
                          () -> {
                            if (error != null) {
                              closing[0] = false;
                              new javafx.scene.control.Alert(
                                      javafx.scene.control.Alert.AlertType.ERROR,
                                      error.getMessage())
                                  .show();
                              return;
                            }
                            if (windows > 1 || drafts.isEmpty()) {
                              stage.setOnCloseRequest(null);
                              stage.close();
                              return;
                            }
                            var save = new javafx.scene.control.ButtonType("Save all");
                            var discard = new javafx.scene.control.ButtonType("Discard drafts");
                            var dialog =
                                new javafx.scene.control.Alert(
                                    javafx.scene.control.Alert.AlertType.CONFIRMATION,
                                    String.join(
                                        "\n",
                                        drafts.stream().map(d -> d.document().toString()).toList()),
                                    save,
                                    discard,
                                    javafx.scene.control.ButtonType.CANCEL);
                            dialog.setHeaderText("Unsaved FXML drafts");
                            var choice =
                                dialog.showAndWait().orElse(javafx.scene.control.ButtonType.CANCEL);
                            if (choice == javafx.scene.control.ButtonType.CANCEL) {
                              closing[0] = false;
                              return;
                            }
                            if (choice == discard) {
                              stage.setOnCloseRequest(null);
                              stage.close();
                              return;
                            }
                            Thread.ofVirtual()
                                .start(
                                    () -> {
                                      try {
                                        for (var draft : drafts)
                                          try (var document =
                                              host.services()
                                                  .documents()
                                                  .open(draft.document())
                                                  .toCompletableFuture()
                                                  .get()) {
                                            document
                                                .save(draft.revision())
                                                .toCompletableFuture()
                                                .get();
                                          }
                                        javafx.application.Platform.runLater(
                                            () -> {
                                              stage.setOnCloseRequest(null);
                                              stage.close();
                                            });
                                      } catch (Exception failure) {
                                        javafx.application.Platform.runLater(
                                            () -> {
                                              closing[0] = false;
                                              new javafx.scene.control.Alert(
                                                      javafx.scene.control.Alert.AlertType.ERROR,
                                                      "Save failed: " + failure.getMessage())
                                                  .show();
                                            });
                                      }
                                    });
                          }));
        });
    stage.setOnHidden(
        e -> {
          editors.remove(identity, stage);
          pane.close();
          if (--windows == 0) host.close();
        });
    stage.show();
  }

  /**
   * Runs the designer application entry point.
   *
   * @param args arguments passed by the launcher
   */
  public static void main(String[] args) {
    launch(args);
  }
}
