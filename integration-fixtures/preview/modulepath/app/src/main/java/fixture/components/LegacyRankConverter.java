package fixture.components;

public class LegacyRankConverter extends RankConverter {
  static {
    System.setProperty("fixture.converter.initialized", "LegacyRankConverter");
  }

  public LegacyRankConverter() {
    throw new AssertionError("Discovery must not construct Converters");
  }
}
