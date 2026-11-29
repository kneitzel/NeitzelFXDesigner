/** Declares the preview providers loaded in the target JVM for the Spring DI integration fixture. */
module fixture.spring.preview {
  requires de.neitzel.fxdesigner.preview;
  requires fixture.spring.app;
  requires fx;

  exports fixture.spring.preview;
}
