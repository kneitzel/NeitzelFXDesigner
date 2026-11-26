package fixture.spring.app;

import jakarta.annotation.PreDestroy;
import java.util.ArrayList;
import java.util.List;

/** An in-memory service shared by all View objects in one Spring context. */
public final class FixtureService {
  private final String label;
  private final List<Object> live = new ArrayList<>();
  private int released;
  private int atShutdown = -1;
  private int shutdowns;

  public FixtureService(String label) { this.label = label; }

  public String label() { return label; }

  public void created(Object object) { live.add(object); }

  public void release(Object object) {
    if (!live.remove(object)) throw new IllegalStateException("Unknown View object: " + object);
    released++;
  }

  public int liveCount() { return live.size(); }

  public int releasedCount() { return released; }

  public int liveAtShutdown() { return atShutdown; }

  public int shutdownCount() { return shutdowns; }

  @PreDestroy
  public void shutdown() {
    atShutdown = live.size();
    shutdowns++;
    System.out.println("SPRING CLOSED " + label + " live=" + atShutdown + " released=" + released);
  }
}
