package de.neitzel.fxdesigner.nativefixture;

import de.neitzel.core.io.StringEncoder;
import de.neitzel.fxdesigner.contracts.DocumentSnapshot;
import de.neitzel.fxdesigner.contracts.EditBatch;
import java.net.URI;
import java.util.List;

/** Entry point for the packaged document-edit fixture. */
public final class DesignerConsumer {
  /** Keeps the entry point class non-instantiable. */
  private DesignerConsumer() {}

  /**
   * Prints the draft after replacing its label text with the supplied value.
   *
   * @param args one label containing letters and spaces, optionally using numeric character references
   * @throws IllegalArgumentException if the invocation lacks exactly one label, or the label is
   *     empty, contains other characters, or has malformed numeric character references
   */
  public static void main(String[] args) {
    if (args.length != 1) {
      throw new IllegalArgumentException("Expected one encoded label value");
    }
    String replacementText = StringEncoder.decodeData(args[0]);
    boolean onlyLettersAndSpaces = replacementText.codePoints()
        .allMatch(character -> character == ' ' || Character.isLetter(character));
    if (replacementText.isBlank() || !onlyLettersAndSpaces) {
      throw new IllegalArgumentException("Use a nonempty label containing only letters and spaces");
    }

    String originalLabel = "Draft";
    String source = "<Label text=\"" + originalLabel + "\"/>";
    var draft = new DocumentSnapshot(URI.create("file:/Fixture.fxml"), 1, source, true, false);
    int start = source.indexOf(originalLabel);
    var replacement =
        new EditBatch.Replacement(start, start + originalLabel.length(), replacementText);
    var edit = new EditBatch(draft.revision(), "Change label text", List.of(replacement));
    System.out.println(edit.applyTo(draft));
  }
}
