package de.neitzel.fxdesigner.protocol;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Metadata payload format 1. Properties escaping preserves arbitrary labels without class loading.
 */
public final class PreviewMessages {
  /** Prevents instantiation of the static preview messages helpers. */
  private PreviewMessages() {}

  /**
   * Encodes named message fields using the escaping rules of Java properties.
   *
   * @param values values forming the operation's input
   * @return encoded bytes for preview messages
   * @throws IOException if reading or writing the required data fails
   */
  public static byte[] encode(Map<String, String> values) throws IOException {
    var p = new Properties();
    p.putAll(values);
    var w = new StringWriter();
    p.store(w, null);
    byte[] bytes = w.toString().getBytes(StandardCharsets.UTF_8);
    if (bytes.length > WireProtocol.MAX_METADATA) throw new IOException("Metadata too large");
    return bytes;
  }

  /**
   * Parses the named fields transported in a metadata message payload.
   *
   * @param bytes encoded bytes to inspect or transfer
   * @return decoded lookup table
   * @throws IOException if reading or writing the required data fails
   */
  public static Map<String, String> decode(byte[] bytes) throws IOException {
    if (bytes.length > WireProtocol.MAX_METADATA) throw new IOException("Metadata too large");
    var p =
        new Properties() {
          public synchronized Object put(Object k, Object v) {
            if (containsKey(k)) throw new IllegalArgumentException("Duplicate metadata key");
            return super.put(k, v);
          }
        };
    p.load(
        new StringReader(
            StandardCharsets.UTF_8
                .newDecoder()
                .decode(java.nio.ByteBuffer.wrap(bytes))
                .toString()));
    var result = new TreeMap<String, String>();
    for (String k : p.stringPropertyNames()) result.put(k, p.getProperty(k));
    return Map.copyOf(result);
  }
}
