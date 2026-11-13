package fixture.components;

@de.neitzel.fxdesigner.preview.ConverterCapabilities(
    modelType = Integer.class,
    controlType = String.class)
public class ForwardRankConverter implements de.neitzel.fx.view.Converter {
  static {
    System.setProperty("fixture.converter.initialized", "ForwardRankConverter");
  }

  public ForwardRankConverter() {
    throw new AssertionError("Discovery must not construct Converters");
  }

  public Object toControlValue(Object value) {
    return "";
  }
}
