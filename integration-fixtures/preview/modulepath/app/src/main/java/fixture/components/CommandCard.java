package fixture.components;

/** Fixture component used to discover and execute command bindings. */
@jakarta.inject.Singleton
@de.neitzel.fx.view.ViewModelClass(CommandCard.Model.class)
public class CommandCard extends javafx.scene.layout.VBox {

  /** Creates an instance of {@code CommandCard}. */
  public CommandCard() {}

  /** Application model exposed to the view. */
  private final javafx.beans.property.ObjectProperty<fixture.model.Address> model =
      new javafx.beans.property.SimpleObjectProperty<>();

  /**
   * Exposes the observable model property for JavaFX bindings.
   *
   * @return observable model reference used by JavaFX bindings
   */
  public javafx.beans.property.ObjectProperty<fixture.model.Address> modelProperty() {
    return model;
  }

  /** Fixture model used to exercise command card. */
  public static class Model extends de.neitzel.fx.view.ViewModel {
    /** Active execution whose cancellation and completion are tracked. */
    private final de.neitzel.fx.view.Command run;

    /**
     * Creates model from model.
     *
     * @param model application model exposed to the view
     */
    public Model(fixture.model.Address model) {
      super(model);
      var enabled = new javafx.beans.property.SimpleBooleanProperty(true);
      run =
          new de.neitzel.fx.view.Command(
              enabled,
              () -> {
                model.setStreet("Command executed");
                enabled.set(false);
              });
    }

    /**
     * Returns active execution whose cancellation and completion are tracked.
     *
     * @return active execution whose cancellation and completion are tracked
     */
    public de.neitzel.fx.view.Command getRun() {
      return run;
    }
  }
}
