package fixture.grid;

import de.neitzel.fx.view.LoadedView;
import de.neitzel.fx.view.ViewLoader;
import de.neitzel.fx.view.ViewModelContext;
import fixture.grid.generated.CatalogViewModel;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.stage.Stage;
import us.hebi.graalvm.reachability.annotations.ReachableFxResources;

/** Starts a standalone JavaFX process and reports the rendered H2 column. */
@ReachableFxResources(value = "/fixture/grid/Catalog.fxml", condition = Object.class)
public final class GridApplication {
  /** Keeps the entry point stateless. */
  private GridApplication() {}

  /**
   * Verifies the independently packaged FXML renders the expected cell.
   *
   * @param args expected cell value
   * @throws Exception if the application cannot load or render the fixture
   */
  public static void main(String[] args) throws Exception {
    if (args.length != 1) throw new IllegalArgumentException("Expected one rendered value");
    Platform.startup(() -> Platform.setImplicitExit(false));
    try (var catalog = new Catalog(); var window = fx(() -> show(catalog))) {
      String actual = catalog.rendered().get(25, TimeUnit.SECONDS);
      if (!args[0].equals(actual)) {
        throw new AssertionError("Expected " + args[0] + ", rendered " + actual);
      }
      System.out.println("H2 DataGrid rendered: " + actual);
    } finally {
      Platform.exit();
    }
  }

  /**
   * Displays the same packaged View and dependencies used by the preview.
   *
   * @param catalog H2 fixture Model and dependencies
   * @return owned presentation
   * @throws IllegalStateException if the View cannot load
   * @throws AssertionError if the generated ViewModel was not selected
   */
  private static GridWindow show(Catalog catalog) {
    var models = new ViewModelContext();
    try {
      var view = ViewLoader.loadWithDependencies(
          GridApplication.class.getResource("Catalog.fxml"), catalog, catalog.dependencies(), models);
      if (!(view.getViewModel() instanceof CatalogViewModel)) {
        throw new AssertionError("The View did not use the generated Catalog adapter");
      }
      var stage = new Stage();
      stage.setScene(new Scene(view.getRoot(), 420, 240));
      stage.show();
      return new GridWindow(models, view, stage);
    } catch (RuntimeException | Error failure) {
      try {
        models.close();
      } catch (RuntimeException cleanup) {
        failure.addSuppressed(cleanup);
      }
      throw failure;
    }
  }

  /**
   * Runs the action on the display thread and returns its result to main.
   *
   * @param <T> action result type
   * @param action View operation
   * @return value returned by the action
   * @throws Exception if the action fails or fails to complete
   */
  private static <T> T fx(Callable<T> action) throws Exception {
    var task = new FutureTask<>(action);
    Platform.runLater(task);
    return task.get(15, TimeUnit.SECONDS);
  }

  /**
   * Owns the visual state for one displayed View.
   *
   * @param models the managed ViewModel context
   * @param view the loaded FXML View
   * @param stage the JavaFX window owning the grid
   */
  private record GridWindow(ViewModelContext models, LoadedView view, Stage stage)
      implements AutoCloseable {
    /**
     * Closes the window and releases its managed View on the display thread.
     *
     * @throws Exception if release fails or does not complete
     */
    @Override
    public void close() throws Exception {
      fx(() -> {
        try (var context = models; var loaded = view) {
          stage.close();
        }
        return null;
      });
    }
  }
}
