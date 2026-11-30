package fixture.components;

/** Fixture converter linking the rank property with its displayed representation. */
@de.neitzel.fxdesigner.preview.ConverterCapabilities(
    modelType = Integer.class,
    controlType = String.class,
    reverse = true)
@jakarta.inject.Singleton
public class RankConverter implements de.neitzel.fx.view.Converter {

  /** Creates an instance of {@code RankConverter}. */
  public RankConverter() {}

  /**
   * Converts a model-side value to its control-side representation.
   *
   * @param value value supplied to the operation
   * @return a model-side value to its control-side representation
   */
  public Object toControlValue(Object value) {
    return String.valueOf(value);
  }

  /**
   * Converts a control-side value to its model-side representation.
   *
   * @param value value supplied to the operation
   * @return a control-side value to its model-side representation
   */
  public Object toAttributeValue(Object value) {
    return Integer.valueOf((String) value);
  }
}
