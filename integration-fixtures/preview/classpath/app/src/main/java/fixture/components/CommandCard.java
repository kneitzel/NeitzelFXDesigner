package fixture.components;

@jakarta.inject.Singleton
@de.neitzel.fx.view.ViewModelClass(CommandCard.Model.class)
public class CommandCard extends javafx.scene.layout.VBox {
  private final javafx.beans.property.ObjectProperty<fixture.model.Address> model =
      new javafx.beans.property.SimpleObjectProperty<>();

  public javafx.beans.property.ObjectProperty<fixture.model.Address> modelProperty() {
    return model;
  }

  public static class Model extends de.neitzel.fx.view.ViewModel {
    private final de.neitzel.fx.view.Command run;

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

    public de.neitzel.fx.view.Command getRun() {
      return run;
    }
  }
}
