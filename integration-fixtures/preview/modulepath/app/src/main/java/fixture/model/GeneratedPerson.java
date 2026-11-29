package fixture.model;

/** Fixture model selected for typed view-model generation. */
public class GeneratedPerson {
  static {
    System.setProperty("fixture.generated.initialized", "yes");
  }

  /** Name used for lookup or display. */
  private String name = "Generated sample";
  /** Home used by generated person. */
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
   * @param v text used for set name
   */
  public void setName(String v) {
    name = v;
  }

  /**
   * Returns home.
   *
   * @return home
   */
  public GeneratedAddress getHome() {
    return home;
  }

  /**
   * Updates the home.
   *
   * @param v generated address used by set home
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
   * @param v ordered entries used by set visits
   */
  public void setVisits(java.util.List<GeneratedAddress> v) {
    visits = v;
  }
}
