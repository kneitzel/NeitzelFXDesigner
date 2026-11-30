package de.neitzel.fxdesigner.kit;

import static org.junit.jupiter.api.Assertions.*;

import de.neitzel.fxdesigner.contracts.*;
import java.net.URI;
import java.util.*;
import org.junit.jupiter.api.Test;

/** Verifies reference document behavior. */
class ReferenceDocumentTest {

  /** Creates the ReferenceDocumentTest fixture. */
  ReferenceDocumentTest() {}

  /** XML used by reference document test. */
  private static final String XML =
      "<?neitzel-model app.Person?>\r\n"
          + "<?import javafx.scene.layout.VBox?><?import javafx.scene.control.Label?><?import"
          + " de.neitzel.fx.view.*?><VBox xmlns:f='http://javafx.com/fxml/1'"
          + " f:id='root'><f:define><BindingList><elements><!-- before --><DirectBinding control ="
          + " 'child' property='text' path='child' direction='view' extra='keep'/><ComputedBinding"
          + " control='box' property='visible' method='#visible'/><Repeat pane='box'"
          + " component='app.Row' collection='items'/><DirectBinding property='text' path='name'"
          + " direction='view'><control>child</control></DirectBinding><!-- after"
          + " --></elements></BindingList></f:define><!-- outside --><VBox f:id='box'><Label"
          + " f:id='child' text='literal child'/></VBox><Label f:id='other'"
          + " labelFor='$child'/></VBox>";

  /**
   * Finds the declaration's index in the parsed fixture.
   *
   * @param d instance of {@code ReferenceDocument} used for index
   * @param id identifier used to locate the requested entry
   * @return zero-based index of the matched item
   */
  private int index(ReferenceDocument d, String id) {
    return d.entries.stream().filter(e -> e.id().equals(id)).findFirst().orElseThrow().index();
  }

