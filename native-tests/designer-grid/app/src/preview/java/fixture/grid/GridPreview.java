package fixture.grid;

import de.neitzel.fx.view.ViewDependencies;
import de.neitzel.fxdesigner.preview.PreviewProvider;
import de.neitzel.fxdesigner.preview.PreviewSession;
import java.util.concurrent.CompletionStage;

/** Creates and closes an independent H2 catalog in the Designer worker. */
public final class GridPreview implements PreviewProvider<Catalog, ViewDependencies> {
  /** Creates the provider through the target worker's preview discovery. */
  public GridPreview() {}

  @Override
  public Class<Catalog> modelType() {
    return Catalog.class;
  }

  @Override
  public PreviewSession<Catalog, ViewDependencies> open(String exampleId) throws Exception {
    var catalog = new Catalog();
    return new PreviewSession<>() {
      @Override
      public Catalog model() {
        return catalog;
      }

      @Override
      public ViewDependencies context() {
        return catalog.dependencies();
      }

      @Override
      public CompletionStage<Void> ready() {
        return catalog.rendered().thenAccept(value -> System.out.println("H2 DataGrid rendered: " + value));
      }

      @Override
      public void close() throws Exception {
        catalog.close();
      }
    };
  }
}
