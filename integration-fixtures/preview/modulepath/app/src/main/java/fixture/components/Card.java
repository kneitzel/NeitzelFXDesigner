package fixture.components;

/** Application-side fixture component loaded in the target preview process. */
@jakarta.inject.Singleton
public class Card extends javafx.scene.layout.VBox implements de.neitzel.fx.view.HasViewModel {
  /** Greeting used by card. */
  public final Greeting greeting;
  /** Application model exposed to the view. */
  private final javafx.beans.property.ObjectProperty<Object> model =
      new javafx.beans.property.SimpleObjectProperty<>();
  /** Caption label used by card. */
  @javafx.fxml.FXML private javafx.scene.control.Label captionLabel;
  /** Street name as entered in the address editor. */
  @javafx.fxml.FXML private javafx.scene.control.TextField street;
  /** Received used by card. */
  public de.neitzel.fx.view.ViewModel received;
  /** Whether injected applies. */
  public boolean injected;

  /**
   * Initializes card with greeting.
   *
   * @param greeting greeting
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

  /**
   * Updates the view model.
   *
   * @param vm view model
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
