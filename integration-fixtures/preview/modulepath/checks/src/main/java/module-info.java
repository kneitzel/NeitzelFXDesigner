/** Declares the checks of isolated preview loading for the module-path integration fixture. */
module fixture.checks {
  requires fixture.app;
  requires fixture.preview;
  requires de.neitzel.fxdesigner.target;
  requires de.neitzel.fxdesigner.contracts;
  requires de.neitzel.fxdesigner.preview;
  requires fx;
  requires injection;
  requires javafx.controls;
  requires javafx.fxml;
}
