package fixture.components;

@de.neitzel.fxdesigner.preview.ConverterCapabilities(
    modelType = Integer.class,
    controlType = String.class,
    reverse = true)
@jakarta.inject.Singleton
public class RankConverter implements de.neitzel.fx.view.Converter {
  public Object toControlValue(Object value) {
    return String.valueOf(value);
  }

  public Object toAttributeValue(Object value) {
    return Integer.valueOf((String) value);
  }
}
