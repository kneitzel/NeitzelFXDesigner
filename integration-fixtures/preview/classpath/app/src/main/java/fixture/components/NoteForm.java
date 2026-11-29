package fixture.components;

/** Fixture component whose note property participates in view binding checks. */
@jakarta.inject.Singleton
public class NoteForm extends javafx.scene.layout.VBox {
  /** Application model exposed to the view. */
  private final javafx.beans.property.ObjectProperty<Object> model =
      new javafx.beans.property.SimpleObjectProperty<>();

  /**
   * Exposes the observable model property for JavaFX bindings.
   *
   * @return application model exposed to the view
   */
  public javafx.beans.property.ObjectProperty<Object> modelProperty() {
    return model;
  }

  /**
   * Returns current value of the model property.
   *
   * @return current value of the model property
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
