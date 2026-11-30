package de.neitzel.fxdesigner.host;

import java.util.ArrayDeque;

/** Session-local resource ownership, closed once in reverse acquisition order. */
public final class SessionScope implements AutoCloseable {

  /** Creates an instance of {@code SessionScope}. */
  public SessionScope() {}

  /** Resources included in the current context. */
  private final ArrayDeque<AutoCloseable> resources = new ArrayDeque<>();
  /** Whether closed applies. */
  private boolean closed;

  /**
   * Registers a resource for disposal in reverse acquisition order.
   *
   * @param <T> type of value produced or consumed
   * @param resource resource name or location to resolve
   * @return value produced by the supplied operation
   */
  public synchronized <T extends AutoCloseable> T own(T resource) {
    if (closed) {
      try {
        resource.close();
      } catch (Exception e) {
        throw new IllegalStateException("Closed scope cleanup failed", e);
      }
      throw new IllegalStateException("Session closed");
    }
    resources.push(resource);
    return resource;
  }

  /** {@inheritDoc} */
  @Override
  public synchronized void close() {
    if (closed) return;
    closed = true;
    RuntimeException failure = null;
    while (!resources.isEmpty()) {
      try {
        resources.pop().close();
      } catch (Exception e) {
        if (failure == null) failure = new IllegalStateException("Session cleanup failed");
        failure.addSuppressed(e);
      }
    }
    if (failure != null) throw failure;
  }
}
