package de.neitzel.fxdesigner.preview;

import java.util.Objects;

/** Non-executing example metadata. Factory/session signatures await real target fixtures. */
public record ExampleDescriptor(String id, String label, String modelType) {
  public ExampleDescriptor {
    if (id == null || id.isBlank()) throw new IllegalArgumentException("Missing example ID");
    Objects.requireNonNull(label);
    Objects.requireNonNull(modelType);
  }
}
