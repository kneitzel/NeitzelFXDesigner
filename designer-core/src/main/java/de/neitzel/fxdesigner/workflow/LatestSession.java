package de.neitzel.fxdesigner.workflow;

import java.util.concurrent.*;

/** One retained resource, one running operation and one replaceable pending operation. */
public final class LatestSession<R extends AutoCloseable> implements AutoCloseable {
  public interface Factory<R> {
    R open() throws Exception;
  }

  public interface Work<R, T> {
    T run(R resource) throws Exception;
  }

  private record Job<R, T>(
      Object key,
      Factory<R> factory,
      Work<R, T> work,
      CompletableFuture<T> result,
      long revision) {}

  private final java.util.function.Predicate<R> healthy;

  public LatestSession() {
    this(value -> true);
  }

  public LatestSession(java.util.function.Predicate<R> healthy) {
    this.healthy = healthy;
  }

  private Job<R, ?> pending;
  private R resource;
  private Object resourceKey;
  private long revision;
  private boolean draining, closed;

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

  private void disposeResource() {
    R old;
    synchronized (this) {
      old = resource;
      resource = null;
      resourceKey = null;
    }
    closeResource(old);
  }

  private static void closeResource(AutoCloseable value) {
    if (value != null)
      try {
        value.close();
      } catch (Exception ignored) {
      }
  }

  private static void closeAsync(AutoCloseable value) {
    if (value != null) Thread.ofVirtual().start(() -> closeResource(value));
  }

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

  public void close() {
    synchronized (this) {
      closed = true;
    }
    cancel();
  }
}
