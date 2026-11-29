package de.neitzel.fxdesigner.preview;

import java.util.concurrent.*;

/**
 * Owned example state. Return ViewDependencies on FX runtimes with the DI adapter API.
 * An ApplicationContext is supported on runtimes that provide the legacy loaders.
 * @param <M> type represented by {@code M}
 * @param <C> type represented by {@code C}
 */
public interface PreviewSession<M, C> extends AutoCloseable {
  /**
   * Provides the model instance displayed in this preview session.
   *
   * @return application model exposed to the view
   */
  M model();

  /**
   * Provides the application context used when loading the preview.
   *
   * @return designer configuration context
   */
  C context();

  /**
   * Called after View loading/CSS/layout, on FX. Never block FX; complete asynchronously if needed.
   * @return stage completed when the host operation finishes
   */
  default CompletionStage<Void> ready() {
    return CompletableFuture.completedFuture(null);
  }

  /**
   * Release owned services/timers/listeners. Called once on FX, including load/readiness failure.
   * @throws Exception if the provider cannot release resources owned by the preview session
   */
  @Override
  void close() throws Exception;
}
