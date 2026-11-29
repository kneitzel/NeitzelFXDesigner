package fixture.spring.model;

/** One model entry displayed in the Spring fixture's book view. */
public final class Entry {
  /** Name used for lookup or display. */
  private String name;
  /** Detail element of the selected fixture entry. */
  private Entry detail;

  /**
   * Initializes entry with name.
   *
   * @param name name used for lookup or display
   */
  public Entry(String name) {
    this.name = name;
  }

  /**
   * Returns name used for lookup or display.
   *
   * @return name used for lookup or display
   */
  public String getName() { return name; }

  /**
   * Updates the name.
   *
   * @param name name used for lookup or display
   */
  public void setName(String name) { this.name = name; }

  /**
   * Returns detail element of the selected fixture entry.
   *
   * @return detail element of the selected fixture entry
   */
  public Entry getDetail() { return detail; }

  /**
   * Updates the detail.
   *
   * @param detail detail element of the selected fixture entry
   */
  public void setDetail(Entry detail) { this.detail = detail; }
}
