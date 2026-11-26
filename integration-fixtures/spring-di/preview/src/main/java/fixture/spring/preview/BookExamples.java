package fixture.spring.preview;

import de.neitzel.fx.view.ViewDependencies;
import de.neitzel.fxdesigner.preview.PreviewProvider;
import de.neitzel.fxdesigner.preview.PreviewSession;
import fixture.spring.app.FixtureService;
import fixture.spring.app.SpringBookContext;
import fixture.spring.model.Book;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

public final class BookExamples implements PreviewProvider<Book, ViewDependencies> {

  private static FixtureService lastService;

  public static FixtureService lastService() { return lastService; }

  @Override
  public Class<Book> modelType() { return Book.class; }

  @Override
  public PreviewSession<Book, ViewDependencies> open(String id) {
    var book = Book.sample("Preview contact book");
    var spring = SpringBookContext.open("Preview service");
    lastService = spring.service();
    return new PreviewSession<>() {
      @Override
      public Book model() { return book; }

      @Override
      public ViewDependencies context() { return spring.dependencies(); }

      @Override
      public CompletionStage<Void> ready() {
        if (id.equals("cancel")) return new CompletableFuture<>();
        if (id.equals("readiness")) return CompletableFuture.failedFuture(new IllegalStateException("Example failed"));
        return PreviewSession.super.ready();
      }

      @Override
      public void close() { spring.close(); }
    };
  }
}
