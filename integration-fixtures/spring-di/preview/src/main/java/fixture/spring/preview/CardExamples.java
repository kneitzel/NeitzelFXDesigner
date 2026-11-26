package fixture.spring.preview;

import de.neitzel.fx.view.ViewDependencies;
import de.neitzel.fxdesigner.preview.PreviewProvider;
import de.neitzel.fxdesigner.preview.PreviewSession;
import fixture.spring.app.SpringBookContext;
import fixture.spring.model.Entry;

public final class CardExamples implements PreviewProvider<Entry, ViewDependencies> {

  @Override
  public Class<Entry> modelType() { return Entry.class; }

  @Override
  public PreviewSession<Entry, ViewDependencies> open(String id) {
    var model = new Entry("Preview entry");
    var spring = SpringBookContext.open("Card preview service");
    return new PreviewSession<>() {
      @Override
      public Entry model() { return model; }

      @Override
      public ViewDependencies context() { return spring.dependencies(); }

      @Override
      public void close() { spring.close(); }
    };
  }
}
