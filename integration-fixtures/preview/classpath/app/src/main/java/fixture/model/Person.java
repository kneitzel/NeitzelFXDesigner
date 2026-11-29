package fixture.model;

/** Fixture application model with attributes used for target-side discovery. */
public class Person {
  static {
    System.setProperty("fixture.person.initialized", "yes");
  }

  /** Visits retained for person. */
  private java.util.List<Address> visits = new java.util.ArrayList<>();

  /**
   * Returns visits.
   *
   * @return visits
   */
  public java.util.List<Address> getVisits() {
    return visits;
  }

  /**
   * Updates the visits.
   *
   * @param value new visits value
   */
  public void setVisits(java.util.List<Address> value) {
    visits = value;
  }

  /** Rank used by person. */
  private int rank = 7;

  /**
   * Returns rank.
   *
   * @return rank
   */
  public int getRank() {
    return rank;
  }

  /**
   * Updates the rank.
   *
   * @param value new rank value
   */
  public void setRank(int value) {
    rank = value;
  }

  /** Name used for lookup or display. */
  private String name = "Ada";
  /** Local installation or fixture-model home address. */
  private Address home = new Address();

  /** Creates an empty person for editing or deserialization. */
  public Person() {
    System.setProperty(
        "fixture.models",
        Integer.toString(Integer.parseInt(System.getProperty("fixture.models", "0")) + 1));
  }

  /**
   * Returns name used for lookup or display.
   *
   * @return name used for lookup or display
   */
  public String getName() {
    return name;
  }

  /**
   * Updates the name.
   *
   * @param name name used for lookup or display
   */
  public void setName(String name) {
    this.name = name;
  }

  /**
   * Returns local installation or fixture-model home address.
   *
   * @return local installation or fixture-model home address
   */
  public Address getHome() {
    return home;
  }

  /**
   * Updates the home.
   *
   * @param home local installation or fixture-model home address
   */
  public void setHome(Address home) {
    this.home = home;
  }
}
