package de.neitzel.fxdesigner.contracts;

import java.net.URI;
import java.util.Objects;

/** Immutable host-owned draft; revision ordering is independent of native undo stamps. */
public record DocumentSnapshot(
    URI document, long revision, String text, boolean writable, boolean dirty) {
  public DocumentSnapshot {
    Objects.requireNonNull(document);
    Objects.requireNonNull(text);
    if (revision < 0) throw new IllegalArgumentException("Negative revision");
  }
}
