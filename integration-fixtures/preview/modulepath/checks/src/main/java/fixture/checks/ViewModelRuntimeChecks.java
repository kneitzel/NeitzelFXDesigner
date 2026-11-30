package fixture.checks;

import de.neitzel.fx.view.*;
import de.neitzel.injection.ApplicationContext;
import fixture.model.Person;
import java.util.concurrent.*;
import javafx.application.Platform;
import javafx.scene.control.*;

/** Exercises view model runtime in the running integration scenario. */
public final class ViewModelRuntimeChecks {

  /** Creates an instance of {@code ViewModelRuntimeChecks}. */
  public ViewModelRuntimeChecks() {}

  /**
   * Checks {@code Custom property initial value} and {@code Custom property writeback}.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  public static void run() throws Exception {
    var ready = new CountDownLatch(1);
    Platform.startup(
        () -> {
          Platform.setImplicitExit(false);
          ready.countDown();
        });
    if (!ready.await(10, TimeUnit.SECONDS)) throw new AssertionError("Toolkit startup");
    try {
      PreviewChecks.fx(
          () -> {
            var loader = ViewModelRuntimeChecks.class.getClassLoader();
            for (String name : java.util.List.of("Custom", "Replacement")) {
              var model = new Person();
              var context = new ApplicationContext("fixture.components");
              var view =
                  ViewLoader.load(
                      loader.getResource("fixture/components/" + name + ".fxml"), model, context);
              var field = (TextField) view.getRoot().lookup("#badge");
              PreviewChecks.check(
                  field
                      .getText()
                      .equals(name.equals("Custom") ? "Custom badge" : "Replacement badge"),
                  "Custom property initial value");
              field.setText("Edited badge");
              PreviewChecks.check(
                  view.property("badge").getValue().equals("Edited badge"),
                  "Custom property writeback");
              PreviewChecks.check(
                  !((Label) view.getRoot().lookup("#computed")).getText().isEmpty(),
                  "Computed method did not run");
              if (name.equals("Custom")) {
                PreviewChecks.check(
                    view.property("name").getValue().equals(model.getName()),
                    "Subclass accessor shadowed Model attribute");
                PreviewChecks.check(
                    view.property("latestMessage") != null, "Missing reserved property");
              } else
                PreviewChecks.check(
                    view.property("name") == null, "Replacement inherited Model attribute");
            }
            return null;
          });
      System.out.println("PASS viewmodels " + PreviewChecks.checks);
    } finally {
      Platform.exit();
    }
  }
}
