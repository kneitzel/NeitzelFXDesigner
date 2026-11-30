package de.neitzel.fxdesigner.target;

import static org.junit.jupiter.api.Assertions.*;

import de.neitzel.fx.view.*;
import de.neitzel.fxdesigner.protocol.BindingMetadata;
import java.util.*;
import javafx.beans.property.*;
import org.junit.jupiter.api.Test;

/** Verifies view model computed behavior. */
class ViewModelComputedTest {

  /** Creates the ViewModelComputedTest fixture. */
  ViewModelComputedTest() {}

  /** A contract for view model computed test. */
  public interface A {}

  /** B contract for view model computed test. */
  public interface B {}

  /** Fixture model used to exercise view model computed test. */
  public static class Model implements A, B {

    /** Creates the Model fixture. */
    public Model() {}

    /**
     * Returns name used for lookup or display.
     *
     * @return name used for lookup or display
     */
    public String getName() {
      throw new AssertionError("getter invoked");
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
    public int getLatestMessage() {
      return 0;
    }

    /**
     * Updates the latest message.
     *
     * @param i index of the item to inspect
     */
    public void setLatestMessage(int i) {}
  }

  /** Fixture custom used to exercise view model computed test. */
  public static class Custom extends ViewModel {
    static {
      System.setProperty("vm.metadata.initialized", "yes");
    }

    /**
     * Creates custom from m.
     *
     * @param m model attached to the target-side view
     */
    public Custom(Model m) {
      super(m);
      throw new AssertionError("ViewModel constructed");
    }

    /**
     * Exposes the observable badge property for JavaFX bindings.
     *
     * @return observable property for badge
     */
    public StringProperty badgeProperty() {
      throw new AssertionError("property invoked");
    }

    /**
     * Exposes the observable name property for JavaFX bindings.
     *
     * @return observable property for name
     */
    public IntegerProperty nameProperty() {
      throw new AssertionError("shadow invoked");
    }

    /**
     * Exposes the observable latest message property for JavaFX bindings.
     *
     * @return observable property for latest message
     */
    public IntegerProperty latestMessageProperty() {
      throw new AssertionError("reserved invoked");
    }

    /**
     * Exposes the observable tags property for JavaFX bindings.
     *
     * @return observable property for tags
     */
    public ReadOnlyListProperty<String> tagsProperty() {
      throw new AssertionError("property invoked");
    }

    /**
     * Exposes the observable numbers property for JavaFX bindings.
     *
     * @return observable property for numbers
     */
    public ObjectProperty<javafx.collections.ObservableList<Integer>> numbersProperty() {
      throw new AssertionError("property invoked");
    }

    /**
     * Exposes the observable read only property for JavaFX bindings.
     *
     * @return observable property for read only
     */
    public ReadOnlyStringProperty readOnlyProperty() {
      throw new AssertionError("readonly invoked");
    }
  }

  /** One source range replacement in the coordinate system of the original revision. */
  public static class Replacement {
    static {
      System.setProperty("replacement.metadata.initialized", "yes");
    }

    /**
     * Creates replacement from m.
     *
     * @param m model attached to the target-side view
     */
    public Replacement(Model m) {
      throw new AssertionError("replacement constructed");
    }

    /**
     * Exposes the observable name property for JavaFX bindings.
     *
     * @return observable property for name
     */
    public IntegerProperty nameProperty() {
      throw new AssertionError("property invoked");
    }

    /**
     * Exposes the observable home property for JavaFX bindings.
     *
     * @return observable property for home
     */
    public ObjectProperty<Model> homeProperty() {
      throw new AssertionError("property invoked");
    }

    /**
     * Exposes the observable badge property for JavaFX bindings.
     *
     * @return observable property for badge
     */
    public StringProperty badgeProperty() {
      throw new AssertionError("property invoked");
    }
  }

  /** Fixture ambiguous used to exercise view model computed test. */
  public static class Ambiguous {
    /**
     * Creates ambiguous from a.
     *
     * @param a instance of {@code A} used for ambiguous
     */
    public Ambiguous(A a) {}

    /**
     * Creates ambiguous from b.
     *
     * @param b b used by ambiguous
     */
    public Ambiguous(B b) {}
  }

  /** Fixture ambiguous controller used to exercise view model computed test. */
  @ViewModelClass(Ambiguous.class)
  public static class AmbiguousController {

