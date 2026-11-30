package fixture.components;

/** Fixture bean exposing the greeting displayed by the preview. */
@jakarta.inject.Singleton
public class Greeting implements AutoCloseable {

  /** Creates an instance of {@code Greeting}. */
  public Greeting() {}

  /** Identity used to correlate the requested operation. */
  public final String identity = java.util.UUID.randomUUID().toString();
  /** Prefix used when constructing or resolving names. */
  public String prefix = "sample";
  /** Counter used to verify cleanup of owned resources. */
  public int closes;

  /** Releases resources owned by this instance. */
  public void close() {
    closes++;
  }

  /**
   * Supplies the text rendered by the fixture.
   *
   * @return text to read or replace
   */
  public String text() {
    return prefix + "-" + identity;
  }
}
