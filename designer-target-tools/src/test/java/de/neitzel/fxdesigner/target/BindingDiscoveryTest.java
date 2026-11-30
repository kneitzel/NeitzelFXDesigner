package de.neitzel.fxdesigner.target;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

/** Verifies binding discovery behavior. */
class BindingDiscoveryTest {

  /** Creates the BindingDiscoveryTest fixture. */
  BindingDiscoveryTest() {}

  /** Postal address with separately editable street, postal code and locality. */
  public static class Address {

    /** Creates the Address fixture. */
    public Address() {}

    /**
     * Returns street name as entered in the address editor.
     *
     * @return street name as entered in the address editor
     */
    public String getStreet() {
      throw new AssertionError("Getter executed");
    }

    /**
     * Updates the street.
     *
     * @param s instance of {@code String} used for set street
     */
    public void setStreet(String s) {
      throw new AssertionError("Setter executed");
    }
  }

  /** Fixture model used to exercise binding discovery test. */
  public static class Model {
    static {
      System.setProperty("discovery.model.initialized", "yes");
    }

    /** Creates model. */
    public Model() {
      throw new AssertionError("Model constructed");
    }

    /**
     * Returns name used for lookup or display.
     *
     * @return name used for lookup or display
     */
    public String getName() {
      throw new AssertionError("Getter executed");
    }

    /**
     * Updates the name.
     *
     * @param s instance of {@code String} used for set name
     */
    public void setName(String s) {}

    /**
     * Returns 0.
     *
     * @return 0
     */
    public int getRank() {
      return 0;
    }

    /**
     * Updates the rank.
     *
     * @param n numeric value used by the requested operation
     */
    public void setRank(int n) {}

    /**
     * Returns no value for this implementation.
     *
     * @return no value for this implementation
     */
    public Address getHome() {
      return null;
    }

    /**
     * Updates the home.
     *
     * @param a instance of {@code Address} used for set home
     */
    public void setHome(Address a) {}

    /**
     * Returns no value for this implementation.
     *
     * @return no value for this implementation
     */
    public List<Address> getVisits() {
      return null;
    }

    /**
     * Updates the visits.
     *
     * @param a instance of {@code List<Address>} used for set visits
     */
    public void setVisits(List<Address> a) {}

    /**
     * Returns an empty string.
     *
     * @return an empty string
     */
    public String getReadOnly() {
      return "";
    }
  }

  /**
   * Supplies the FXML input used for metadata discovery.
   *
   * @return view resource supplied to the loader
   */
  private String fxml() {
    return "<?neitzel-model "
        + Model.class.getName()
        + "?><?import javafx.scene.control.TextField?><TextField"
        + " xmlns:fx=\"http://javafx.com/fxml/1\" fx:id=\"input\"/>";
  }

  /**
   * Verifies that discovers nested and collection signatures without application or toolkit initialization.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void discoversNestedAndCollectionSignaturesWithoutApplicationOrToolkitInitialization()
      throws Exception {
    var metadata = BindingDiscovery.inspect(fxml(), "name", "both", getClass().getClassLoader());
    assertEquals(
        Set.of(
            "home", "home.street", "name", "rank", "visits", "latestMessage", "home.latestMessage"),
        metadata.attributes().stream()
            .map(a -> a.path())
            .collect(java.util.stream.Collectors.toSet()));
    assertEquals(
        Address.class.getName(),
        metadata.attributes().stream()
            .filter(a -> a.path().equals("visits"))
            .findFirst()
            .orElseThrow()
            .elementType());
    assertTrue(
        metadata.targets().stream()
            .anyMatch(t -> t.property().equals("text") && t.status().equals("COMPATIBLE")));
    assertTrue(
        metadata.targets().stream()
            .anyMatch(t -> t.property().equals("width") && t.status().equals("INCOMPATIBLE")));
    assertNull(System.getProperty("discovery.model.initialized"));
    assertThrows(IllegalStateException.class, () -> javafx.application.Platform.runLater(() -> {}));
  }

  /**
   * Verifies that binding discovery explains mismatches and requires explicit model.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void explainsMismatchesAndRequiresExplicitModel() throws Exception {
    var result = BindingDiscovery.inspect(fxml(), "rank", "view", getClass().getClassLoader());
    assertTrue(
        result.targets().stream()
            .anyMatch(t -> t.property().equals("text") && t.status().equals("CONVERTER_REQUIRED")));
    assertTrue(
        BindingDiscovery.inspect("<VBox/>", "", "both", getClass().getClassLoader())
            .diagnostics()
            .getFirst()
            .contains("neitzel-model"));
    assertThrows(
        Exception.class,
        () ->
            BindingDiscovery.inspect(
                "<!DOCTYPE x SYSTEM 'file:///etc/passwd'><x/>",
                "",
                "both",
                getClass().getClassLoader()));
    assertThrows(
        IllegalArgumentException.class,
        () -> BindingDiscovery.inspect(fxml(), "", "wrong", getClass().getClassLoader()));
  }

  /** Fixture controller used to exercise binding discovery test. */
  @de.neitzel.fx.view.ViewModelClass(Commands.class)
  public static class Controller {

