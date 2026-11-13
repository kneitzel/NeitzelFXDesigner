module fixture.app {
  requires fx;
  requires de.neitzel.fxdesigner.preview;
  requires injection;
  requires jakarta.inject;
  requires javafx.controls;
  requires javafx.fxml;

  exports fixture.model to
      fixture.preview,
      fixture.checks;
  exports fixture.components to
      fixture.preview,
      fixture.checks;

  opens fixture.components;
  opens fixture.model to
      fx;
}