    /** Creates the AmbiguousController fixture. */
    public AmbiguousController() {}
  }

  /** Fixture wrong constructor used to exercise view model computed test. */
  public static class WrongConstructor {
    /**
     * Creates wrong constructor from s.
     *
     * @param s instance of {@code String} used for wrong constructor
     */
    public WrongConstructor(String s) {}

    /**
     * Exposes the observable badge property for JavaFX bindings.
     *
     * @return no value for this implementation
     */
    public StringProperty badgeProperty() {
      return null;
    }
  }

  /** Fixture dynamic used to exercise view model computed test. */
  public static class Dynamic extends Custom {
    /**
     * Creates dynamic from m.
     *
     * @param m model attached to the target-side view
     */
    public Dynamic(Model m) {
      super(m);
    }

    /** {@inheritDoc} */
    @Override
    public Property<?> property(String name) {
      throw new AssertionError("dynamic invoked");
    }
  }

  /** Fixture parent controller used to exercise view model computed test. */
  public static class ParentController {

    /** Creates the ParentController fixture. */
    public ParentController() {}

    /**
     * Provides the inherited method used by discovery checks.
     *
     * @return configuration inherited from the enclosing project
     */
    public String inherited() {
      throw new AssertionError("method invoked");
    }
  }

  /** Fixture controller used to exercise view model computed test. */
  @ViewModelClass(Custom.class)
  public static class Controller extends ParentController {
    static {
      System.setProperty("controller.metadata.initialized", "yes");
    }

    /** Creates controller. */
    public Controller() {
      throw new AssertionError("Controller constructed");
    }

    /**
     * Provides a compatible signature for validation.
     *
     * @return a compatible signature for validation
     */
    public String good() {
      throw new AssertionError("method invoked");
    }

    /**
     * Provides an incompatible signature for validation.
     *
     * @return an incompatible signature for validation
     */
    public Integer wrong() {
      throw new AssertionError("method invoked");
    }

    /**
     * Provides a signature whose compatibility cannot be established.
     *
     * @return a signature whose compatibility cannot be established
     */
    public Object unknown() {
      throw new AssertionError("method invoked");
    }

    /** Provides the action candidate inspected by the fixture. */
    public void action() {
      throw new AssertionError("method invoked");
    }

    /**
     * Provides a method with parameters for signature checking.
     *
     * @param s instance of {@code String} used for argument
     * @return a method with parameters for signature checking
     */
    public String argument(String s) {
      throw new AssertionError("method invoked");
    }

    /**
     * Provides an inaccessible candidate for signature-discovery checks.
     *
     * @return an inaccessible candidate for signature-discovery checks
     */
    @javafx.fxml.FXML
    private String hidden() {
      throw new AssertionError("method invoked");
    }

    /** {@inheritDoc} */
    @Override
    public String toString() {
      throw new AssertionError("method invoked");
    }
  }

  /** Controller fixture selecting an alternative view-model implementation. */
  @ViewModelClass(Replacement.class)
  public static class ReplacementController {

      /** Creates the ReplacementController fixture. */
      public ReplacementController() {}
  }

  /** Fixture wrong controller used to exercise view model computed test. */
  @ViewModelClass(WrongConstructor.class)
  public static class WrongController {

      /** Creates the WrongController fixture. */
      public WrongController() {}
  }

  /** Fixture dynamic controller used to exercise view model computed test. */
  @ViewModelClass(Dynamic.class)
  public static class DynamicController {

    /** Creates the DynamicController fixture. */
    public DynamicController() {}
  }

  /** Fixture component used to exercise view model computed test. */
  @ViewModelClass(Replacement.class)
  public static class Component extends javafx.scene.layout.VBox {

    /** Creates the Component fixture. */
    public Component() {}
    static {
      System.setProperty("component.metadata.initialized", "yes");
    }

    /**
     * Exposes the observable caption property for JavaFX bindings.
     *
     * @return observable property for caption
     */
    public StringProperty captionProperty() {
      throw new AssertionError("property invoked");
    }

    /**
     * Supplies the computed caption exposed by the fixture.
     *
     * @return the computed caption exposed by the fixture
     */
    public String caption() {
      throw new AssertionError("component method invoked");
    }
  }

