package de.neitzel.fxdesigner.standalone;

import de.neitzel.fxdesigner.build.DesignerVersion;

/** Plain entry point shared by the packaged launcher and development runs. */
public final class Launcher {

  /** Creates an instance of {@code Launcher}. */
  public Launcher() {}

  /**
   * Handles help, version and argument validation before launching the standalone JavaFX editor.
   *
   * @param args arguments passed by the launcher
   */
  public static void main(String[] args) {
    if (args.length == 1 && args[0].equals("--help")) {
      System.out.println(StandaloneOptions.USAGE);
      return;
    }
    if (args.length == 1 && args[0].equals("--version")) {
      System.out.println(
          "Neitzel FX Designer "
              + DesignerVersion.value()
              + "; Java "
              + System.getProperty("java.version")
              + "; runtime "
              + System.getProperty("java.home"));
      return;
    }
    try {
      StandaloneOptions.parse(java.util.List.of(args));
    } catch (IllegalArgumentException error) {
      System.err.println(error.getMessage() + "\n" + StandaloneOptions.USAGE);
      System.exit(2);
      return;
    }
    javafx.application.Application.launch(DesignerApplication.class, args);
  }
}
