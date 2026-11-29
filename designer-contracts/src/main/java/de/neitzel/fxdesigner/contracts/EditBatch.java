package de.neitzel.fxdesigner.contracts;

import java.util.*;

/**
 * One named undo transaction. All UTF-16 ranges address the same expected revision.
 *
 * @param expectedRevision draft revision required before applying the change
 * @param name name used for lookup or display
 * @param replacements replacements in declaration order
 */
public record EditBatch(long expectedRevision, String name, List<Replacement> replacements) {
  /**
   * One source range replacement in the coordinate system of the original revision.
   *
   * @param start inclusive UTF-16 source offset
   * @param end exclusive UTF-16 source offset
   * @param text text to read or replace
   */
  public record Replacement(int start, int end, String text) {
    /**
     * Creates replacement from start, end and text.
     *
     * @param start inclusive UTF-16 source offset
     * @param end exclusive UTF-16 source offset
     * @param text text to read or replace
     */
    public Replacement {
      if (start < 0 || end < start) throw new IllegalArgumentException("Invalid range");
      Objects.requireNonNull(text);
    }
  }

  /**
   * Creates edit batch from expected revision, name and replacements.
   *
   * @param expectedRevision draft revision required before applying the change
   * @param name name used for lookup or display
   * @param replacements replacements in declaration order
   */
  public EditBatch {
    if (expectedRevision < 0) throw new IllegalArgumentException("Negative revision");
    if (name == null || name.isBlank()) throw new IllegalArgumentException("Missing command name");
    replacements = List.copyOf(replacements);
  }

  /**
   * Validates every range before computing a result; never partially edits a host draft.
   *
   * @param draft in-memory source before saving
   * @return text produced for edit batch
   */
  public String applyTo(DocumentSnapshot draft) {
    if (!draft.writable()) throw new IllegalStateException("Document is read-only");
    if (draft.revision() != expectedRevision)
      throw new ConcurrentModificationException("Stale document revision");
    var ordered = new ArrayList<>(replacements);
    ordered.sort(Comparator.comparingInt(Replacement::start));
    int previousEnd = -1;
    for (var r : ordered) {
      if (r.end() > draft.text().length() || r.start() < previousEnd)
        throw new IllegalArgumentException("Overlapping/out-of-bounds edits");
      previousEnd = r.end();
    }
    var result = new StringBuilder(draft.text());
    for (int i = ordered.size() - 1; i >= 0; i--) {
      var r = ordered.get(i);
      result.replace(r.start(), r.end(), r.text());
    }
    return result.toString();
  }
}
