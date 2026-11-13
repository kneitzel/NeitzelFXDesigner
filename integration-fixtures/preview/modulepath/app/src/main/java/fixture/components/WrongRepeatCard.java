package fixture.components;

public class WrongRepeatCard extends javafx.scene.layout.VBox {
  static {
    System.setProperty("fixture.repeat.initialized", "yes");
  }

  public javafx.beans.property.ObjectProperty<Object> modelProperty() {
    throw new AssertionError("Discovery invoked Component");
  }
}
