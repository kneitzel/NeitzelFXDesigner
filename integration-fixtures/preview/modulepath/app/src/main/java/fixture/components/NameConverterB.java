package fixture.components;

@de.neitzel.fxdesigner.preview.ConverterCapabilities(
    modelType = String.class,
    controlType = String.class,
    reverse = true)
public class NameConverterB extends RankConverter {
  static {
    System.setProperty("fixture.converter.initialized", "NameConverterB");
  }

  public NameConverterB() {
    throw new AssertionError("Discovery must not construct Converters");
  }
}