  /**
   * Supplies the XML declarations inspected by this test.
   *
   * @param controller controller associated with the view
   * @param binding binding declaration associated with this edit
   * @return FXML source to inspect or edit
   */
  private String xml(Class<?> controller, String binding) {
    return "<?neitzel-model "
        + Model.class.getName()
        + "?><?import javafx.scene.control.TextField?><TextField"
        + " xmlns:fx='http://javafx.com/fxml/1' fx:id='input'"
        + (controller == null ? "" : " fx:controller='" + controller.getName() + "'")
        + "><fx:define><de.neitzel.fx.view.BindingList>"
        + binding
        + "</de.neitzel.fx.view.BindingList></fx:define></TextField>";
  }

  /**
   * Builds the computed-binding fixture used by the check.
   *
   * @param method method referenced by the declaration
   * @return the computed-binding fixture used by the check
   */
  private String computed(String method) {
    return "<de.neitzel.fx.view.ComputedBinding control='input' property='text' method='"
        + method
        + "'/>";
  }

  /**
   * Provides a direct-binding source declaration for validation.
   *
   * @param path location or property path to resolve
   * @return a direct-binding source declaration for validation
   */
  private String direct(String path) {
    return "<de.neitzel.fx.view.DirectBinding control='input' property='text' path='"
        + path
        + "' direction='view'/>";
  }

