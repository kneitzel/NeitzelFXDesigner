package fixture.components;

@jakarta.inject.Singleton
public class Greeting implements AutoCloseable {
  public final String identity = java.util.UUID.randomUUID().toString();
  public String prefix = "sample";
  public int closes;

  public void close() {
    closes++;
  }

  public String text() {
    return prefix + "-" + identity;
  }
}
