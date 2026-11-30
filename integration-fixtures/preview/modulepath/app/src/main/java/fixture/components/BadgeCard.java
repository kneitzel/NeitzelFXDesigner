package fixture.components;

/** Fixture component exposing badge and caption values for binding discovery. */
@jakarta.inject.Singleton
@de.neitzel.fx.view.ViewModelClass(BadgeViewModel.class)
public class BadgeCard extends javafx.scene.layout.VBox {

  /** Creates an instance of {@code BadgeCard}. */
  public BadgeCard() {}
  static {
    System.setProperty("fixture.badgecard.initialized", "yes");
  }

  /** Application model exposed to the view. */
  private final javafx.beans.property.ObjectProperty<Object> model =
      new javafx.beans.property.SimpleObjectProperty<>();

  /**
   * Exposes the observable model property for JavaFX bindings.
   *
   * @return observable model reference used by JavaFX bindings
   */
  public javafx.beans.property.ObjectProperty<Object> modelProperty() {
    return model;
  }

  /**
   * Supplies the computed caption exposed by the fixture.
   *
   * @return the computed caption exposed by the fixture
   */
  public String caption() {
    throw new AssertionError("Metadata must not invoke Component method");
  }
}