  /**
   * Applies the fixture's lexical source replacements.
   *
   * @param before state before the source edit
   * @param c instance of {@code ReferenceDocument.Change} used for apply
   * @return callback that commits an accepted change
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private String apply(String before, ReferenceDocument.Change c) throws Exception {
    String result =
        new EditBatch(4, "structure", c.edits())
            .applyTo(new DocumentSnapshot(URI.create("file:/v.fxml"), 4, before, true, false));
    new ReferenceDocument(result);
    return result;
  }

  /**
   * Verifies that reference document renames target references without touching paths methods or literal text.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void renamesTargetReferencesWithoutTouchingPathsMethodsOrLiteralText() throws Exception {
    var d = new ReferenceDocument(XML);
    String result = apply(XML, d.rename(index(d, "child"), "renamed"));
    assertEquals(
        XML.replace("f:id='child'", "f:id='renamed'")
            .replace("control = 'child'", "control = 'renamed'")
            .replace("<control>child</control>", "<control>renamed</control>")
            .replace("labelFor='$child'", "labelFor='$renamed'"),
        result);
    String box = apply(XML, d.rename(index(d, "box"), "group"));
    assertTrue(box.contains("control='group'"));
    assertTrue(box.contains("pane='group'"));
    assertTrue(box.contains("method='#visible'"));
  }

  /**
   * Verifies that nested target rename retains whitespace and comments.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void nestedTargetRenameRetainsWhitespaceAndComments() throws Exception {
    String text =
        XML.replace(
            "<control>child</control>",
            "<control>\r\n<!-- target --> child  <!-- retained -->\r\n</control>");
    var d = new ReferenceDocument(text);
    String result = apply(text, d.rename(index(d, "child"), "newName"));
    assertTrue(
        result.contains("<control>\r\n<!-- target --> newName  <!-- retained -->\r\n</control>"));
  }

  /**
   * Verifies that reference document deletes subtree and only its target bindings leaving other dependencies visible.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void deletesSubtreeAndOnlyItsTargetBindingsLeavingOtherDependenciesVisible() throws Exception {
    var d = new ReferenceDocument(XML);
    String result = apply(XML, d.delete(index(d, "box")));
    assertFalse(result.contains("<DirectBinding"));
    assertFalse(result.contains("<ComputedBinding"));
    assertFalse(result.contains("<Repeat"));
    assertTrue(result.contains("<!-- before --><!-- after -->"));
    assertTrue(result.contains("<!-- outside -->"));
    assertTrue(result.contains("labelFor='$child'"));
    assertEquals(
        List.of("Unresolved FXML reference: child"),
        new ReferenceDocument(result).referenceErrors());
  }

  /**
   * Verifies that reference document copies whole subtree with fresh ids and exact binding payloads.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void copiesWholeSubtreeWithFreshIdsAndExactBindingPayloads() throws Exception {
    var d = new ReferenceDocument(XML);
    var clip = d.copy(index(d, "box"), "one");
    String result = apply(XML, d.paste(clip, index(d, "root"), "one"));
    assertTrue(
        result.contains(
            "<VBox f:id='boxCopy'><Label f:id='childCopy' text='literal child'/></VBox>"));
    assertTrue(
        result.contains(
            "control = 'childCopy' property='text' path='child' direction='view' extra='keep'"));
    assertTrue(result.contains("pane='boxCopy'"));
    assertTrue(result.contains("<control>childCopy</control>"));
    assertTrue(result.contains("control = 'child'"));
    assertTrue(result.contains("<!-- outside -->"));
    var n = new ReferenceDocument(result);
    String twice = apply(result, n.paste(clip, index(n, "root"), "one"));
    assertTrue(twice.contains("f:id='childCopy2'"));
  }

  /**
   * Verifies that reference document copies menu commands with fresh ids and tracks targets for destination validation.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void copiesMenuCommandsWithFreshIdsAndTracksTargetsForDestinationValidation() throws Exception {
    String text =
        "<?import de.neitzel.fx.view.*?><?import javafx.scene.control.*?>"
            + "<Menu xmlns:fx='http://javafx.com/fxml/1' fx:id='file'><fx:define><BindingList>"
            + "<CommandBinding control='open' path='open'/></BindingList></fx:define>"
            + "<items><MenuItem fx:id='open' accelerator='Shortcut+O'/></items></Menu>";
    var menu = new ReferenceDocument(text);
    var clip = menu.copy(index(menu, "open"), "source");
    var copied = menu.paste(clip, index(menu, "file"), "destination");
    assertEquals(Set.of("openCopy"), copied.importedCommandTargets());
    String result = apply(text, copied);
    assertTrue(result.contains("fx:id='openCopy' accelerator='Shortcut+O'"));
    assertTrue(result.contains("control='openCopy' path='open'"));
    var layout = new ReferenceDocument(XML);
    assertThrows(
        IllegalArgumentException.class,
        () -> layout.paste(clip, index(layout, "box"), "destination"));
  }

  /**
   * Verifies that carries namespaces imports and reports destination context differences.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void carriesNamespacesImportsAndReportsDestinationContextDifferences() throws Exception {
    String source =
        XML.replace(
            "<?import de.neitzel.fx.view.*?>",
            "<?import de.neitzel.fx.view.BindingList?><?import"
                + " de.neitzel.fx.view.DirectBinding?><?import"
                + " de.neitzel.fx.view.ComputedBinding?><?import de.neitzel.fx.view.Repeat?>");
    var from = new ReferenceDocument(source);
    String target =
        "<?neitzel-model app.Other?><?import javafx.scene.layout.VBox?><VBox"
            + " xmlns:fx='http://javafx.com/fxml/1' fx:controller='app.OtherController'/>";
    var d = new ReferenceDocument(target);
    var change = d.paste(from.copy(index(from, "box"), "source"), 0, "destination");
    String result = apply(target, change);
    assertTrue(result.contains("<?neitzel-model app.Other?>"));
    assertTrue(result.contains("xmlns:f=\"http://javafx.com/fxml/1\""));
    assertTrue(result.contains("<?import javafx.scene.control.Label?>"));
    assertTrue(change.notes().stream().anyMatch(n -> n.contains("Model declarations differ")));
    assertTrue(change.notes().stream().anyMatch(n -> n.contains("Controllers differ")));
    assertEquals(
        4,
        new BindingDocument(result)
            .elements.stream()
                .filter(e -> e.getTagName().endsWith("Binding") || e.getTagName().equals("Repeat"))
                .count());
  }

  /**
   * Verifies that reference document updates simple FXML expressions and reference nodes and rejects complex ones.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void updatesSimpleFxmlExpressionsAndReferenceNodesAndRejectsComplexOnes() throws Exception {
    String text =
        XML.replace("labelFor='$child'", "labelFor='${child.text}'")
            .replace(
                "</VBox><Label f:id='other'",
                "<f:reference source='child'/></VBox><Label f:id='other'");
    var d = new ReferenceDocument(text);
    String result = apply(text, d.rename(index(d, "child"), "x"));
    assertTrue(result.contains("${x.text}"));
    assertTrue(result.contains("source='x'"));
    var complex =
        new ReferenceDocument(
            XML.replace("labelFor='$child'", "text='${child.text + other.text}'"));
    assertThrows(
        IllegalArgumentException.class, () -> complex.rename(index(complex, "child"), "x"));
  }

  /**
   * Verifies that reference document rejects duplicate ids collisions roots unknown bindings and unsafe paste.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void rejectsDuplicateIdsCollisionsRootsUnknownBindingsAndUnsafePaste() throws Exception {
    var d = new ReferenceDocument(XML);
    assertThrows(IllegalArgumentException.class, () -> d.rename(index(d, "child"), "box"));
    assertThrows(IllegalArgumentException.class, () -> d.rename(index(d, "child"), "bad id"));
    assertThrows(IllegalArgumentException.class, () -> d.delete(0));
    assertThrows(IllegalArgumentException.class, () -> d.copy(0, "one"));
    assertThrows(
        IllegalArgumentException.class,
        () -> new ReferenceDocument(XML.replace("f:id='other'", "f:id='child'")));
    var unknown =
        new ReferenceDocument(
            XML.replace("<!-- before -->", "<app.Unknown control='child'/><!-- before -->"));
    assertThrows(
        IllegalArgumentException.class, () -> unknown.rename(index(unknown, "child"), "x"));
    assertThrows(
        IllegalArgumentException.class,
        () -> d.paste(d.copy(index(d, "box"), "one"), index(d, "other"), "one"));
  }

  /**
   * Verifies that copy remaps internal references and does not retarget external ones.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void copyRemapsInternalReferencesAndDoesNotRetargetExternalOnes() throws Exception {
    String text = XML.replace("text='literal child'", "text='literal child' labelFor='$box'");
    var d = new ReferenceDocument(text);
    String result = apply(text, d.paste(d.copy(index(d, "box"), "one"), 0, "one"));
    assertTrue(result.contains("labelFor='$boxCopy'"));
    assertTrue(result.contains("labelFor='$child'"));
  }

  /**
   * Verifies that assigns ID to anonymous object without writing projection identity.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void assignsIdToAnonymousObjectWithoutWritingProjectionIdentity() throws Exception {
    var d =
        new ReferenceDocument(
            "<javafx.scene.layout.VBox><javafx.scene.control.Label/></javafx.scene.layout.VBox>");
    String result = apply(d.xml.text, d.rename(1, "label"));
    assertTrue(result.contains("fx:id=\"label\""));
    assertFalse(result.contains("__designer_"));
  }
}
