package fixture.spring.app;

import jakarta.annotation.PreDestroy;
import java.util.ArrayList;
import java.util.List;

/** An in-memory service shared by all View objects in one Spring context. */
public final class FixtureService {
  /** Label shown to the user. */
  private final String label;
  /** Live retained for fixture service. */
  private final List<Object> live = new ArrayList<>();
  /** Released used by fixture service. */
  private int released;
  /** At shutdown used by fixture service. */
  private int atShutdown = -1;
  /** Shutdowns used by fixture service. */
  private int shutdowns;

  /**
   * Initializes fixture service with label.
   *
   * @param label label shown to the user
   */
  public FixtureService(String label) { this.label = label; }

  /**
   * Returns label shown to the user.
   *
   * @return label shown to the user
   */
  public String label() { return label; }

  /**
   * Records creation of a view object in the fixture service.
   *
   * @param object instance whose state or signature is inspected
   */
  public void created(Object object) { live.add(object); }

  /**
   * Releases the recorded instance when its preview closes.
   *
   * @param object instance whose state or signature is inspected
   */
  public void release(Object object) {
    if (!live.remove(object)) throw new IllegalStateException("Unknown View object: " + object);
    released++;
  }

  /**
   * Reports how many fixture instances are still owned by the service.
   *
   * @return position or count calculated for fixture service
   */
  public int liveCount() { return live.size(); }

  /**
   * Returns released.
   *
   * @return released
   */
  public int releasedCount() { return released; }

  /**
   * Returns at shutdown.
   *
   * @return at shutdown
   */
  public int liveAtShutdown() { return atShutdown; }

  /**
   * Returns shutdowns.
   *
   * @return shutdowns
   */
  public int shutdownCount() { return shutdowns; }

  /** Closes the fixture service and records the final lifecycle state. */
  @PreDestroy
  public void shutdown() {
    atShutdown = live.size();
    shutdowns++;
    System.out.println("SPRING CLOSED " + label + " live=" + atShutdown + " released=" + released);
  }
}
