package fixture.spring.app;

import de.neitzel.fx.view.ViewLoader;
import de.neitzel.fx.view.ViewModelContext;
import fixture.spring.model.Book;
import fixture.spring.ui.BookController;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;

/** Spring-backed preview application model. */
public final class SpringBook extends Application {

  /** Creates an instance of {@code SpringBook}. */
  public SpringBook() {}

  /** Designer configuration context. */
  private SpringBookContext context;
  /** Model declarations selected for compilation or discovery. */
  private final ViewModelContext models = new ViewModelContext();

  /**
   * Runs the spring book integration scenario.
   *
   * @param args arguments passed by the launcher
   */
  public static void main(String[] args) { launch(args); }

  /** {@inheritDoc} */
  @Override
  public void start(Stage stage) {
    context = SpringBookContext.open("Application service");
    var view = ViewLoader.loadWithDependencies(BookController.class.getResource("Book.fxml"),
        Book.sample("Spring contact book"), context.dependencies(), models);
    stage.setTitle("Spring contact book");
    stage.setScene(new Scene(view.getRoot(), 660, 500));
    stage.show();
  }

  /** {@inheritDoc} */
  @Override
  public void stop() {
    try {
      models.close();
    } finally {
      if (context != null) context.close();
    }
  }
}
