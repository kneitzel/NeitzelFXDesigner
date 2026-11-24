package de.neitzel.fxdesigner.target;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class BindingDiscoveryTest {
  public static class Address {
    public String getStreet() {
      throw new AssertionError("Getter executed");
    }

    public void setStreet(String s) {
      throw new AssertionError("Setter executed");
    }
  }

  public static class Model {
    static {
      System.setProperty("discovery.model.initialized", "yes");
    }

    public Model() {
      throw new AssertionError("Model constructed");
    }

    public String getName() {
      throw new AssertionError("Getter executed");
    }

    public void setName(String s) {}

    public int getRank() {
      return 0;
    }

    public void setRank(int n) {}

    public Address getHome() {
      return null;
    }

    public void setHome(Address a) {}

    public List<Address> getVisits() {
      return null;
    }

    public void setVisits(List<Address> a) {}

    public String getReadOnly() {
      return "";
    }
  }

  private String fxml() {
    return "<?neitzel-model "
        + Model.class.getName()
        + "?><?import javafx.scene.control.TextField?><TextField"
        + " xmlns:fx=\"http://javafx.com/fxml/1\" fx:id=\"input\"/>";
  }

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

  @de.neitzel.fx.view.ViewModelClass(Commands.class)
  public static class Controller {}

  public static class Commands {
    public Commands(Model model) {
      throw new AssertionError("Discovery constructed the ViewModel");
    }

    public de.neitzel.fx.view.Command getOpen() {
      throw new AssertionError("Discovery executed the Command getter");
    }
  }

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

  public static class NumberModel {
    public Number getAmount() {
      return null;
    }

    public void setAmount(Number n) {}
  }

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
