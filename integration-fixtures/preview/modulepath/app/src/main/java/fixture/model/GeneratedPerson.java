package fixture.model;

/** Fixture model selected for typed view-model generation. */
public class GeneratedPerson {

  /** Creates an instance of {@code GeneratedPerson}. */
  public GeneratedPerson() {}
  static {
    System.setProperty("fixture.generated.initialized", "yes");
  }

  /** Name used for lookup or display. */
  private String name = "Generated sample";
  /** Local installation or fixture-model home address. */
  private GeneratedAddress home = new GeneratedAddress();
  /** Visits retained for generated person. */
  private java.util.List<GeneratedAddress> visits = new java.util.ArrayList<>();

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
   * @param v instance of {@code String} used for set name
   */
  public void setName(String v) {
    name = v;
  }

  /**
   * Returns local installation or fixture-model home address.
   *
   * @return local installation or fixture-model home address
   */
  public GeneratedAddress getHome() {
    return home;
  }

  /**
   * Updates the home.
   *
   * @param v generated address model supplying the bound value
   */
  public void setHome(GeneratedAddress v) {
    home = v;
  }

  /**
   * Returns visits.
   *
   * @return visits
   */
  public java.util.List<GeneratedAddress> getVisits() {
    return visits;
  }

  /**
   * Updates the visits.
   *
   * @param v instance of {@code java.util.List<GeneratedAddress>} used for set visits
   */
  public void setVisits(java.util.List<GeneratedAddress> v) {
    visits = v;
  }
}
