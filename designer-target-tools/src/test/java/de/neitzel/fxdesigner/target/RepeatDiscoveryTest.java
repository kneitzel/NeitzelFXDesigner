package de.neitzel.fxdesigner.target;

import static org.junit.jupiter.api.Assertions.*;

import de.neitzel.fx.view.*;
import java.util.*;
import javafx.beans.property.*;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.Test;

/** Verifies repeat discovery behavior. */
class RepeatDiscoveryTest {

  /** Creates the RepeatDiscoveryTest fixture. */
  RepeatDiscoveryTest() {}

  /** Fixture item used to exercise repeat discovery test. */
  public static class Item {

    /** Creates the Item fixture. */
    public Item() {}
  }

  /** Fixture model used to exercise repeat discovery test. */
  public static class Model {

    /** Creates the Model fixture. */
    public Model() {}
    static {
      System.setProperty("repeat.model.initialized", "yes");
    }

    /**
     * Returns items.
     *
     * @return items
     */
    public List<Item> getItems() {
      throw new AssertionError("getter");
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
      throw new AssertionError("getter");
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
      throw new AssertionError("getter");
    }

    /**
     * Updates the name.
     *
     * @param v instance of {@code String} used for set name
     */
    public void setName(String v) {}
  }

  /** One source range replacement in the coordinate system of the original revision. */
  public static class Replacement {
    /**
     * Creates replacement from m.
     *
     * @param m model attached to the target-side view
     */
    public Replacement(Model m) {
      throw new AssertionError("constructor");
    }

    /**
     * Exposes the observable items property for JavaFX bindings.
     *
     * @return observable property for items
     */
    public ListProperty<Item> itemsProperty() {
      throw new AssertionError("accessor");
    }

    /**
     * Exposes the observable uncertain property for JavaFX bindings.
     *
     * @return observable property for uncertain
     */
    public ObjectProperty<List<Item>> uncertainProperty() {
      throw new AssertionError("accessor");
    }

    /**
     * Exposes the observable name property for JavaFX bindings.
     *
     * @return observable property for name
     */
    public ObjectProperty<String> nameProperty() {
      throw new AssertionError("accessor");
    }
  }

  /** Fixture controller used to exercise repeat discovery test. */
  @ViewModelClass(Replacement.class)
  public static class Controller {

    /** Creates the Controller fixture. */
    public Controller() {}
  }

  /** Fixture good used to exercise repeat discovery test. */
  public static class Good extends VBox {

    /** Creates the Good fixture. */
    public Good() {}
    static {
      System.setProperty("repeat.component.initialized", "yes");
    }

    /**
     * Exposes the observable model property for JavaFX bindings.
     *
     * @return observable model reference used by JavaFX bindings
     */
    public ObjectProperty<Item> modelProperty() {
      throw new AssertionError("accessor");
    }
  }

  /** Fixture wrong used to exercise repeat discovery test. */
  public static class Wrong extends VBox {

    /** Creates the Wrong fixture. */
    public Wrong() {}

    /**
     * Exposes the observable model property for JavaFX bindings.
     *
     * @return observable model reference used by JavaFX bindings
     */
    public ObjectProperty<Model> modelProperty() {
      throw new AssertionError("accessor");
    }
  }

  /** Fixture unknown used to exercise repeat discovery test. */
  public static class Unknown extends VBox {

    /** Creates the Unknown fixture. */
    public Unknown() {}

    /**
     * Exposes the observable model property for JavaFX bindings.
     *
     * @return observable model reference used by JavaFX bindings
     */
    public ObjectProperty<Object> modelProperty() {
      throw new AssertionError("accessor");
    }
  }

  /** Fixture read only used to exercise repeat discovery test. */
  public static class ReadOnly extends VBox {

    /** Creates the ReadOnly fixture. */
    public ReadOnly() {}

    /**
     * Exposes the observable model property for JavaFX bindings.
     *
     * @return observable model reference used by JavaFX bindings
     */
    public ReadOnlyObjectProperty<Item> modelProperty() {
      throw new AssertionError("accessor");
    }
  }

