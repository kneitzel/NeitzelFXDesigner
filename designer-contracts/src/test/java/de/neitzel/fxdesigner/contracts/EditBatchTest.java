package de.neitzel.fxdesigner.contracts;

import static org.junit.jupiter.api.Assertions.*;

import java.net.URI;
import java.util.*;
import org.junit.jupiter.api.Test;

class EditBatchTest {
  private DocumentSnapshot draft(long r, boolean writable) {
    return new DocumentSnapshot(URI.create("file:/sample.fxml"), r, "abcdef", writable, false);
  }

  @Test
  void multipleRangesUseOriginalOffsets() {
    var b =
        new EditBatch(
            4,
            "Rename",
            List.of(new EditBatch.Replacement(1, 2, "LONG"), new EditBatch.Replacement(4, 6, "!")));
    assertEquals("aLONGcd!", b.applyTo(draft(4, true)));
  }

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
