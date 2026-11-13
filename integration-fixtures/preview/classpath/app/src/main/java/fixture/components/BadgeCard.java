package fixture.components;

@jakarta.inject.Singleton
@de.neitzel.fx.view.ViewModelClass(BadgeViewModel.class)
public class BadgeCard extends javafx.scene.layout.VBox {
  static {
    System.setProperty("fixture.badgecard.initialized", "yes");
  }

  private final javafx.beans.property.ObjectProperty<Object> model =
      new javafx.beans.property.SimpleObjectProperty<>();

  public javafx.beans.property.ObjectProperty<Object> modelProperty() {
    return model;
  }

  public String caption() {
    throw new AssertionError("Metadata must not invoke Component method");
  }
}
