package de.neitzel.fxdesigner.protocol;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Build-produced Model signatures, independent of host toolkit and application runtime.
 *
 * @param model application model exposed to the view
 * @param properties named values used to describe the declaration
 */
public record ModelMetadata(String model, List<Property> properties) {
  /** Version identifier {@code 1.0}. */
  public static final String VERSION = "1.0";
  /** Limit used by model metadata. */
  public static final int LIMIT = 256 * 1024;

  /**
   * Property for model metadata carrying name, type and element type.
   *
   * @param name name used for lookup or display
   * @param type declared type or category
   * @param elementType declared type of collection elements
   * @param reader source from which encoded characters are read
   * @param writer destination receiving the encoded characters
   */
  public record Property(
      String name, String type, String elementType, String reader, String writer) {
    /**
     * Creates property from name, type and element type.
     *
     * @param name name used for lookup or display
     * @param type declared type or category
     * @param elementType declared type of collection elements
     * @param reader source from which encoded characters are read
     * @param writer destination receiving the encoded characters
     */
    public Property {
      for (String value : List.of(name, type, reader, writer))
        if (!value.matches("[\\w.$\\[;]+"))
          throw new IllegalArgumentException("Invalid Model signature");
      if (!elementType.isEmpty() && !elementType.matches("[\\w.$\\[;]+"))
        throw new IllegalArgumentException("Invalid element type");
    }
  }

  /**
   * Creates model metadata from model and properties.
   *
   * @param model application model exposed to the view
   * @param properties named values used to describe the declaration
   */
  public ModelMetadata {
    if (!model.matches("[\\w$]+(\\.[\\w$]+)+"))
      throw new IllegalArgumentException("Invalid Model type");
    properties = List.copyOf(properties);
    if (properties.size() > 256
        || properties.stream().map(Property::name).distinct().count() != properties.size())
      throw new IllegalArgumentException("Duplicate or excessive Model properties");
  }

  /**
   * Computes the classpath resource name used to publish a model's compiled signatures.
   *
   * @param model application model exposed to the view
   * @return resource name or location to resolve
   */
  public static String resource(String model) {
    return "META-INF/neitzel-fx-designer/models/"
        + new ModelMetadata(model, List.of()).model()
        + ".properties";
  }

  /**
   * Serializes the schema version and model properties in deterministic order.
   *
   * @return encoded bytes for model metadata
   */
  public byte[] encode() {
    var p = new TreeMap<String, String>();
    p.put("schemaVersion", VERSION);
    p.put("model", model);
    p.put("count", "" + properties.size());
    for (int i = 0; i < properties.size(); i++) {
      var a = properties.get(i);
      String k = "property." + i + ".";
      p.put(k + "name", a.name());
      p.put(k + "type", a.type());
      p.put(k + "element", a.elementType());
      p.put(k + "reader", a.reader());
      p.put(k + "writer", a.writer());
    }
    var text = new StringBuilder();
    p.forEach((k, v) -> text.append(k).append('=').append(v).append('\n'));
    return text.toString().getBytes(StandardCharsets.UTF_8);
  }

  /**
   * Reads compiled model signatures and validates the metadata schema.
   *
   * @param input data presented for parsing or validation
   * @return decoded model metadata
   * @throws IOException if reading or writing the required data fails
   */
  public static ModelMetadata read(InputStream input) throws IOException {
    byte[] bytes = input.readNBytes(LIMIT + 1);
    if (bytes.length > LIMIT) throw new IOException("Model metadata exceeds limit");
    try {
      var p = new Properties();
      p.load(new InputStreamReader(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8));
      if (!VERSION.equals(p.getProperty("schemaVersion")))
        throw new IllegalArgumentException("Unsupported Model metadata schema");
      int count = Integer.parseInt(p.getProperty("count"));
      if (count < 0 || count > 256 || p.size() != 3 + 5 * count)
        throw new IllegalArgumentException("Invalid Model metadata fields");
      var attributes = new ArrayList<Property>();
      for (int i = 0; i < count; i++) {
        String k = "property." + i + ".";
        attributes.add(
            new Property(
                p.getProperty(k + "name"),
                p.getProperty(k + "type"),
                p.getProperty(k + "element"),
                p.getProperty(k + "reader"),
                p.getProperty(k + "writer")));
      }
      return new ModelMetadata(p.getProperty("model"), attributes);
    } catch (RuntimeException e) {
      throw new IOException("Invalid Model metadata: " + e.getMessage(), e);
    }
  }
}
