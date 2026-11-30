package de.neitzel.fxdesigner.target;

import static org.junit.jupiter.api.Assertions.*;

import de.neitzel.fxdesigner.protocol.BindingMetadata;
import java.util.List;
import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.fxml.FXML;
import javafx.scene.input.KeyEvent;
import org.junit.jupiter.api.Test;

/** Verifies action event handlers behavior. */
class ActionEventHandlersTest {

  /** Creates the ActionEventHandlersTest fixture. */
  ActionEventHandlersTest() {}

  /** Fixture parent used to exercise action event handlers test. */
  public static class Parent {

    /** Creates the Parent fixture. */
    public Parent() {}

    /**
     * Provides the inherited method used by discovery checks.
     *
     * @param event event dispatched to the control or handler
     */
    @FXML
    private void inherited(Event event) {}

    /**
     * Provides the fixture's replacement handler signature.
     *
     * @param event event dispatched to the control or handler
     */
    public void replaced(KeyEvent event) {}

    /** Provides an inaccessible candidate for signature-discovery checks. */
    private void hidden() {}
  }

  /** Fixture controller used to exercise action event handlers test. */
  public static class Controller extends Parent {
    /**
     * Provides the action-handler candidate exposed by the fixture.
     *
     * @param event event dispatched to the control or handler
     */
    @FXML
    private void submit(ActionEvent event) {}

    /**
     * Provides the fixture's replacement handler signature.
     *
     * @param event event dispatched to the control or handler
     */
    public void replaced(ActionEvent event) {}

    /** Provides a candidate action-handler signature for discovery. */
    public void clear() {}

    /** Provides an overload set for handler compatibility checks. */
    public void mixed() {}

    /**
     * Provides an overload set for handler compatibility checks.
     *
     * @param event event dispatched to the control or handler
     */
    public void mixed(KeyEvent event) {}

    /**
     * Checks or supplies the expected names of discovered handlers.
     *
     * @param event event dispatched to the control or handler
     */
    public void keys(KeyEvent event) {}

    /** Provides a non-handler method for the discovery fixture. */
    public static void helper() {}

    /** Completes setup after the FXML loader has injected the controls. */
    public void initialize() {}

    /** Creates controller. */
    Controller() {
      throw new AssertionError("Discovery constructed a controller");
    }
  }

  /**
   * Verifies that action event handlers reports only accessible signatures callable for action events.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void reportsOnlyAccessibleSignaturesCallableForActionEvents() throws Exception {
    var xml =
        "<?import javafx.scene.control.TextField?><TextField xmlns:fx=\"http://javafx.com/fxml/1\""
            + " fx:controller=\""
            + Controller.class.getName()
            + "\"/>";
    var result = BindingDiscovery.inspect(xml, "", "view", getClass().getClassLoader());
    var wire = result.encode();
    assertEquals(
        List.of("#clear", "#inherited", "#replaced", "#submit"),
        BindingMetadata.decode(wire).actionEventHandlers().orElseThrow());
    wire.remove("actionEvents");
    assertTrue(BindingMetadata.decode(wire).actionEventHandlers().isEmpty());
  }
}
