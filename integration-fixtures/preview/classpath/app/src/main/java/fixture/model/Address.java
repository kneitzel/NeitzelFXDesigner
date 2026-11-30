package fixture.model;

/** Postal address with separately editable street, postal code and locality. */
public class Address {

  /** Creates an instance of {@code Address}. */
  public Address() {}

  /** Street name as entered in the address editor. */
  private String street = "First Street";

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
   * @param street street name as entered in the address editor
   */
  public void setStreet(String street) {
    this.street = street;
  }
}
