package de.neitzel.fxdesigner.target;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ComboBoxBase;
import org.junit.jupiter.api.Test;

/** Verifies generic property type behavior. */
class GenericPropertyTypeTest {

  /** Creates the GenericPropertyTypeTest fixture. */
  GenericPropertyTypeTest() {}

  /**
   * Fixture base used to exercise generic property type test.
   *
   * @param <T> type of value produced or consumed
   */
  static class Base<T> {

    /** Creates the Base fixture. */
    Base() {}

    /** Combo box used to edit inherited. */
    @FXML private ComboBox<T> inherited;
    /** Base control used by base. */
    @FXML private ComboBoxBase<Long> baseControl;
    /** Combo box used to edit bounded. */
    @FXML private ComboBox<? extends Number> bounded;
    /** Combo box used to edit nested. */
    @FXML private ComboBox<List<String>> nested;
    /** Combo box used to edit uninjected. */
    private ComboBox<String> uninjected;
    /** Wrong control retained for base. */
    @FXML private List<String> wrongControl;
  }

  /** Fixture controller used to exercise generic property type test. */
  static class Controller extends Base<Integer> {

   /** Creates the Controller fixture. */
   Controller() {}
  }

  /**
   * Resolves the fixture's declared property signature.
   *
   * @param id identifier used to locate the requested entry
   * @param property property addressed on the selected object
   * @return signature used to compare the captured and current inputs
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private GenericPropertyType signature(String id, String property) throws Exception {
    var field = GenericPropertyType.controlBindings(Controller.class, id, ComboBox.class);
    return GenericPropertyType.of(
        ComboBox.class, ComboBox.class.getMethod(property + "Property"), field);
  }

  /**
   * Verifies that generic property type resolves inherited controller and control arguments without starting Java FX.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void resolvesInheritedControllerAndControlArgumentsWithoutStartingJavaFx() throws Exception {
    assertEquals(Integer.class, signature("inherited", "value").value());
    assertEquals(Integer.class, signature("inherited", "items").listElement());
    assertEquals(Long.class, signature("baseControl", "value").value());
  }

  /**
   * Verifies that unknown or incompatible fields do not certify list element types.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void unknownOrIncompatibleFieldsDoNotCertifyListElementTypes() throws Exception {
    for (String id : List.of("bounded", "nested", "uninjected", "missing", "wrongControl"))
      assertNull(signature(id, "items").listElement(), id);
  }
}
