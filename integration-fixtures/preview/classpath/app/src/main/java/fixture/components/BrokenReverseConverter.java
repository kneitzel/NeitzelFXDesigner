package fixture.components;

/** Converter fixture with an incompatible reverse conversion contract. */
@de.neitzel.fxdesigner.preview.ConverterCapabilities(
    modelType = Integer.class,
    controlType = String.class,
    reverse = true)
public class BrokenReverseConverter implements de.neitzel.fx.view.Converter {
  static {
    System.setProperty("fixture.converter.initialized", "BrokenReverseConverter");
  }

  /** Creates broken reverse converter. */
  public BrokenReverseConverter() {
    throw new AssertionError("Discovery must not construct Converters");
  }

  /**
   * Converts a model-side value to its control-side representation.
   *
   * @param value value supplied to the operation
   * @return an empty string
   */
  public Object toControlValue(Object value) {
    return "";
  }
}
