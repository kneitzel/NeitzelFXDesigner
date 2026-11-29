package fixture.components;

/** Fixture view model exposing the computed properties used by the badge component. */
public class BadgeViewModel extends de.neitzel.fx.view.ViewModel {
  /**
   * Creates badge view model from model.
   *
   * @param model application model exposed to the view
   */
  public BadgeViewModel(fixture.model.Address model) {
    super(model);
  }

  /**
   * Exposes the observable badge property for JavaFX bindings.
   *
   * @return observable property for badge
   */
  public javafx.beans.property.StringProperty badgeProperty() {
    throw new AssertionError("Metadata must not invoke accessor");
  }
}
