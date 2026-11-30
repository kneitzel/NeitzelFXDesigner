package de.neitzel.fxdesigner.kit;

import static org.junit.jupiter.api.Assertions.*;

import de.neitzel.fxdesigner.contracts.*;
import de.neitzel.fxdesigner.host.HostServices.*;
import de.neitzel.fxdesigner.protocol.BindingMetadata.Problem;
import java.net.URI;
import java.util.*;
import org.junit.jupiter.api.Test;

/** Verifies diagnostic actions behavior. */
class DiagnosticActionsTest {

  /** Creates the DiagnosticActionsTest fixture. */
  DiagnosticActionsTest() {}

  /** XML used by diagnostic actions test. */
  private static final String XML =
      "<?neitzel-model app.Person?>\r\n"
          + "<?import de.neitzel.fx.view.*?><VBox"
          + " xmlns:fx='http://javafx.com/fxml/1'><fx:define><BindingList><!-- before"
          + " --><DirectBinding control='name' property='text' path='name' direction = 'bad'"
          + " extra='keep'/><!-- after --></BindingList></fx:define><Label fx:id='name'"
          + " text='bad'/></VBox>";

  /**
   * Creates the immutable revision used for the test.
   *
   * @param text text to read or replace
   * @param writable whether a value can be written through the declared property
   * @return captured state used by this operation
   */
  private DocumentSnapshot snapshot(String text, boolean writable) {
    return new DocumentSnapshot(URI.create("file:/View.fxml"), 7, text, writable, true);
  }

  /**
   * Obtains the binding direction used by the test.
   *
   * @param d instance of {@code DocumentSnapshot} used for direction
   * @return direction in which the binding propagates values
   */
  private Diagnostic direction(DocumentSnapshot d) {
    return FxmlDiagnostics.local(d).stream()
        .filter(p -> p.message().startsWith("Invalid or missing direction:"))
        .findFirst()
        .orElseThrow();
  }

  /**
   * Applies the fixture's lexical source replacements.
   *
   * @param d instance of {@code DocumentSnapshot} used for apply
   * @param fix quick fix
   * @return callback that commits an accepted change
   */
  private String apply(DocumentSnapshot d, QuickFix fix) {
    return new EditBatch(d.revision(), fix.label(), fix.edits()).applyTo(d);
  }

  /** Verifies that direction choices are explicit and change only the attribute value. */
  @Test
  void directionChoicesAreExplicitAndChangeOnlyTheAttributeValue() {
    var d = snapshot(XML, true);
    var problem = direction(d);
    assertEquals(
        "bad",
        XML.substring(problem.range().orElseThrow().start(), problem.range().orElseThrow().end()));
    assertEquals(3, problem.fixes().size());
    for (var fix : problem.fixes()) {
      String value = fix.label().substring(fix.label().lastIndexOf(' ') + 1);
      assertEquals(XML.replace("direction = 'bad'", "direction = '" + value + "'"), apply(d, fix));
    }
  }

  /** Verifies that missing and empty direction keep source and highlight an actual range. */
  @Test
  void missingAndEmptyDirectionKeepSourceAndHighlightAnActualRange() {
    for (String text :
        List.of(XML.replace(" direction = 'bad'", ""), XML.replace("'bad' extra", "'' extra"))) {
      var d = snapshot(text, true);
      var p = direction(d);
      assertTrue(p.range().orElseThrow().end() > p.range().orElseThrow().start());
      String fixed = apply(d, p.fixes().getFirst());
      assertTrue(fixed.contains("<!-- before -->"));
      assertTrue(fixed.contains("extra='keep'"));
      assertFalse(
          FxmlDiagnostics.local(snapshot(fixed, true)).stream()
              .anyMatch(x -> x.message().startsWith("Invalid or missing direction:")));
    }
  }

  /** Verifies that duplicate removal preserves first declaration and surrounding comments. */
  @Test
  void duplicateRemovalPreservesFirstDeclarationAndSurroundingComments() {
    String declaration = "<ComputedBinding control='name' property='text' method='#name'/>";
    String text =
        XML.replace("'bad' extra", "'view' extra")
            .replace("<!-- after -->", "<!-- after -->" + declaration + "<!-- end -->");
    var d = snapshot(text, true);
    var p =
        FxmlDiagnostics.local(d).stream()
            .filter(x -> x.message().startsWith("Duplicate binding target:"))
            .findFirst()
            .orElseThrow();
    assertEquals(text.replace(declaration, ""), apply(d, p.fixes().getFirst()));
  }

  /** Verifies that target fixes require known simple declarations and never remove controls. */
  @Test
  void targetFixesRequireKnownSimpleDeclarationsAndNeverRemoveControls() {
    var p = new Problem("name", "text", "ERROR", "unknown path");
    var d = snapshot(XML, true);
    assertEquals(1, FxmlDiagnostics.target(d, List.of(p)).getFirst().fixes().size());
    for (String text :
        List.of(
            XML.replace("extra='keep'", "fx:id='binding'"),
            XML.replace(
                "extra='keep'/>", "extra='keep'><converter>app.C</converter></DirectBinding>"),
            XML.replace("DirectBinding", "app.UnknownBinding")))
      assertTrue(
          FxmlDiagnostics.target(snapshot(text, true), List.of(p)).getFirst().fixes().isEmpty());
    assertTrue(
        FxmlDiagnostics.target(d, List.of(new Problem("name", "text", "WARNING", "unverified")))
            .getFirst()
            .fixes()
            .isEmpty());
  }

  /** Verifies that read only and stale source cannot apply fixes. */
  @Test
  void readOnlyAndStaleSourceCannotApplyFixes() {
    assertTrue(direction(snapshot(XML, false)).fixes().isEmpty());
    var d = snapshot(XML, true);
    var fix = direction(d).fixes().getFirst();
    var edit = new EditBatch(d.revision(), fix.label(), fix.edits());
    assertThrows(
        ConcurrentModificationException.class,
        () -> edit.applyTo(new DocumentSnapshot(d.document(), 8, XML, true, true)));
    assertThrows(IllegalStateException.class, () -> edit.applyTo(snapshot(XML, false)));
  }
}
