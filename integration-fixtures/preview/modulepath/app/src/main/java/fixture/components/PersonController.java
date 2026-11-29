package fixture.components;

/** Fixture controller exposing actions and computed values for discovery. */
@jakarta.inject.Singleton
@de.neitzel.fx.view.ViewModelClass(PersonViewModel.class)
public class PersonController implements de.neitzel.fx.view.HasViewModel {
  static {
    System.setProperty("fixture.controller.initialized", "yes");
  }

  /**
   * Exposes a deliberately incompatible computed-binding signature.
   *
   * @return invalid computed result
   */
  public Integer invalidComputed() {
    throw new AssertionError("Validation must not invoke methods");
  }

  /**
   * Returns {@code Uncertain}.
   *
   * @return {@code Uncertain}
   */
  public Object uncertainComputed() {
    return "Uncertain";
  }

  /** Bound controller used by person controller. */
  public static PersonController boundController;
  /** Greeting used by person controller. */
  public final Greeting greeting;
  /** Received used by person controller. */
  public de.neitzel.fx.view.ViewModel received;

  /**
   * Initializes person controller with greeting.
   *
   * @param greeting greeting
   */
  public PersonController(Greeting greeting) {
    this.greeting = greeting;
    System.setProperty("fixture.controllers", "constructed");
  }

  /**
   * Updates the view model.
   *
   * @param vm view model
   */
  public void setViewModel(de.neitzel.fx.view.ViewModel vm) {
    received = vm;
    boundController = this;
  }

  /** Provides the action candidate inspected by the fixture. */
  public void action() {
    ((javafx.beans.property.Property) received.property("name")).setValue("Controller action");
  }

  /**
   * Provides the greeting exposed by the fixture's model or controller.
   *
   * @return greeting result
   */
  public String greeting() {
    if (received == null) throw new IllegalStateException("No ViewModel before bindings");
    return greeting.text();
  }
}
