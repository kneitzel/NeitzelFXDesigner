package de.neitzel.fxdesigner.workflow;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.Test;

/** Verifies latest session behavior. */
class LatestSessionTest {

  /** Creates the LatestSessionTest fixture. */
  LatestSessionTest() {}

  /** Fixture resource used to exercise latest session test. */
  static class Resource implements AutoCloseable {
    /** Counter used to verify cleanup of owned resources. */
    final AtomicInteger closes;

    /**
     * Initializes resource with closes.
     *
     * @param closes counter used to verify cleanup of owned resources
     */
    Resource(AtomicInteger closes) {
      this.closes = closes;
    }

    /** Releases resources owned by this instance. */
    public void close() {
      closes.incrementAndGet();
    }
  }

  /**
   * Verifies that latest session retains replaces and releases.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void retainsReplacesAndReleases() throws Exception {
    var opens = new AtomicInteger();
    var closes = new AtomicInteger();
    try (var session = new LatestSession<Resource>()) {
      LatestSession.Factory<Resource> factory =
          () -> {
            opens.incrementAndGet();
            return new Resource(closes);
          };
      var first = session.submit("a", factory, r -> r).toCompletableFuture().get();
      assertSame(first, session.submit("a", factory, r -> r).toCompletableFuture().get());
      assertNotSame(first, session.submit("b", factory, r -> r).toCompletableFuture().get());
      assertEquals(2, opens.get());
      long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
      while (closes.get() < 1 && System.nanoTime() < deadline) Thread.sleep(10);
      assertEquals(1, closes.get());
    }
    long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
    while (closes.get() != 2 && System.nanoTime() < until) Thread.sleep(10);
    assertEquals(2, closes.get());
  }

  /**
   * Verifies that coalesces pending and rejects running stale result.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void coalescesPendingAndRejectsRunningStaleResult() throws Exception {
    var entered = new CountDownLatch(1);
    var release = new CountDownLatch(1);
    var opens = new AtomicInteger();
    var closes = new AtomicInteger();
    try (var session = new LatestSession<Resource>()) {
      LatestSession.Factory<Resource> factory =
          () -> {
            opens.incrementAndGet();
            return new Resource(closes);
          };
      var first =
          session
              .submit(
                  "a",
                  factory,
                  r -> {
                    entered.countDown();
                    release.await();
                    return 1;
                  })
              .toCompletableFuture();
      assertTrue(entered.await(5, TimeUnit.SECONDS));
      var second =
          session.submit("a", factory, r -> fail("Obsolete work ran")).toCompletableFuture();
      var third = session.submit("a", factory, r -> 3).toCompletableFuture();
      release.countDown();
      assertThrows(CancellationException.class, first::join);
      assertThrows(CancellationException.class, second::join);
      assertEquals(3, third.get(5, TimeUnit.SECONDS));
      assertEquals(1, opens.get());
    } finally {
      release.countDown();
    }
  }
}
