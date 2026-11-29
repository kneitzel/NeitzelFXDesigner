package fixture.model;

/** Fixture model exercising inherited generated properties. */
public class GeneratedEmployee extends GeneratedPerson {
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
   * @param v integer used by set salary
   */
  public void setSalary(int v) {
    salary = v;
  }
}
