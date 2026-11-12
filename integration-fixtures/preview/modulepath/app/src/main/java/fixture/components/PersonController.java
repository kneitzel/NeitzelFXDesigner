package fixture.components;

@jakarta.inject.Singleton
@de.neitzel.fx.view.ViewModelClass(PersonViewModel.class)
public class PersonController implements de.neitzel.fx.view.HasViewModel {
  public final Greeting greeting;
  public de.neitzel.fx.view.ViewModel received;

  public PersonController(Greeting greeting) {
    this.greeting = greeting;
    System.setProperty("fixture.controllers", "constructed");
  }

  public void setViewModel(de.neitzel.fx.view.ViewModel vm) {
    received = vm;
  }

  public void action() {
    ((javafx.beans.property.Property) received.property("name")).setValue("Controller action");
  }

  public String greeting() {
    if (received == null) throw new IllegalStateException("No ViewModel before bindings");
    return greeting.text();
  }
}
