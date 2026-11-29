/** Declares the application loaded by the target worker for the module-path integration fixture. */
module fixture.app {
  requires fx;

  provides de.neitzel.fx.view.ViewModelRegistry with
      fixture.generated.GeneratedViewModelRegistry;

  exports fixture.generated;

  opens fixture.generated;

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
