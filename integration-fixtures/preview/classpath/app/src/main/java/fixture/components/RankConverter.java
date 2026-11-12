package fixture.components;

@jakarta.inject.Singleton
public class RankConverter implements de.neitzel.fx.view.Converter {
  public Object toControlValue(Object value) {
    return String.valueOf(value);
  }

  public Object toAttributeValue(Object value) {
    return Integer.valueOf((String) value);
  }
}
