package de.neitzel.fxdesigner.preview;

/**
 * Created only after example selection, in a fresh target JVM on its FX application thread.
 *
 * @param <M> type represented by {@code M}
 * @param <C> type represented by {@code C}
 */
public interface PreviewProvider<M, C> {
  /**
   * Identifies the model type accepted by this preview contract.
   *
   * @return declared model type
   */
  Class<M> modelType();

  /**
   * Must create a fresh Model graph and context/services; clean partial allocations if this throws.
   * @param exampleId example ID
   * @return opened preview session
   * @throws Exception if open cannot complete
   */
  PreviewSession<M, C> open(String exampleId) throws Exception;
}
