package fixture.components;

/** Legacy converter fixture used to check discovery of direction capabilities. */
public class LegacyRankConverter extends RankConverter {
  static {
    System.setProperty("fixture.converter.initialized", "LegacyRankConverter");
  }

  /** Creates legacy rank converter. */
  public LegacyRankConverter() {
    throw new AssertionError("Discovery must not construct Converters");
  }
}
