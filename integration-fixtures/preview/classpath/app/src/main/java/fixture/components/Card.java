package fixture.components;

/** Application-side fixture component loaded in the target preview process. */
@jakarta.inject.Singleton
public class Card extends javafx.scene.layout.VBox implements de.neitzel.fx.view.HasViewModel {
  /** Fixture bean supplying the greeting shown in the view. */
  public final Greeting greeting;
  /** Application model exposed to the view. */
  private final javafx.beans.property.ObjectProperty<Object> model =
      new javafx.beans.property.SimpleObjectProperty<>();
  /** Label displaying the bound component caption. */
  @javafx.fxml.FXML private javafx.scene.control.Label captionLabel;
  /** Street name as entered in the address editor. */
  @javafx.fxml.FXML private javafx.scene.control.TextField street;
  /** Messages or values observed by the test receiver. */
  public de.neitzel.fx.view.ViewModel received;
  /** Whether injected applies. */
  public boolean injected;

  /**
   * Initializes card with greeting.
   *
   * @param greeting fixture bean supplying the greeting shown in the view
   */
  public Card(Greeting greeting) {
    this.greeting = greeting;
  }

  /** Completes setup after the FXML loader has injected the controls. */
  @javafx.fxml.FXML
  public void initialize() {
    injected = true;
    captionLabel.setText(greeting.prefix);
  }

  /**
   * Returns caption.
   *
   * @return caption
   */
  public String getCaption() {
    return captionLabel.getText();
  }

  /**
   * Updates the caption.
   *
   * @param value new caption value
   */
  public void setCaption(String value) {
    if (!injected) throw new IllegalStateException("Caption applied before injection");
    captionLabel.setText(value);
  }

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

  /**
   * Updates the view model.
   *
   * @param vm view model resolved for the fixture component
   */
  public void setViewModel(de.neitzel.fx.view.ViewModel vm) {
    received = vm;
  }

  /**
   * Returns street name as entered in the address editor.
   *
   * @return street name as entered in the address editor
   */
  public javafx.scene.control.TextField street() {
    return street;
  }
}
