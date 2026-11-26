package fixture.spring.ui;

import fixture.spring.app.FixtureService;
import fixture.spring.model.Entry;
import jakarta.annotation.PreDestroy;
import jakarta.inject.Inject;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.layout.VBox;

public final class EntryPanel extends VBox {
  private final FixtureService service;
  private final ObjectProperty<Entry> model = new SimpleObjectProperty<>(this, "model");

  @Inject
  public EntryPanel(FixtureService service) {
    this.service = service;
    service.created(this);
  }

  public ObjectProperty<Entry> modelProperty() { return model; }

  public Entry getModel() { return model.get(); }

  public void setModel(Entry entry) { model.set(entry); }

  @PreDestroy
  public void dispose() { service.release(this); }
}
