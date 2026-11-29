package fixture.spring.ui;

import fixture.spring.app.FixtureService;
import fixture.spring.model.Entry;
import jakarta.annotation.PreDestroy;
import jakarta.inject.Inject;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.layout.VBox;

/** Container supplied by the Spring fixture for the preview's entry components. */
public final class EntryPanel extends VBox {
  /** Fixture or application service used by this view. */
  private final FixtureService service;
  /** Application model exposed to the view. */
  private final ObjectProperty<Entry> model = new SimpleObjectProperty<>(this, "model");

  /**
   * Initializes entry panel with service.
   *
   * @param service fixture or application service used by this view
   */
  @Inject
  public EntryPanel(FixtureService service) {
    this.service = service;
    service.created(this);
  }

  /**
   * Exposes the observable model property for JavaFX bindings.
   *
   * @return observable model reference used by JavaFX bindings
   */
  public ObjectProperty<Entry> modelProperty() { return model; }

  /**
   * Returns model attached to this component.
   *
   * @return model attached to this component
   */
  public Entry getModel() { return model.get(); }

  /**
   * Updates the model.
   *
   * @param entry selected record within the fixture model or source index
   */
  public void setModel(Entry entry) { model.set(entry); }

  /** Releases resources owned by the editor. */
  @PreDestroy
  public void dispose() { service.release(this); }
}
