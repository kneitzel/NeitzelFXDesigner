package fixture.model;

/** Fixture model selected for compile-time generation of address accessors. */
public class GeneratedAddress {
  /** Street name as entered in the address editor. */
  private String street = "Generated street";
  /** Next used by generated address. */
  private GeneratedAddress next;

  /**
   * Returns street name as entered in the address editor.
   *
   * @return street name as entered in the address editor
   */
  public String getStreet() {
    return street;
  }

  /**
   * Updates the street.
   *
   * @param v text used for set street
   */
  public void setStreet(String v) {
    street = v;
  }

  /**
   * Returns next.
   *
   * @return next
   */
  public GeneratedAddress getNext() {
    return next;
  }

  /**
   * Updates the next.
   *
   * @param v generated address used by set next
   */
  public void setNext(GeneratedAddress v) {
    next = v;
  }
}
