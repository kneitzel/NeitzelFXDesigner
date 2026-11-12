package de.neitzel.fxdesigner.host;

import java.util.ArrayDeque;

/** Session-local resource ownership, closed once in reverse acquisition order. */
public final class SessionScope implements AutoCloseable {
  private final ArrayDeque<AutoCloseable> resources = new ArrayDeque<>();
  private boolean closed;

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