  /**
   * Supplies the XML declarations inspected by this test.
   *
   * @param collection collection bound to the repeated content
   * @param component application component used in the view
   * @param pane designer surface used by the operation
   * @param controller controller associated with the view
   * @return FXML source to inspect or edit
   */
  private String xml(String collection, String component, String pane, String controller) {
    return "<?neitzel-model "
        + Model.class.getName()
        + "?><?import javafx.scene.layout.VBox?><?import javafx.scene.control.Label?>"
        + "<VBox xmlns:fx='http://javafx.com/fxml/1'"
        + (controller.isEmpty() ? "" : " fx:controller='" + controller + "'")
        + "><fx:define><de.neitzel.fx.view.BindingList>"
        + "<de.neitzel.fx.view.Repeat pane='"
        + pane
        + "' collection='"
        + collection
        + "' component='"
        + component
        + "'/></de.neitzel.fx.view.BindingList></fx:define><VBox fx:id='rows'/><Label"
        + " fx:id='label'/></VBox>";
  }

  /**
   * Inspects the running fixture and records the observed state.
   *
   * @param path location or property path to resolve
   * @param type Java class whose declared signatures are inspected
   * @param pane designer surface used by the operation
   * @param controller controller associated with the view
   * @return observed binding metadata
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private de.neitzel.fxdesigner.protocol.BindingMetadata inspect(
      String path, Class<?> type, String pane, String controller) throws Exception {
    return BindingDiscovery.inspect(
        xml(path, type.getName(), pane, controller), path, "view", getClass().getClassLoader());
  }

  /**
   * Verifies that repeat discovery accepts declared types without initializing application code.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void acceptsDeclaredTypesWithoutInitializingApplicationCode() throws Exception {
    var m = inspect("items", Good.class, "rows", "");
    assertTrue(m.problems().isEmpty(), m.problems().toString());
    assertTrue(
        m.collections().stream()
            .anyMatch(
                c ->
                    c.name().equals("items")
                        && c.type().equals(Item.class.getName())
                        && c.status().equals("COMPATIBLE")));
    assertTrue(
        m.panes().stream()
            .anyMatch(p -> p.name().equals("label") && p.status().equals("INCOMPATIBLE")));
    assertNull(System.getProperty("repeat.model.initialized"));
    assertNull(System.getProperty("repeat.component.initialized"));
  }

  /**
   * Verifies that repeat discovery rejects wrong model pane and missing collection.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void rejectsWrongModelPaneAndMissingCollection() throws Exception {
    assertTrue(
        inspect("items", Wrong.class, "rows", "").problems().stream()
            .anyMatch(p -> p.severity().equals("ERROR") && p.message().contains("incompatible")));
    assertTrue(
        inspect("items", Good.class, "label", "").problems().stream()
            .anyMatch(p -> p.message().contains("JavaFX Pane")));
    assertTrue(
        inspect("name", Good.class, "rows", "").problems().stream()
            .anyMatch(p -> p.severity().equals("ERROR") && p.message().contains("collection")));
    assertTrue(
        inspect("absent", Good.class, "rows", "").problems().stream()
            .anyMatch(p -> p.severity().equals("ERROR")));
    assertTrue(
        inspect("items", ReadOnly.class, "rows", "").problems().stream()
            .anyMatch(p -> p.message().contains("modelProperty")));
  }

  /**
   * Verifies that repeat discovery keeps unknown element and component models unverified.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void keepsUnknownElementAndComponentModelsUnverified() throws Exception {
    for (var m :
        List.of(
            inspect("raw", Good.class, "rows", ""), inspect("items", Unknown.class, "rows", ""))) {
      assertTrue(m.problems().stream().anyMatch(p -> p.severity().equals("WARNING")));
      assertTrue(
          m.problems().stream().noneMatch(p -> p.severity().equals("ERROR")),
          m.problems().toString());
    }
  }

  /**
   * Verifies that discovers replacement observable collections and warns for plain list backing.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void discoversReplacementObservableCollectionsAndWarnsForPlainListBacking() throws Exception {
    var m = inspect("items", Good.class, "rows", Controller.class.getName());
    assertTrue(m.problems().isEmpty(), m.problems().toString());
    assertTrue(
        m.collections().stream()
            .anyMatch(c -> c.name().equals("items") && c.status().equals("COMPATIBLE")));
    assertTrue(m.collections().stream().noneMatch(c -> c.name().equals("raw")));
    var uncertain = inspect("uncertain", Good.class, "rows", Controller.class.getName());
    assertTrue(uncertain.problems().stream().anyMatch(p -> p.severity().equals("WARNING")));
  }
}
