package fixture.components;

public class PersonViewModel extends de.neitzel.fx.view.ViewModel {
  static {
    System.setProperty("fixture.viewmodel.initialized", "yes");
  }

  private final javafx.beans.property.StringProperty badge =
      new javafx.beans.property.SimpleStringProperty("Custom badge");

  public javafx.beans.property.StringProperty badgeProperty() {
    return badge;
  }

  public javafx.beans.property.IntegerProperty nameProperty() {
    throw new AssertionError("Model name must win");
  }

  public PersonViewModel(Object model) {
    super(model);
  }
}
