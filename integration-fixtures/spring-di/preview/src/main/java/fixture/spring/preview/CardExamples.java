package fixture.spring.preview;

import de.neitzel.fx.view.ViewDependencies;
import de.neitzel.fxdesigner.preview.PreviewProvider;
import de.neitzel.fxdesigner.preview.PreviewSession;
import fixture.spring.app.SpringBookContext;
import fixture.spring.model.Entry;

/** Supplies sample preview sessions for the card component. */
public final class CardExamples implements PreviewProvider<Entry, ViewDependencies> {

  /** Creates an instance of {@code CardExamples}. */
  public CardExamples() {}

  /** {@inheritDoc} */
  @Override
  public Class<Entry> modelType() { return Entry.class; }

  /** {@inheritDoc} */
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
