package de.neitzel.fxdesigner.workflow;

import java.util.concurrent.*;
import lombok.RequiredArgsConstructor;

/**
 * One retained resource, one running operation and one replaceable pending operation.
 *
 * @param <R> type of retained resource or result
 */
@RequiredArgsConstructor
public final class LatestSession<R extends AutoCloseable> implements AutoCloseable {
  /**
   * Opens a resource for use by the retained session.
   *
   * @param <R> type of retained resource or result
   */
  public interface Factory<R> {
    /**
     * Opens a resource for a new session key.
     *
     * @return opened result
     * @throws Exception if open cannot complete
     */
    R open() throws Exception;
  }

  /**
   * Operation performed against a retained session resource.
   *
   * @param <R> type of retained resource or result
   * @param <T> type of value produced or consumed
   */
  public interface Work<R, T> {
    /**
     * Executes the queued work with the retained resource.
     *
     * @param resource resource name or location to resolve
     * @return resulting value
     * @throws Exception if run cannot complete
     */
    T run(R resource) throws Exception;
  }

  /**
   * Job for latest session carrying key, factory and work.
   *
   * @param <R> type of retained resource or result
   * @param <T> type of value produced or consumed
   * @param key lookup key
   * @param factory factory used to create the owned resource
   * @param work work
   * @param result result of the preceding operation
   * @param revision document revision against which the operation is applied
   */
  private record Job<R, T>(
      Object key,
      Factory<R> factory,
      Work<R, T> work,
      CompletableFuture<T> result,
      long revision) {}

  /** Healthy used by latest session. */
  private final java.util.function.Predicate<R> healthy;

  /** Creates latest session with the default configuration. */
  public LatestSession() {
    this(value -> true);
  }

  /** Pending used by latest session. */
  private Job<R, ?> pending;
  /** Resource name or location to resolve. */
  private R resource;
  /** Resource key used by latest session. */
  private Object resourceKey;
  /** Document revision against which the operation is applied. */
  private long revision;
  /** Whether draining applies. */
  /** Whether closed applies. */
  private boolean draining, closed;

  /**
   * Enqueues the newest work, replacing a pending request when necessary.
   *
   * @param <T> type of value produced or consumed
   * @param key lookup key
   * @param factory factory used to create the owned resource
   * @param work work
   * @return resulting completion stage
   */
  public <T> CompletionStage<T> submit(Object key, Factory<R> factory, Work<R, T> work) {
    Job<R, ?> obsolete;
    R replaced = null;
    boolean start;
    var result = new CompletableFuture<T>();
    synchronized (this) {
      if (closed)
        return CompletableFuture.failedFuture(new IllegalStateException("Session closed"));
      obsolete = pending;
      if (resource != null && !key.equals(resourceKey)) {
        replaced = resource;
        resource = null;
        resourceKey = null;
      }
      pending = new Job<>(key, factory, work, result, ++revision);
      start = !draining;
      draining = true;
    }
    if (obsolete != null)
      obsolete.result.completeExceptionally(new CancellationException("Superseded"));
    closeAsync(replaced);
    if (start) Thread.ofVirtual().start(this::drain);
    return result;
  }

  /** Executes pending work while the session still owns its retained resource. */
  private void drain() {
    while (true) {
      Job<R, ?> job;
      synchronized (this) {
        job = pending;
        pending = null;
        if (job == null) {
          draining = false;
          return;
        }
      }
      run(job);
    }
  }

  /**
   * Executes the queued work with the retained resource.
   *
   * @param <T> type of value produced or consumed
   * @param job job
   */
  private <T> void run(Job<R, T> job) {
    R current = null;
    try {
      synchronized (this) {
        if (closed || job.revision != revision) throw new CancellationException();
        if (job.key.equals(resourceKey) && resource != null && healthy.test(resource))
          current = resource;
      }
      if (current == null) {
        disposeResource();
        current = job.factory.open();
        boolean obsolete;
        synchronized (this) {
          obsolete = closed || job.revision != revision;
          if (!obsolete) {
            resource = current;
            resourceKey = job.key;
          }
        }
        if (obsolete) {
          closeResource(current);
          throw new CancellationException();
        }
      }
      T value = job.work.run(current);
      synchronized (this) {
        if (closed || job.revision != revision) throw new CancellationException("Superseded");
      }
      // Never execute client continuations under the resource lock.
      job.result.complete(value);
    } catch (Throwable failure) {
      if (!(failure instanceof CancellationException)) disposeResource();
      job.result.completeExceptionally(failure);
    }
  }

  /** Releases the resource associated with the superseded session. */
  private void disposeResource() {
    R old;
    synchronized (this) {
      old = resource;
      resource = null;
      resourceKey = null;
    }
    closeResource(old);
  }

  /**
   * Closes an owned target resource after its work has finished.
   *
   * @param value value supplied to the operation
   */
  private static void closeResource(AutoCloseable value) {
    if (value != null)
      try {
        value.close();
      } catch (Exception ignored) {
      }
  }

  /**
   * Starts asynchronous release of queued work and retained resources.
   *
   * @param value value supplied to the operation
   */
  private static void closeAsync(AutoCloseable value) {
    if (value != null) Thread.ofVirtual().start(() -> closeResource(value));
  }

  /** Cancels retained or queued work and invalidates obsolete completions. */
  public void cancel() {
    R old;
    Job<R, ?> obsolete;
    synchronized (this) {
      revision++;
      obsolete = pending;
      pending = null;
      old = resource;
      resource = null;
      resourceKey = null;
    }
    if (obsolete != null) obsolete.result.completeExceptionally(new CancellationException());
    closeAsync(old);
  }

  /** Releases resources owned by this instance. */
  public void close() {
    synchronized (this) {
      closed = true;
    }
    cancel();
  }
}
