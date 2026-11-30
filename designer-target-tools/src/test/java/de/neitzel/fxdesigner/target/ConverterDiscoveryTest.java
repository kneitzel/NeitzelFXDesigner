package de.neitzel.fxdesigner.target;

import static org.junit.jupiter.api.Assertions.*;

import de.neitzel.fx.view.Converter;
import de.neitzel.fxdesigner.preview.ConverterCapabilities;
import java.util.*;
import org.junit.jupiter.api.Test;

/** Verifies converter discovery behavior. */
class ConverterDiscoveryTest {

  /** Creates the ConverterDiscoveryTest fixture. */
  ConverterDiscoveryTest() {}

  /** Fixture valid used to exercise converter discovery test. */
  @ConverterCapabilities(modelType = Integer.class, controlType = String.class, reverse = true)
  public static class Valid implements Converter {
    static {
      System.setProperty("converter.initialized", "yes");
    }

    /** Creates valid. */
    public Valid() {
      throw new AssertionError("constructed");
    }

    /**
     * Converts a model-side value to its control-side representation.
     *
     * @param value value supplied to the operation
     * @return a model-side value to its control-side representation
     */
    public Object toControlValue(Object value) {
      throw new AssertionError("invoked");
    }

    /**
     * Converts a control-side value to its model-side representation.
     *
     * @param value value supplied to the operation
     * @return a control-side value to its model-side representation
     */
    public Object toAttributeValue(Object value) {
      throw new AssertionError("invoked");
    }
  }

  /** Fixture legacy used to exercise converter discovery test. */
  public static class Legacy extends Valid {

    /** Creates the Legacy fixture. */
    public Legacy() {}
  }

  /** Fixture broken used to exercise converter discovery test. */
  @ConverterCapabilities(modelType = Integer.class, controlType = String.class, reverse = true)
  public static class Broken implements Converter {

    /** Creates the Broken fixture. */
    public Broken() {}

    /**
     * Converts a model-side value to its control-side representation.
     *
     * @param v instance of {@code Object} used for to control value
     * @return no value for this implementation
     */
    public Object toControlValue(Object v) {
      return null;
    }
  }

  /** Fixture forward used to exercise converter discovery test. */
  @ConverterCapabilities(modelType = Integer.class, controlType = String.class)
  public static class Forward implements Converter {

    /** Creates the Forward fixture. */
    public Forward() {}

    /**
     * Converts a model-side value to its control-side representation.
     *
     * @param v instance of {@code Object} used for to control value
     * @return no value for this implementation
     */
    public Object toControlValue(Object v) {
      return null;
    }
  }

  /**
   * Creates the target-side discovery context for the fixture.
   *
   * @return the target-side discovery context for the fixture
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private ConverterDiscovery discovery() throws Exception {
    return new ConverterDiscovery(getClass().getClassLoader());
  }

  /**
   * Verifies that discovery never initializes or constructs and does not inherit capabilities.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void discoveryNeverInitializesOrConstructsAndDoesNotInheritCapabilities() throws Exception {
    var d = discovery();
    assertTrue(
        d.candidates(int.class, String.class, "both").stream()
            .anyMatch(
                c -> c.name().equals(Valid.class.getName()) && c.status().equals("COMPATIBLE")));
    assertEquals(
        "UNVERIFIED", d.check(Legacy.class.getName(), int.class, String.class, "both").status());
    assertNull(System.getProperty("converter.initialized"));
  }

  /**
   * Verifies that reverse contract and concrete type are checked.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void reverseContractAndConcreteTypeAreChecked() throws Exception {
    var d = discovery();
    assertEquals(
        "ERROR", d.check(Broken.class.getName(), int.class, String.class, "view").status());
    assertEquals(
        "ERROR", d.check(String.class.getName(), int.class, String.class, "both").status());
    assertEquals("ERROR", d.check("missing.Converter", int.class, String.class, "both").status());
    assertEquals(
        "INCOMPATIBLE",
        d.check(Forward.class.getName(), int.class, String.class, "model").status());
    assertEquals(
        "COMPATIBLE", d.check(Forward.class.getName(), int.class, String.class, "view").status());
  }

  /**
   * Verifies that forward initialization is required even for model direction.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void forwardInitializationIsRequiredEvenForModelDirection() throws Exception {
    var d = discovery();
    assertEquals(
        "INCOMPATIBLE",
        d.check(Valid.class.getName(), Number.class, String.class, "model").status());
    assertEquals(
        "COMPATIBLE",
        d.check(Valid.class.getName(), int.class, CharSequence.class, "view").status());
    assertEquals(
        "INCOMPATIBLE",
        d.check(Valid.class.getName(), int.class, CharSequence.class, "both").status());
  }

  /**
   * Supplies the XML declarations inspected by this test.
   *
   * @param path location or property path to resolve
   * @param property property addressed on the selected object
   * @param converter converter applied between model and control types
   * @return FXML source to inspect or edit
   */
  private String xml(String path, String property, String converter) {
    return "<?neitzel-model "
        + BindingDiscoveryTest.Model.class.getName()
        + "?><?import javafx.scene.control.TextField?><TextField"
        + " xmlns:fx='http://javafx.com/fxml/1'"
        + " fx:id='input'><fx:define><de.neitzel.fx.view.BindingList><de.neitzel.fx.view.DirectBinding"
        + " control='input' property='"
        + property
        + "' path='"
        + path
        + "' direction='both' converter='"
        + converter
        + "'/>"
        + "</de.neitzel.fx.view.BindingList></fx:define></TextField>";
  }

  /**
   * Inspects the running fixture and records the observed state.
   *
   * @param path location or property path to resolve
   * @param property property addressed on the selected object
   * @param converter converter applied between model and control types
   * @return observed binding metadata
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private de.neitzel.fxdesigner.protocol.BindingMetadata inspect(
      String path, String property, String converter) throws Exception {
    return BindingDiscovery.inspect(
        xml(path, property, converter),
        "rank",
        "both",
        "input",
        "text",
        getClass().getClassLoader());
  }

  /**
   * Verifies that converter discovery validates paths properties and converter contracts.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void validatesPathsPropertiesAndConverterContracts() throws Exception {
    assertTrue(inspect("rank", "text", Valid.class.getName()).problems().isEmpty());
    assertTrue(
        BindingDiscovery.inspect(
                xml("absent", "text", ""),
                "absent",
                "both",
                "input",
                "text",
                getClass().getClassLoader())
            .problems()
            .stream()
            .anyMatch(p -> p.severity().equals("ERROR")));
    for (var input :
        List.of(
            new String[] {"absent", "text", ""},
            new String[] {"rank", "absent", ""},
            new String[] {"rank", "width", ""},
            new String[] {"rank", "text", ""},
            new String[] {"rank", "text", Broken.class.getName()}))
      assertTrue(
          inspect(input[0], input[1], input[2]).problems().stream()
              .anyMatch(p -> p.severity().equals("ERROR")),
          Arrays.toString(input));
    assertEquals(
        "WARNING",
        inspect("rank", "text", Legacy.class.getName()).problems().getFirst().severity());
    assertNull(System.getProperty("converter.initialized"));
  }
}
