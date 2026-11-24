package fixture.components;

@jakarta.inject.Singleton
@de.neitzel.fx.view.ViewModelClass(PersonViewModel.class)
public class PersonController implements de.neitzel.fx.view.HasViewModel {
  static {
    System.setProperty("fixture.controller.initialized", "yes");
  }

  public Integer invalidComputed() {
    throw new AssertionError("Validation must not invoke methods");
  }

  public Object uncertainComputed() {
    return "Uncertain";
  }

  public static PersonController boundController;
  public final Greeting greeting;
  public de.neitzel.fx.view.ViewModel received;

  public PersonController(Greeting greeting) {
    this.greeting = greeting;
    System.setProperty("fixture.controllers", "constructed");
  }

  public void setViewModel(de.neitzel.fx.view.ViewModel vm) {
    received = vm;
    boundController = this;
  }

  public void action() {
    ((javafx.beans.property.Property) received.property("name")).setValue("Controller action");
  }

  public String greeting() {
    if (received == null) throw new IllegalStateException("No ViewModel before bindings");
    return greeting.text();
  }
}
