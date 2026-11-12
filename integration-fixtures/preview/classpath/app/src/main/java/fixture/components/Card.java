package fixture.components;

@jakarta.inject.Singleton
public class Card extends javafx.scene.layout.VBox implements de.neitzel.fx.view.HasViewModel {
  public final Greeting greeting;
  private final javafx.beans.property.ObjectProperty<Object> model =
      new javafx.beans.property.SimpleObjectProperty<>();
  @javafx.fxml.FXML private javafx.scene.control.Label captionLabel;
  @javafx.fxml.FXML private javafx.scene.control.TextField street;
  public de.neitzel.fx.view.ViewModel received;
  public boolean injected;

  public Card(Greeting greeting) {
    this.greeting = greeting;
  }

  @javafx.fxml.FXML
  public void initialize() {
    injected = true;
    captionLabel.setText(greeting.prefix);
  }

  public String getCaption() {
    return captionLabel.getText();
  }

  public void setCaption(String value) {
    if (!injected) throw new IllegalStateException("Caption applied before injection");
    captionLabel.setText(value);
  }

  public javafx.beans.property.ObjectProperty<Object> modelProperty() {
    return model;
  }

  public Object getModel() {
    return model.get();
  }

  public void setModel(Object value) {
    model.set(value);
  }

  public void setViewModel(de.neitzel.fx.view.ViewModel vm) {
    received = vm;
  }

  public javafx.scene.control.TextField street() {
    return street;
  }
}
