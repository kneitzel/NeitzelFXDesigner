package de.neitzel.fxdesigner.target;

import static org.junit.jupiter.api.Assertions.*;

import de.neitzel.fx.view.ViewModelClass;
import java.util.*;
import javafx.beans.property.*;
import javafx.scene.layout.HBox;
import org.junit.jupiter.api.Test;

/** Verifies table discovery behavior. */
class TableDiscoveryTest {

  /** Creates the TableDiscoveryTest fixture. */
  TableDiscoveryTest() {}

  /** Fixture item used to exercise table discovery test. */
  public static class Item {

    /** Creates the Item fixture. */
    public Item() {}
    static {
      System.setProperty("table.item.initialized", "yes");
    }

    /**
     * Returns street name as entered in the address editor.
     *
     * @return street name as entered in the address editor
     */
    public String getStreet() {
      throw new AssertionError();
    }

    /**
     * Updates the street.
     *
     * @param v instance of {@code String} used for set street
     */
    public void setStreet(String v) {}

    /**
     * Returns phone entry or numeric value to validate.
     *
     * @return phone entry or numeric value to validate
     */
    public int getNumber() {
      throw new AssertionError();
    }

    /**
     * Updates the number.
     *
     * @param v numeric value used by the requested operation
     */
    public void setNumber(int v) {}

    /**
     * Returns nested.
     *
     * @return nested
     */
    public Item getNested() {
      throw new AssertionError();
    }

    /**
     * Updates the nested.
     *
     * @param v instance of {@code Item} used for set nested
     */
    public void setNested(Item v) {}

    /**
     * Returns letter.
     *
     * @return letter
     */
    public char getLetter() {
      throw new AssertionError();
    }

    /**
     * Updates the letter.
     *
     * @param v instance of {@code char} used for set letter
     */
    public void setLetter(char v) {}

    /**
     * Returns whether modifications are prohibited.
     *
     * @return whether modifications are prohibited
     */
    public String getReadOnly() {
      throw new AssertionError();
    }
  }

  /** Fixture model used to exercise table discovery test. */
  public static class Model {

    /** Creates the Model fixture. */
    public Model() {}
    static {
      System.setProperty("table.model.initialized", "yes");
    }

    /**
     * Returns items.
     *
     * @return items
     */
    public List<Item> getItems() {
      throw new AssertionError();
    }

    /**
     * Updates the items.
     *
     * @param v instance of {@code List<Item>} used for set items
     */
    public void setItems(List<Item> v) {}

    /**
     * Returns raw.
     *
     * @return raw
     */
    public List getRaw() {
      throw new AssertionError();
    }

    /**
     * Updates the raw.
     *
     * @param v instance of {@code List} used for set raw
     */
    public void setRaw(List v) {}

    /**
     * Returns name used for lookup or display.
     *
     * @return name used for lookup or display
     */
    public String getName() {
      throw new AssertionError();
    }

    /**
     * Updates the name.
     *
     * @param v instance of {@code String} used for set name
     */
    public void setName(String v) {}
  }

  /** Fixture table row used to exercise table discovery test. */
  public static class TableRow extends HBox {

    /** Creates the TableRow fixture. */
    public TableRow() {}
    static {
      System.setProperty("table.row.initialized", "yes");
    }

    /**
     * Exposes the observable model property for JavaFX bindings.
     *
     * @return observable model reference used by JavaFX bindings
     */
    public ObjectProperty<Item> modelProperty() {
      throw new AssertionError();
    }
  }

  /** Fixture unknown row used to exercise table discovery test. */
  public static class UnknownRow extends HBox {

    /** Creates the UnknownRow fixture. */
    public UnknownRow() {}

    /**
     * Exposes the observable model property for JavaFX bindings.
     *
     * @return observable model reference used by JavaFX bindings
     */
    public ObjectProperty<Item> modelProperty() {
      throw new AssertionError();
    }
  }

  /** Fixture duplicate row used to exercise table discovery test. */
  public static class DuplicateRow extends TableRow {

      /** Creates the DuplicateRow fixture. */
      public DuplicateRow() {}
  }

  /** Fixture bean model used to exercise table discovery test. */
  public static class BeanModel extends Model {

    /** Creates the BeanModel fixture. */
    public BeanModel() {}
  }

  /** Fixture bean model bean info used to exercise table discovery test. */
  public static class BeanModelBeanInfo extends java.beans.SimpleBeanInfo {
    static {
      System.setProperty("table.beaninfo.initialized", "yes");
    }

    /** Creates bean model bean info. */
    public BeanModelBeanInfo() {
      throw new AssertionError("BeanInfo executed");
    }
  }

  /** One source range replacement in the coordinate system of the original revision. */
  public static class Replacement {
    /**
     * Creates replacement from m.
     *
     * @param m model attached to the target-side view
     */
    public Replacement(Model m) {
      throw new AssertionError();
    }

    /**
     * Exposes the observable items property for JavaFX bindings.
     *
     * @return observable property for items
     */
    public ListProperty<Item> itemsProperty() {
      throw new AssertionError();
    }
  }

  /** Fixture controller used to exercise table discovery test. */
  @ViewModelClass(Replacement.class)
  public static class Controller {

   /** Creates the Controller fixture. */
   public Controller() {}
  }

