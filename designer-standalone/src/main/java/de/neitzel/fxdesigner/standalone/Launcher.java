package de.neitzel.fxdesigner.standalone;

/** Plain launcher supports the development classpath packaging of JavaFX. */
public final class Launcher {
  public static void main(String[] args) {
    javafx.application.Application.launch(DesignerApplication.class, args);
  }
}
