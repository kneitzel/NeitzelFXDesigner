package fixture.components;

/** Converter fixture that exposes only the model-to-control direction. */
@de.neitzel.fxdesigner.preview.ConverterCapabilities(
    modelType = Integer.class,
    controlType = String.class)
public class ForwardRankConverter implements de.neitzel.fx.view.Converter {
  static {
    System.setProperty("fixture.converter.initialized", "ForwardRankConverter");
  }

  /** Creates forward rank converter. */
  public ForwardRankConverter() {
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
