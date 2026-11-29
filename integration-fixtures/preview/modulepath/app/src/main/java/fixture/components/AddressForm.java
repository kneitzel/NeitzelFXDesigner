package fixture.components;

/** Fixture view exposing nested address attributes to the binding inspector. */
@jakarta.inject.Singleton
public class AddressForm extends javafx.scene.layout.VBox {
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

  /** Nested used by address form. */
  @javafx.fxml.FXML private NoteForm nested;

  /** Completes setup after the FXML loader has injected the controls. */
  public void initialize() {
    nested.modelProperty().bind(model);
  }
}
