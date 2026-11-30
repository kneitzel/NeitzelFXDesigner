package fixture.components;

/** Fixture component with a model incompatible with the repeated collection element. */
public class WrongRepeatCard extends javafx.scene.layout.VBox {

  /** Creates an instance of {@code WrongRepeatCard}. */
  public WrongRepeatCard() {}
  static {
    System.setProperty("fixture.repeat.initialized", "yes");
  }

  /**
   * Exposes the observable model property for JavaFX bindings.
   *
   * @return observable model reference used by JavaFX bindings
   */
  public javafx.beans.property.ObjectProperty<Object> modelProperty() {
    throw new AssertionError("Discovery invoked Component");
  }
}
