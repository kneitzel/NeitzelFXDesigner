package de.neitzel.fxdesigner.protocol;

import java.util.Map;

/** Logical target pixels; finite Double.MAX_VALUE represents an unbounded maximum. */
public record LayoutMetrics(
    String occurrence,
    double minWidth,
    double prefWidth,
    double maxWidth,
    double minHeight,
    double prefHeight,
    double maxHeight,
    double baseline,
    String bias) {
  public LayoutMetrics {
    if (occurrence == null || occurrence.isBlank() || occurrence.length() > 4096)
      throw new IllegalArgumentException("Invalid occurrence");
    for (double value :
        new double[] {minWidth, prefWidth, maxWidth, minHeight, prefHeight, maxHeight, baseline})
      if (!Double.isFinite(value) || value < 0)
        throw new IllegalArgumentException("Invalid target measurement");
    if (!java.util.Set.of("NONE", "HORIZONTAL", "VERTICAL").contains(bias))
      throw new IllegalArgumentException("Invalid content bias");
  }

  public Map<String, String> encode() {
    return Map.of(
        "occurrence",
        occurrence,
        "minWidth",
        "" + minWidth,
        "prefWidth",
        "" + prefWidth,
        "maxWidth",
        "" + maxWidth,
        "minHeight",
        "" + minHeight,
        "prefHeight",
        "" + prefHeight,
        "maxHeight",
        "" + maxHeight,
        "baseline",
        "" + baseline,
        "bias",
        bias);
  }

  public static LayoutMetrics decode(Map<String, String> m) {
    return new LayoutMetrics(
        m.get("occurrence"),
        number(m, "minWidth"),
        number(m, "prefWidth"),
        number(m, "maxWidth"),
        number(m, "minHeight"),
        number(m, "prefHeight"),
        number(m, "maxHeight"),
        number(m, "baseline"),
        m.get("bias"));
  }

  private static double number(Map<String, String> m, String key) {
    return Double.parseDouble(m.get(key));
  }
}
