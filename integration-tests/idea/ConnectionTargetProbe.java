package qualification;

import java.nio.file.*;
import java.util.concurrent.*;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.stage.Window;

/** In the disposable target JVM, inspect the controls that the IDE actually launched. */
public final class ConnectionTargetProbe {

  /** Creates an instance of {@code ConnectionTargetProbe}. */
  public ConnectionTargetProbe() {}
  /**
   * Installs the observation hook before the instrumented application starts.
   *
   * @param directory filesystem directory used by this operation
   */
  public static void premain(String directory) {
    if (!System.getProperty("sun.java.command", "")
        .startsWith("de.neitzel.fxdesigner.target.WorkerMain ")) return;
    Thread.ofPlatform().daemon().start(() -> Probe.observe(Path.of(directory)));
  }

  /** Observes  in the running IntelliJ host. */
  private static final class Probe {

    /** Creates an instance of {@code Probe}. */
    private Probe() {}
    /**
     * Waits for the target and collects evidence from its live controls.
     *
     * @param directory filesystem directory used by this operation
     */
    private static void observe(Path directory) {
      try {
        while (true) {
          Thread.sleep(200);
          var result = new FutureTask<>(() -> inspect(directory));
          try {
            Platform.runLater(result);
          } catch (IllegalStateException starting) {
            continue;
          }
          if (result.get(10, TimeUnit.SECONDS)) return;
        }
      } catch (Throwable ex) {
        try {
          Files.writeString(directory.resolve("target-error.txt"), ex + " " + ex.getCause());
        } catch (Exception writeError) {
          ex.printStackTrace();
        }
      }
    }

    /** Whether changed applies. */
    private static boolean changed;

    /**
     * Inspects the running fixture and records the observed state.
     *
     * @param directory filesystem directory used by this operation
     * @return whether the inspect condition holds
     * @throws Exception if the fixture cannot be prepared or executed
     */
    private static boolean inspect(Path directory) throws Exception {
      var window =
          Window.getWindows().stream()
              .filter(Window::isShowing)
              .filter(w -> w.getScene().lookup("#protocol") instanceof ComboBox)
              .findFirst();
      if (window.isEmpty()) return false;
      var root = window.get().getScene().getRoot();
      var user = (TextField) root.lookup("#user");
      var mirror = (Label) root.lookup("#label");
      var auto = (TextField) root.lookup("#autoCompleteTextField");
      if (changed) {
        if (!Files.exists(directory.resolve("unrelated-saved"))) return false;
        if (!"changed@example.org".equals(user.getText())
            || !user.getText().equals(mirror.getText()))
          throw new AssertionError("Unrelated save reset interactive state");
        Files.writeString(directory.resolve("retained-imap"), "" + ProcessHandle.current().pid());
        return true;
      }
      var protocol = ((ComboBox<?>) root.lookup("#protocol")).getValue().toString();
      boolean imap = protocol.equals("IMAP");
      String id = imap ? "imap" : "jmap";
      if (!Files.readString(directory.resolve("attempt")).equals(id))
        throw new AssertionError("Wrong example " + id);
      if (!root.lookupAll(".label").stream()
          .anyMatch(n -> n instanceof Label l && l.getText().equals("Protokoll")))
        throw new AssertionError("Missing localized protocol label");
      if (!((Label) root.lookup("#label2")).getText().equals("Kontoprüfung")
          || !((TextField) root.lookup("#endpoint"))
              .getText()
              .equals(imap ? "imap.example.org" : "https://mail.example.org/.well-known/jmap")
          || !user.getText().equals(imap ? "anna@example.org" : "ben@example.org")
          || !user.getText().equals(mirror.getText())
          || !user.getText().equals(auto.getText())
          || root.lookup("#port").isDisabled() == imap
          || root.lookup("#account").isDisabled() != imap
          || !((Spinner<?>) root.lookup("#nonNegativeIntegerSpinner")).getValue().equals(14))
        throw new AssertionError("Unexpected rendered data or field enablement in " + protocol);
      user.setText("changed@example.org");
      if (!user.getText().equals(mirror.getText()) || !user.getText().equals(auto.getText()))
        throw new AssertionError("Missing model write-back");
      changed = true;
      Files.writeString(
          directory.resolve("result-" + id),
          protocol + " · Protokoll · " + ProcessHandle.current().pid());
      return !imap;
    }
  }
}
