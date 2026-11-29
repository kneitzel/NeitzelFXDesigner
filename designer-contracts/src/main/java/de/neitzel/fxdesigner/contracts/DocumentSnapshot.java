package de.neitzel.fxdesigner.contracts;

import java.net.URI;
import java.util.Objects;

/**
 * Immutable host-owned draft; revision ordering is independent of native undo stamps.
 *
 * @param document source document involved in the operation
 * @param revision document revision against which the operation is applied
 * @param text text to read or replace
 * @param writable whether a value can be written through the declared property
 * @param dirty whether dirty applies
 */
public record DocumentSnapshot(
    URI document, long revision, String text, boolean writable, boolean dirty) {
  /**
   * Creates document snapshot from document, revision and text.
   *
   * @param document source document involved in the operation
   * @param revision document revision against which the operation is applied
   * @param text text to read or replace
   * @param writable whether a value can be written through the declared property
   * @param dirty whether dirty applies
   */
  public DocumentSnapshot {
    Objects.requireNonNull(document);
    Objects.requireNonNull(text);
    if (revision < 0) throw new IllegalArgumentException("Negative revision");
  }
}
