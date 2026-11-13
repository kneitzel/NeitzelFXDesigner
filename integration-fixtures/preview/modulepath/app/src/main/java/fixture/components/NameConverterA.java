package fixture.components;

@de.neitzel.fxdesigner.preview.ConverterCapabilities(
    modelType = String.class,
    controlType = String.class,
    reverse = true)
public class NameConverterA extends RankConverter {
  static {
    System.setProperty("fixture.converter.initialized", "NameConverterA");
  }

  public NameConverterA() {
    throw new AssertionError("Discovery must not construct Converters");
  }
}
