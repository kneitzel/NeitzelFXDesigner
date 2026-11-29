package fixture.components;

/** Fixture subclass exercising handwritten behavior on a generated view model. */
public final class CustomGeneratedPerson extends fixture.generated.GeneratedPersonViewModel {
  /**
   * Creates custom generated person from model.
   *
   * @param model application model exposed to the view
   */
  public CustomGeneratedPerson(fixture.model.GeneratedPerson model) {
    super(model);
  }

  /**
   * Provides the greeting exposed by the fixture's model or controller.
   *
   * @return fixture bean supplying the greeting shown in the view
   */
  public String greeting() {
    return "Hello " + getName();
  }
}