    /** Creates the Controller fixture. */
    public Controller() {}
  }

  /** Fixture commands used to exercise binding discovery test. */
  public static class Commands {
    /**
     * Creates commands from model.
     *
     * @param model application model exposed to the view
     */
    public Commands(Model model) {
      throw new AssertionError("Discovery constructed the ViewModel");
    }

    /**
     * Returns open.
     *
     * @return open
     */
    public de.neitzel.fx.view.Command getOpen() {
      throw new AssertionError("Discovery executed the Command getter");
    }
  }

  /**
   * Verifies that command discovery resolves targets and locates conflicts in either order.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void commandDiscoveryResolvesTargetsAndLocatesConflictsInEitherOrder() throws Exception {
    String command = "<CommandBinding control='menu' path='open'/>";
    String xml =
        "<?neitzel-model "
            + Model.class.getName()
            + "?><?import javafx.scene.layout.*?>"
            + "<?import javafx.scene.control.*?><?import de.neitzel.fx.view.*?>"
            + "<VBox xmlns:fx='http://javafx.com/fxml/1' fx:controller='"
            + Controller.class.getName()
            + "'>"
            + "<fx:define><BindingList>"
            + command
            + "<CommandBinding control='go'"
            + " path='open'/></BindingList></fx:define><MenuButton><items><MenuItem"
            + " fx:id='menu'/></items></MenuButton><Button fx:id='go'/><Label"
            + " fx:id='label'/></VBox>";
    var valid = BindingDiscovery.inspect(xml, "", "view", getClass().getClassLoader());
    assertEquals(List.of("open"), valid.commandPaths());
    assertEquals(List.of("go", "menu"), valid.commandTargets());
    assertTrue(
        valid.problems().stream().noneMatch(p -> p.severity().equals("ERROR")),
        valid.problems().toString());
    for (var invalid :
        List.of(
            xml.replace(
                command,
                command
                    + "<DirectBinding control='menu' property='disable' path='name'"
                    + " direction='view'/>"),
            xml.replace(
                command,
                "<ComputedBinding control='menu' property='onAction' method='#existing'/>"
                    + command),
            xml.replace(command, command + command),
            xml.replace("fx:id='menu'", "fx:id='menu' onAction='#existing'"),
            xml.replace("control='menu'", "control='missing'"),
            xml.replace("control='menu'", "control='label'"),
            xml.replace("path='open'", "path='sub.open'"),
            xml.replace("path='open'", "path='missing'"))) {
      var report = BindingDiscovery.inspect(invalid, "", "view", getClass().getClassLoader());
      assertTrue(
          report.problems().stream()
              .anyMatch(p -> p.severity().equals("ERROR") && p.property().equals("command")),
          report.problems().toString());
    }
  }

  /** Fixture number model used to exercise binding discovery test. */
  public static class NumberModel {

    /** Creates the NumberModel fixture. */
    public NumberModel() {}

    /**
     * Returns no value for this implementation.
     *
     * @return no value for this implementation
     */
    public Number getAmount() {
      return null;
    }

    /**
     * Updates the amount.
     *
     * @param n instance of {@code Number} used for set amount
     */
    public void setAmount(Number n) {}
  }

  /**
   * Verifies that compatibility depends on direction.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void compatibilityDependsOnDirection() throws Exception {
    String xml =
        "<?neitzel-model "
            + NumberModel.class.getName()
            + "?><?import javafx.scene.control.ProgressBar?><ProgressBar"
            + " xmlns:fx=\"http://javafx.com/fxml/1\" fx:id=\"progress\"/>";
    for (String direction : List.of("view", "model", "both")) {
      var metadata =
          BindingDiscovery.inspect(xml, "amount", direction, getClass().getClassLoader());
      var target =
          metadata.targets().stream()
              .filter(t -> t.property().equals("progress"))
              .findFirst()
              .orElseThrow();
      assertEquals(
          direction.equals("model") ? "COMPATIBLE" : "CONVERTER_REQUIRED", target.status());
    }
  }
}
