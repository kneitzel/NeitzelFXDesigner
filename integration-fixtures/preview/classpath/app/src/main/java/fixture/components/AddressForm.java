package fixture.components;

@jakarta.inject.Singleton
public class AddressForm extends javafx.scene.layout.VBox {
  private final javafx.beans.property.ObjectProperty<Object> model =
      new javafx.beans.property.SimpleObjectProperty<>();

  public javafx.beans.property.ObjectProperty<Object> modelProperty() {
    return model;
  }

  public Object getModel() {
    return model.get();
  }

  public void setModel(Object value) {
    model.set(value);
  }

  @javafx.fxml.FXML private NoteForm nested;

  public void initialize() {
    nested.modelProperty().bind(model);
  }
}
