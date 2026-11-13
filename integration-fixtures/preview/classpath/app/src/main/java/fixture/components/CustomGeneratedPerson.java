package fixture.components;

public final class CustomGeneratedPerson extends fixture.generated.GeneratedPersonViewModel {
  public CustomGeneratedPerson(fixture.model.GeneratedPerson model) {
    super(model);
  }

  public String greeting() {
    return "Hello " + getName();
  }
}
