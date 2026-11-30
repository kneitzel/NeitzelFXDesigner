package fixture.components;

/** Fixture component whose note property participates in view binding checks. */
@jakarta.inject.Singleton
public class NoteForm extends javafx.scene.layout.VBox {

  /** Creates an instance of {@code NoteForm}. */
  public NoteForm() {}

  /**
   * Exposes the observable model property for JavaFX bindings.
   * <p>
   * Application model exposed to the view.
   */
  private final javafx.beans.property.ObjectProperty<Object> model =
      new javafx.beans.property.SimpleObjectProperty<>();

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
