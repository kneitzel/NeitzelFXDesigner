package fixture.components;

/** Fixture view model supplying observable values and commands to the person view. */
public class PersonViewModel extends de.neitzel.fx.view.ViewModel {
  static {
    System.setProperty("fixture.viewmodel.initialized", "yes");
  }

  /** Observable badge exposed to JavaFX bindings. */
  private final javafx.beans.property.StringProperty badge =
      new javafx.beans.property.SimpleStringProperty("Custom badge");

  /**
   * Exposes the observable badge property for JavaFX bindings.
   *
   * @return badge
   */
  public javafx.beans.property.StringProperty badgeProperty() {
    return badge;
  }

  /**
   * Exposes the observable name property for JavaFX bindings.
   *
   * @return observable property for name
   */
  public javafx.beans.property.IntegerProperty nameProperty() {
    throw new AssertionError("Model name must win");
  }

  /**
   * Creates person view model from model.
   *
   * @param model application model exposed to the view
   */
  public PersonViewModel(Object model) {
    super(model);
  }
}
