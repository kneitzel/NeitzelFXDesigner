package de.neitzel.fxdesigner.target;

import de.neitzel.fxdesigner.preview.ExampleDescriptor;
import java.io.*;
import java.net.URL;
import java.util.*;

/** Reads only bounded metadata resources, never ServiceLoader providers or application classes. */
public final class ExampleCatalog {
  /** Resource identifier {@code META-INF/neitzel-fx-designer/examples.properties}. */
  public static final String RESOURCE = "META-INF/neitzel-fx-designer/examples.properties";

  /** Prevents instantiation of the static example catalog helpers. */
  private ExampleCatalog() {}

  /**
   * Collects preview examples from bounded classpath metadata resources.
   *
   * @param loader class loader for the relevant runtime
   * @return callback requesting fresh target metadata
   * @throws IOException if reading or writing the required data fails
   */
  public static List<ExampleDescriptor> discover(ClassLoader loader) throws IOException {
    var examples = new TreeMap<String, ExampleDescriptor>();
    var resources = loader.getResources(RESOURCE);
    int files = 0;
    while (resources.hasMoreElements()) {
      if (++files > 128) throw new IOException("Too many example catalogs");
      for (var e : read(resources.nextElement()))
        if (examples.putIfAbsent(e.id(), e) != null)
          throw new IOException("Duplicate example ID: " + e.id());
      if (examples.size() > 1024) throw new IOException("Too many examples");
    }
    return List.copyOf(examples.values());
  }

  /**
   * Reads and validates the metadata resource describing preview examples.
   *
   * @param resource resource name or location to resolve
   * @return decoded ordered entries
   * @throws IOException if reading or writing the required data fails
   */
  public static List<ExampleDescriptor> read(URL resource) throws IOException {
    var p =
        new Properties() {
          @Override
          public synchronized Object put(Object key, Object value) {
            if (containsKey(key)) throw new IllegalArgumentException("Duplicate descriptor key");
            return super.put(key, value);
          }
        };
    try (var in = resource.openStream()) {
      byte[] bytes = in.readNBytes(1024 * 1024 + 1);
      if (bytes.length > 1024 * 1024) throw new IOException("Example catalog exceeds 1 MiB");
      p.load(
          new StringReader(
              java.nio.charset.StandardCharsets.UTF_8
                  .newDecoder()
                  .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                  .decode(java.nio.ByteBuffer.wrap(bytes))
                  .toString()));
      if (!"1".equals(p.getProperty("format")))
        throw new IOException("Unsupported example catalog format");
      int count = Integer.parseInt(p.getProperty("count"));
      if (count < 1 || count > 1024) throw new IOException("Invalid example count");
      var result = new ArrayList<ExampleDescriptor>();
      var keys = new HashSet<>(Set.of("format", "count"));
      for (int i = 0; i < count; i++) {
        String prefix = "example." + i + ".";
        String[] fields = {
          "id", "label", "modelType", "providerClass", "viewResource", "componentPackage"
        };
        for (String field : fields) keys.add(prefix + field);
        result.add(
            new ExampleDescriptor(
                p.getProperty(prefix + "id"),
                p.getProperty(prefix + "label"),
                p.getProperty(prefix + "modelType"),
                p.getProperty(prefix + "providerClass"),
                p.getProperty(prefix + "viewResource"),
                p.getProperty(prefix + "componentPackage")));
      }
      if (!keys.equals(p.stringPropertyNames()))
        throw new IOException("Unknown or missing example fields");
      return List.copyOf(result);
    } catch (IllegalArgumentException e) {
      throw new IOException("Invalid example catalog", e);
    }
  }
}
