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
  /** Service used by entry panel. */
  private final FixtureService service;
  /** Application model exposed to the view. */
  private final ObjectProperty<Entry> model = new SimpleObjectProperty<>(this, "model");

  /**
   * Initializes entry panel with service.
   *
   * @param service service
   */
  @Inject
  public EntryPanel(FixtureService service) {
    this.service = service;
    service.created(this);
  }

  /**
   * Exposes the observable model property for JavaFX bindings.
   *
   * @return application model exposed to the view
   */
  public ObjectProperty<Entry> modelProperty() { return model; }

  /**
   * Returns current value of the model property.
   *
   * @return current value of the model property
   */
  public Entry getModel() { return model.get(); }

  /**
   * Updates the model.
   *
   * @param entry entry
   */
  public void setModel(Entry entry) { model.set(entry); }

  /** Releases resources owned by the editor. */
  @PreDestroy
  public void dispose() { service.release(this); }
}
