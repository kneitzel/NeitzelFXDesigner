module fixture.preview {
  requires fixture.app;
  requires injection;
  requires javafx.graphics;
  requires de.neitzel.fxdesigner.preview;

  exports fixture.preview to
      fixture.checks,
      de.neitzel.fxdesigner.target;
}
