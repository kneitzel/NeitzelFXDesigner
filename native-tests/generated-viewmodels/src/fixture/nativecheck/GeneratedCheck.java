package fixture.nativecheck;

import de.neitzel.fx.view.ViewModelDefaults;
import fixture.components.CustomGeneratedPerson;
import fixture.generated.GeneratedEmployeeViewModel;
import fixture.generated.GeneratedOwnerViewModel;
import fixture.generated.GeneratedPersonViewModel;
import fixture.model.GeneratedPerson;

/** Verifies the behavior of an application JAR produced by the Model processor. */
public final class GeneratedCheck {
  /** Prevents construction of this command-line entry point. */
  private GeneratedCheck() {}

  /**
   * Checks registry selection, property identity, write-back, collections and a nested cycle.
   *
   * @param args command-line arguments unused by the fixture
   */
  public static void main(String[] args) {
    var owner = new GeneratedOwner();
    var person = owner.getPerson();
    person.setHome(new CustomGeneratedAddress.TemporaryAddress());
    person.getHome().setNext(person.getHome());
    person.getVisits().add(person.getHome());

    var root = new GeneratedOwnerViewModel(owner);
    require(root.getPerson() instanceof CustomGeneratedPerson, "configured default");
    var viewModel = (CustomGeneratedPerson) root.getPerson();
    require(viewModel.nameProperty() == viewModel.property("name"), "stored property identity");
    viewModel.nameProperty().set("Bea");
    require("Bea".equals(person.getName()) && "Hello Bea".equals(viewModel.greeting()),
        "property write-back and custom behavior");

    var child = viewModel.getHome();
    require(child instanceof CustomGeneratedAddress custom && custom.usedTemporaryConstructor(),
        "most-specific constructor for an unregistered runtime subtype");
    child.setStreet("Ost");
    require("Ost".equals(person.getHome().getStreet()), "child write-back");
    require(child.getNext() == child, "cyclic child identity");
    require(viewModel.getVisits().getFirst() == person.getHome(), "list element identity");

    GeneratedEmployeeViewModel employee = root.getEmployee();
    employee.setSalary(55);
    employee.setName("Inherited");
    require(owner.getEmployee().getSalary() == 55 && "Inherited".equals(owner.getEmployee().getName()),
        "specific subtype and inherited setter");

    ClassLoader loader = GeneratedPerson.class.getClassLoader();
    require(ViewModelDefaults.select(GeneratedPerson.class, GeneratedPersonViewModel.class, loader)
        == GeneratedPersonViewModel.class, "explicit adapter overrides the registry default");
    System.out.println("Generated ViewModel contract passed");
  }

  /**
   * Fails the program when the generated adapter violates its observable contract.
   *
   * @param condition result of the operation under test
   * @param behavior contract required to pass
   */
  private static void require(boolean condition, String behavior) {
    if (!condition) throw new AssertionError(behavior);
  }
}
