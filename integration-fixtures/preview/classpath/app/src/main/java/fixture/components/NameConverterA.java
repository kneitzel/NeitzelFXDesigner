package fixture.components;

/** Fixture converter offering a selectable conversion for a name attribute. */
@de.neitzel.fxdesigner.preview.ConverterCapabilities(
    modelType = String.class,
    controlType = String.class,
    reverse = true)
public class NameConverterA extends RankConverter {
  static {
    System.setProperty("fixture.converter.initialized", "NameConverterA");
  }

  /** Creates name converter a. */
  public NameConverterA() {
    throw new AssertionError("Discovery must not construct Converters");
  }
}
