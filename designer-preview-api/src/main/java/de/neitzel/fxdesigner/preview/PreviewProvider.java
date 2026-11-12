package de.neitzel.fxdesigner.preview;

/** Created only after example selection, in a fresh target JVM on its FX application thread. */
public interface PreviewProvider<M, C> {
  Class<M> modelType();

  /**
   * Must create a fresh Model graph and context/services; clean partial allocations if this throws.
   */
  PreviewSession<M, C> open(String exampleId) throws Exception;
}