  /**
   * Inspects the running fixture and records the observed state.
   *
   * @param xml FXML source to inspect or edit
   * @return observed binding metadata
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private BindingMetadata inspect(String xml) throws Exception {
    return BindingDiscovery.inspect(
        xml, "badge", "view", "input", "text", getClass().getClassLoader());
  }

  /**
   * Verifies that subclass uses runtime precedence and never initializes application classes.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void subclassUsesRuntimePrecedenceAndNeverInitializesApplicationClasses() throws Exception {
    var result =
        inspect(
            xml(
                Controller.class,
                direct("badge")
                    + computed("#good").replace("property='text'", "property='promptText'")));
    var types = new HashMap<String, String>();
    result.attributes().forEach(a -> types.put(a.path(), a.type()));
    assertEquals(String.class.getName(), types.get("badge"));
    assertEquals(String.class.getName(), types.get("name"));
    assertEquals(String.class.getName(), types.get("latestMessage"));
    assertEquals(String.class.getName(), types.get("readOnly"));
    assertTrue(
        result.attributes().stream()
            .anyMatch(a -> a.path().equals("readOnly") && a.kind().equals("READ_ONLY")));
    for (String direction : List.of("view", "model", "both")) {
      var validation =
          inspect(
              xml(
                  Controller.class,
                  direct("readOnly").replace("direction='view'", "direction='" + direction + "'")));
      assertEquals(
          !direction.equals("view"),
          validation.problems().stream()
              .anyMatch(p -> p.message().contains("requires direction=view")));
    }
    assertEquals(Custom.class.getName(), result.viewModel());
    assertTrue(result.problems().isEmpty(), result.problems().toString());
    for (String key : List.of("vm.metadata.initialized", "controller.metadata.initialized"))
      assertNull(System.getProperty(key));
  }

  /**
   * Verifies that list targets check the declared element type for discovery and validation.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void listTargetsCheckTheDeclaredElementTypeForDiscoveryAndValidation() throws Exception {
    for (String path : List.of("tags", "numbers")) {
      String document =
          xml(
                  Controller.class,
                  direct(path).replace("property='text'", "property='suggestionsSource'"))
              .replace(
                  "javafx.scene.control.TextField", "de.neitzel.fx.control.AutoCompleteTextField")
              .replace("<TextField", "<AutoCompleteTextField")
              .replace("</TextField>", "</AutoCompleteTextField>");
      var result = BindingDiscovery.inspect(document, path, "view", getClass().getClassLoader());
      var target =
          result.targets().stream()
              .filter(t -> t.property().equals("suggestionsSource"))
              .findFirst()
              .orElseThrow();
      boolean matching = path.equals("tags");
      assertEquals(matching ? "COMPATIBLE" : "INCOMPATIBLE", target.status());
      assertEquals(
          !matching, result.problems().stream().anyMatch(p -> p.severity().equals("ERROR")));
    }
  }

  /**
   * Verifies that replacement does not inherit model attributes or dotted traversal.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void replacementDoesNotInheritModelAttributesOrDottedTraversal() throws Exception {
    var result = inspect(xml(ReplacementController.class, direct("home.name")));
    assertEquals(
        Set.of("name", "home", "badge"),
        result.attributes().stream()
            .map(a -> a.path())
            .collect(java.util.stream.Collectors.toSet()));
    assertEquals(
        Number.class.getName(),
        result.attributes().stream()
            .filter(a -> a.path().equals("name"))
            .findFirst()
            .orElseThrow()
            .type());
    assertTrue(result.problems().stream().anyMatch(p -> p.severity().equals("ERROR")));
    assertNull(System.getProperty("replacement.metadata.initialized"));
  }

  /**
   * Verifies that computed signatures and targets are checked without invoking methods.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void computedSignaturesAndTargetsAreCheckedWithoutInvokingMethods() throws Exception {
    var valid = inspect(xml(Controller.class, computed("#inherited")));
    assertTrue(valid.problems().isEmpty());
    assertTrue(
        valid.computed().stream()
            .anyMatch(m -> m.method().equals("#good") && m.status().equals("COMPATIBLE")));
    assertFalse(
        valid.computed().stream()
            .anyMatch(
                m -> Set.of("#action", "#toString", "#argument", "#hidden").contains(m.method())));
    for (String method :
        List.of("#wrong", "#missing", "#hidden", "#argument", "#action", "#toString"))
      assertTrue(
          inspect(xml(Controller.class, computed(method))).problems().stream()
              .anyMatch(p -> p.severity().equals("ERROR")),
          method);
    assertEquals(
        "WARNING",
        inspect(xml(Controller.class, computed("#unknown"))).problems().getFirst().severity());
    assertTrue(
        inspect(xml(null, computed("#good"))).problems().stream()
            .anyMatch(p -> p.message().contains("No Controller")));
    assertTrue(
        inspect(
                xml(Controller.class, computed("#wrong"))
                    .replaceFirst("<\\?neitzel-model[^>]*>", ""))
            .problems()
            .stream()
            .anyMatch(p -> p.message().contains("incompatible")));
    assertTrue(
        inspect(
                xml(Controller.class, computed("#good"))
                    .replace("property='text'", "property='width'"))
            .problems()
            .stream()
            .anyMatch(p -> p.message().contains("writable")));
    assertNull(System.getProperty("controller.metadata.initialized"));
  }

  /**
   * Verifies that construction and dynamic resolution are reported.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void constructionAndDynamicResolutionAreReported() throws Exception {
    assertTrue(
        inspect(xml(AmbiguousController.class, "")).problems().stream()
            .anyMatch(p -> p.message().contains("Ambiguous ViewModel constructor")));
    assertTrue(
        inspect(xml(WrongController.class, direct("badge"))).problems().stream()
            .anyMatch(p -> p.message().contains("No constructor")));
    assertTrue(
        inspect(xml(DynamicController.class, direct("badge"))).problems().stream()
            .anyMatch(p -> p.severity().equals("WARNING")));
  }

  /**
   * Verifies that component resource selects its own controller and view model.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void componentResourceSelectsItsOwnControllerAndViewModel() throws Exception {
    String xml =
        "<?neitzel-model "
            + Model.class.getName()
            + "?><fx:root xmlns:fx='http://javafx.com/fxml/1' fx:id='root'"
            + " type='javafx.scene.layout.VBox'/>";
    var metadata =
        BindingDiscovery.inspect(
            xml,
            "badge",
            "view",
            "",
            "",
            Component.class.getName().replace('.', '/') + ".fxml",
            getClass().getClassLoader());
    assertTrue(
        metadata.targets().stream()
            .anyMatch(t -> t.control().equals("root") && t.property().equals("caption")),
        "Actual Component root properties missing");
    assertEquals(Component.class.getName(), metadata.controller());
    assertEquals(Replacement.class.getName(), metadata.viewModel());
    assertTrue(metadata.computed().stream().anyMatch(m -> m.method().equals("#caption")));
    assertNull(System.getProperty("component.metadata.initialized"));
    assertTrue(inspect(xml).diagnostics().stream().anyMatch(d -> d.contains("captured FXML")));
    var unresolved = BindingDiscovery.inspect(xml, "name", "view", getClass().getClassLoader());
    assertTrue(
        unresolved.targets().stream()
            .anyMatch(t -> t.property().equals("style") && t.status().equals("UNRESOLVED")),
        "Unknown Component ViewModel was certified as generic");
  }
}
