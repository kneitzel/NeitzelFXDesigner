package fixture.components;

/** Alternative fixture converter for the same name attribute. */
@de.neitzel.fxdesigner.preview.ConverterCapabilities(
    modelType = String.class,
    controlType = String.class,
    reverse = true)
public class NameConverterB extends RankConverter {
  static {
    System.setProperty("fixture.converter.initialized", "NameConverterB");
  }

  /** Creates name converter b. */
  public NameConverterB() {
    throw new AssertionError("Discovery must not construct Converters");
  }
}
