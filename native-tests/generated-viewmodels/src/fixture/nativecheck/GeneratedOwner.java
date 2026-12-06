package fixture.nativecheck;

import fixture.model.GeneratedEmployee;
import fixture.model.GeneratedPerson;
import lombok.Getter;
import lombok.Setter;

/** Supplies nested Models so the generated accessors exercise runtime constructor selection. */
@Getter
@Setter
public class GeneratedOwner {
  /** Person with a configured handwritten ViewModel default. */
  private GeneratedPerson person = new GeneratedPerson();
  /** Employee with the more specific generated ViewModel default. */
  private GeneratedEmployee employee = new GeneratedEmployee();

  /** Creates an owner with a Person and an Employee. */
  public GeneratedOwner() {}
}
