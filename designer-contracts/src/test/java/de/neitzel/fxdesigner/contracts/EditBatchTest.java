package de.neitzel.fxdesigner.contracts;

import static org.junit.jupiter.api.Assertions.*;

import java.net.URI;
import java.util.*;
import org.junit.jupiter.api.Test;

/** Verifies edit batch behavior. */
class EditBatchTest {

  /** Creates the EditBatchTest fixture. */
  EditBatchTest() {}

  /**
   * Constructs the original document revision to which the test's ranges refer.
   *
   * @param r instance of {@code long} used for draft
   * @param writable whether a value can be written through the declared property
   * @return in-memory source before saving
   */
  private DocumentSnapshot draft(long r, boolean writable) {
    return new DocumentSnapshot(URI.create("file:/sample.fxml"), r, "abcdef", writable, false);
  }

  /** Verifies that multiple ranges use original offsets. */
  @Test
  void multipleRangesUseOriginalOffsets() {
    var b =
        new EditBatch(
            4,
            "Rename",
            List.of(new EditBatch.Replacement(1, 2, "LONG"), new EditBatch.Replacement(4, 6, "!")));
    assertEquals("aLONGcd!", b.applyTo(draft(4, true)));
  }

  /** Verifies that edit batch rejects stale read only and overlapping transactions. */
  @Test
  void rejectsStaleReadOnlyAndOverlappingTransactions() {
    var b = new EditBatch(3, "Change", List.of(new EditBatch.Replacement(0, 2, "x")));
    assertThrows(ConcurrentModificationException.class, () -> b.applyTo(draft(4, true)));
    assertThrows(IllegalStateException.class, () -> b.applyTo(draft(3, false)));
    var overlap =
        new EditBatch(
            3,
            "Bad",
            List.of(new EditBatch.Replacement(1, 4, ""), new EditBatch.Replacement(3, 5, "")));
    assertThrows(IllegalArgumentException.class, () -> overlap.applyTo(draft(3, true)));
    assertEquals("abcdef", draft(3, true).text());
  }
}