  /**
   * Supplies the XML declarations inspected by this test.
   *
   * @param path location or property path to resolve
   * @param row row to inspect or edit
   * @param cols column declarations used to construct the fixture
   * @param controller controller associated with the view
   * @return FXML source to inspect or edit
   */
  private String xml(String path, String row, String cols, String controller) {
    return "<?neitzel-model "
        + Model.class.getName()
        + "?><?import de.neitzel.fx.view.*?><?import javafx.scene.layout.VBox?>"
        + "<VBox xmlns:fx='http://javafx.com/fxml/1'"
        + (controller.isEmpty() ? "" : " fx:controller='" + controller + "'")
        + "><Table fx:id='t' collection='"
        + path
        + "' row='"
        + row
        + "'><columns>"
        + cols
        + "</columns></Table></VBox>";
  }

  /**
   * Constructs a column declaration for the table-discovery check.
   *
   * @param attr name or declaration of the inspected attribute
   * @return a column declaration for the table-discovery check
   */
  private String col(String attr) {
    return "<Column header='" + attr + "' attribute='" + attr + "'/>";
  }

  /**
   * Inspects the running fixture and records the observed state.
   *
   * @param path location or property path to resolve
   * @param row row to inspect or edit
   * @param cols column declarations used to construct the fixture
   * @param controller controller associated with the view
   * @return observed binding metadata
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private de.neitzel.fxdesigner.protocol.BindingMetadata inspect(
      String path, Class<?> row, String cols, String controller) throws Exception {
    return BindingDiscovery.inspect(
        xml(path, row.getName(), cols, controller), path, "view", getClass().getClassLoader());
  }

  /**
   * Verifies that discovers table types and declared alignment without initialization.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void discoversTableTypesAndDeclaredAlignmentWithoutInitialization() throws Exception {
    var m = inspect("items", TableRow.class, col("street") + col("number"), "");
    assertTrue(
        m.problems().stream().noneMatch(p -> p.severity().equals("ERROR")),
        m.problems().toString());
    assertTrue(
        m.problems().stream()
            .anyMatch(p -> p.property().equals("alignment") && p.severity().equals("INFO")));
    assertTrue(
        m.tableColumns().stream()
            .anyMatch(c -> c.name().equals("street") && c.status().equals("COMPATIBLE")));
    for (String name : List.of("nested", "letter", "readOnly"))
      assertTrue(
          m.tableColumns().stream()
              .anyMatch(c -> c.name().equals(name) && c.status().equals("INCOMPATIBLE")));
    for (String key :
        List.of("table.model.initialized", "table.item.initialized", "table.row.initialized"))
      assertNull(System.getProperty(key));
  }

  /**
   * Verifies that warns on reordered and unknown fields without changing XML.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void warnsOnReorderedAndUnknownFieldsWithoutChangingXml() throws Exception {
    var mismatch = inspect("items", TableRow.class, col("number") + col("street"), "");
    assertTrue(
        mismatch.problems().stream()
            .anyMatch(p -> p.severity().equals("WARNING") && p.message().contains("mismatch")));
    var unknown = inspect("items", UnknownRow.class, col("street"), "");
    assertTrue(
        unknown.problems().stream()
            .anyMatch(p -> p.property().equals("alignment") && p.message().contains("unverified")));
  }

  /**
   * Verifies that table discovery keeps custom bean info and duplicate field ids unverified.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void keepsCustomBeanInfoAndDuplicateFieldIdsUnverified() throws Exception {
    String text =
        xml("items", TableRow.class.getName(), col("street"), "")
            .replace(Model.class.getName(), BeanModel.class.getName());
    var bean = BindingDiscovery.inspect(text, "items", "view", getClass().getClassLoader());
    assertTrue(
        bean.problems().stream()
            .anyMatch(p -> p.property().equals("collection") && p.severity().equals("WARNING")));
    assertNull(System.getProperty("table.beaninfo.initialized"));
    var duplicate = inspect("items", DuplicateRow.class, col("street"), "");
    assertTrue(
        duplicate.problems().stream()
            .anyMatch(
                p -> p.property().equals("alignment") && p.message().contains("unique fx:id")));
  }

  /**
   * Verifies that table discovery rejects missing complex read only and unsupported scalar attributes.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void rejectsMissingComplexReadOnlyAndUnsupportedScalarAttributes() throws Exception {
    for (String name : List.of("absent", "nested", "letter", "readOnly", "nested.street")) {
      var m = inspect("items", TableRow.class, col(name), "");
      assertTrue(
          m.problems().stream()
              .anyMatch(p -> p.property().equals("columns") && p.severity().equals("ERROR")),
          name);
    }
  }

  /**
   * Verifies that table needs bean metadata even when replacement has list property.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void tableNeedsBeanMetadataEvenWhenReplacementHasListProperty() throws Exception {
    var m = inspect("items", TableRow.class, col("street"), Controller.class.getName());
    assertTrue(
        m.problems().stream()
            .anyMatch(p -> p.property().equals("collection") && p.severity().equals("ERROR")));
    for (String path : List.of("raw", "name", "missing", "items.street"))
      assertTrue(
          inspect(path, TableRow.class, col("street"), "").problems().stream()
              .anyMatch(p -> p.property().equals("collection") && p.severity().equals("ERROR")),
          path);
  }

  /**
   * Verifies that table discovery rejects wrong row model and keeps unknown source syntax unverified.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void rejectsWrongRowModelAndKeepsUnknownSourceSyntaxUnverified() throws Exception {
    var wrong = inspect("items", RepeatDiscoveryTest.Wrong.class, col("street"), "");
    assertTrue(
        wrong.problems().stream()
            .anyMatch(p -> p.property().equals("row") && p.severity().equals("ERROR")));
    var nested =
        inspect("items", TableRow.class, "<Column><attribute>street</attribute></Column>", "");
    assertTrue(nested.problems().stream().anyMatch(p -> p.message().contains("Nested Column")));
  }
}
