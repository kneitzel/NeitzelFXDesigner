package fixture.components;

@de.neitzel.fxdesigner.preview.ConverterCapabilities(
    modelType = Integer.class,
    controlType = String.class,
    reverse = true)
public class BrokenReverseConverter implements de.neitzel.fx.view.Converter {
  static {
    System.setProperty("fixture.converter.initialized", "BrokenReverseConverter");
  }

  public BrokenReverseConverter() {
    throw new AssertionError("Discovery must not construct Converters");
  }

  public Object toControlValue(Object value) {
    return "";
  }
}
