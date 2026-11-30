package fixture.components;

/** Alternative view model used to verify that the selected runtime type drives discovery. */
public class ReplacementViewModel {
  static {
    System.setProperty("fixture.replacement.initialized", "yes");
  }

  /**
   * Exposes the observable badge property for JavaFX bindings.
   * <p>
   * Observable badge exposed to JavaFX bindings.
   */
  private final javafx.beans.property.StringProperty badge =
      new javafx.beans.property.SimpleStringProperty("Replacement badge");

  /**
   * Creates replacement view model from model.
   *
   * @param model application model exposed to the view
   */
  public ReplacementViewModel(fixture.model.Person model) {}

  public javafx.beans.property.StringProperty badgeProperty() {
    return badge;
  }
}
