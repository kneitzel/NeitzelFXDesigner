package fixture.model;

/** Fixture model exercising inherited generated properties. */
public class GeneratedEmployee extends GeneratedPerson {

  /** Creates an instance of {@code GeneratedEmployee}. */
  public GeneratedEmployee() {}

  /** Salary used by generated employee. */
  private int salary = 42;

  /**
   * Returns salary.
   *
   * @return salary
   */
  public int getSalary() {
    return salary;
  }

  /**
   * Updates the salary.
   *
   * @param v numeric value used by the requested operation
   */
  public void setSalary(int v) {
    salary = v;
  }
}
