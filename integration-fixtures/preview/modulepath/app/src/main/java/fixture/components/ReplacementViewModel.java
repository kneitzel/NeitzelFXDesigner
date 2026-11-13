package fixture.components;

public class ReplacementViewModel {
  static {
    System.setProperty("fixture.replacement.initialized", "yes");
  }

  private final javafx.beans.property.StringProperty badge =
      new javafx.beans.property.SimpleStringProperty("Replacement badge");

  public ReplacementViewModel(fixture.model.Person model) {}

  public javafx.beans.property.StringProperty badgeProperty() {
    return badge;
  }
}
