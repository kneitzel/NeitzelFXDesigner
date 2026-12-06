package fixture.grid;

import de.neitzel.fx.view.DataGrid;
import fixture.stock.Stock;
import javafx.animation.AnimationTimer;
import javafx.fxml.FXML;
import javafx.scene.control.Label;

/** Connects the declarative column to the H2 source and observes its displayed cell. */
public final class CatalogController {
  /** Catalog and report for this view's private H2 instance. */
  private final Catalog model;
  /** Observes the actual cell after each JavaFX pulse until its value appears. */
  private AnimationTimer observation;

  /** Receives the DataGrid definition from Catalog.fxml. */
  @FXML private DataGrid<Long, Stock> catalog;

  /**
   * Creates the controller for one owned catalog.
   *
   * @param model catalog created by the native application or Designer preview
   */
  CatalogController(Catalog model) {
    this.model = model;
  }

  /** Connects the source and requests the first page after FXML injection. */
  @FXML
  private void initialize() {
    catalog.setSource(model.source());
    catalog.stateProperty().addListener((state, previous, current) -> {
      if (current.error() != null) model.rendered().completeExceptionally(current.error());
    });
    observation = new AnimationTimer() {
      @Override
      public void handle(long now) {
        catalog.lookupAll(".label").stream()
            .filter(Label.class::isInstance)
            .map(Label.class::cast)
            .map(Label::getText)
            .filter(value -> "Fjord Lantern".equals(value) || "Lighting Department".equals(value))
            .findFirst()
            .ifPresent(value -> {
              stop();
              model.rendered().complete(value);
            });
      }
    };
    observation.start();
    catalog.refresh();
  }

  /** Releases pending queries and cell observation when the owning view closes. */
  void close() {
    if (observation != null) observation.stop();
    if (catalog != null) catalog.close();
  }
}
