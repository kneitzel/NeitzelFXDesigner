package fixture.stock;

/**
 * An H2 row packaged independently from the application and its FXML.
 *
 * @param id stable database key
 * @param name column value in the original view
 * @param department column value after the Designer edit
 */
public record Stock(long id, String name, String department) {}
