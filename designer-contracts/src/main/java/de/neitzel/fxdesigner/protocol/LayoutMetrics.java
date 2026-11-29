package de.neitzel.fxdesigner.protocol;

import java.util.Map;

/**
 * Logical target pixels; finite Double.MAX_VALUE represents an unbounded maximum.
 *
 * @param occurrence identity of a rendered node within one preview
 * @param minWidth minimum horizontal extent in logical pixels
 * @param prefWidth preferred horizontal extent in logical pixels
 * @param maxWidth maximum horizontal extent in logical pixels
 * @param minHeight minimum vertical extent in logical pixels
 * @param prefHeight preferred vertical extent in logical pixels
 * @param maxHeight maximum vertical extent in logical pixels
 * @param baseline state captured before applying the change
 * @param bias direction used to resolve a boundary between source ranges
 */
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
  /**
   * Creates layout metrics from occurrence, min width and pref width.
   *
   * @param occurrence identity of a rendered node within one preview
   * @param minWidth minimum horizontal extent in logical pixels
   * @param prefWidth preferred horizontal extent in logical pixels
   * @param maxWidth maximum horizontal extent in logical pixels
   * @param minHeight minimum vertical extent in logical pixels
   * @param prefHeight preferred vertical extent in logical pixels
   * @param maxHeight maximum vertical extent in logical pixels
   * @param baseline state captured before applying the change
   * @param bias direction used to resolve a boundary between source ranges
   */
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

  /**
   * Exports the occurrence identifier and logical pixel measurements as wire fields.
   *
   * @return entries indexed for layout metrics lookup
   */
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

  /**
   * Reads measured minimum, preferred and maximum dimensions for one rendered occurrence.
   *
   * @param m named metadata fields in wire order
   * @return decoded layout metrics
   */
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

  /**
   * Reads a required numeric dimension from the metadata map.
   *
   * @param m named metadata fields in wire order
   * @param key field name in the wire metadata
   * @return phone entry or numeric value to validate
   */
  private static double number(Map<String, String> m, String key) {
    return Double.parseDouble(m.get(key));
  }
}
