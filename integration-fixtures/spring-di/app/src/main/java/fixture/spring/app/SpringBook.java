package fixture.spring.app;

import de.neitzel.fx.view.ViewLoader;
import de.neitzel.fx.view.ViewModelContext;
import fixture.spring.model.Book;
import fixture.spring.ui.BookController;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;

public final class SpringBook extends Application {
  private SpringBookContext context;
  private final ViewModelContext models = new ViewModelContext();

  public static void main(String[] args) { launch(args); }

  @Override
  public void start(Stage stage) {
    context = SpringBookContext.open("Application service");
    var view = ViewLoader.loadWithDependencies(BookController.class.getResource("Book.fxml"),
        Book.sample("Spring contact book"), context.dependencies(), models);
    stage.setTitle("Spring contact book");
    stage.setScene(new Scene(view.getRoot(), 660, 500));
    stage.show();
  }

  @Override
  public void stop() {
    try {
      models.close();
    } finally {
      if (context != null) context.close();
    }
  }
}
