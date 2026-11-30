package fixture.components;

/** Fixture row component used when expanding a bound collection. */
@jakarta.inject.Singleton
public class VisitRow extends javafx.scene.layout.HBox {

  /** Creates an instance of {@code VisitRow}. */
  public VisitRow() {}

  /** Application model exposed to the view. */
  private final javafx.beans.property.ObjectProperty<Object> model =
      new javafx.beans.property.SimpleObjectProperty<>();

  /**
   * Exposes the observable model property for JavaFX bindings.
   *
   * @return observable model reference used by JavaFX bindings
   */
  public javafx.beans.property.ObjectProperty<Object> modelProperty() {
    return model;
  }

  /**
   * Returns model attached to this component.
   *
   * @return model attached to this component
   */
  public Object getModel() {
    return model.get();
  }

  /**
   * Updates the model.
   *
   * @param value new model value
   */
  public void setModel(Object value) {
    model.set(value);
  }
}
