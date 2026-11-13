package fixture.components;

public class BadgeViewModel extends de.neitzel.fx.view.ViewModel {
  public BadgeViewModel(fixture.model.Address model) {
    super(model);
  }

  public javafx.beans.property.StringProperty badgeProperty() {
    throw new AssertionError("Metadata must not invoke accessor");
  }
}
