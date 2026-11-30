package de.neitzel.fxdesigner.kit;

import static org.junit.jupiter.api.Assertions.*;

import de.neitzel.fxdesigner.contracts.*;
import java.net.URI;
import java.util.*;
import org.junit.jupiter.api.Test;

/** Verifies table document behavior. */
class TableDocumentTest {

  /** Creates the TableDocumentTest fixture. */
  TableDocumentTest() {}

  /** Start used by table document test. */
  private static final String START =
      "<?neitzel-model app.Person?>\r\n"
          + "<?import de.neitzel.fx.view.*?><?import javafx.scene.layout.VBox?><VBox"
          + " xmlns:f='http://javafx.com/fxml/1'><!-- keep --><Table f:id='t' collection = 'visits'"
          + " row='app.Row' custom='keep'><columns><!-- before --><Column header = 'Street'"
          + " attribute='street' width='80' custom='keep'/><!-- between --><Column header='Number'"
          + " attribute='number'/></columns></Table><Label text='untouched'/></VBox>";

  /**
   * Applies the requested change to the current source revision.
   *
   * @param text text to read or replace
   * @param edits ordered source replacements for one host undo command
   * @return callback that commits an accepted change
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private String apply(String text, List<EditBatch.Replacement> edits) throws Exception {
    var result =
        new EditBatch(1, "Table edit", edits)
            .applyTo(new DocumentSnapshot(URI.create("file:///view.fxml"), 1, text, true, false));
    new TableDocument(result);
    return result;
  }

  /**
   * Verifies that table document edits only changed ranges and removes optional width.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void editsOnlyChangedRangesAndRemovesOptionalWidth() throws Exception {
    var d = new TableDocument(START);
    int t = d.tables.getFirst().index();
    int c = d.columns(t).getFirst().index();
    assertEquals(
        START.replace("collection = 'visits'", "collection = 'other'"),
        apply(START, d.configure(t, "other", "app.Row")));
    assertTrue(d.configure(t, "visits", "app.Row").isEmpty());
    var changed = apply(START, d.writeColumn(t, c, "street", "A'&<", ""));
    assertEquals(
        START.replace("header = 'Street'", "header = 'A&apos;&amp;&lt;'").replace("width='80'", ""),
        changed);
  }

  /**
   * Verifies that table document reorders exact elements without moving comments or row source.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void reordersExactElementsWithoutMovingCommentsOrRowSource() throws Exception {
    var d = new TableDocument(START);
    int t = d.tables.getFirst().index();
    int c = d.columns(t).getFirst().index();
    String moved = apply(START, d.moveColumn(t, c, 1));
    assertTrue(
        moved.contains(
            "<!-- before --><Column header='Number' attribute='number'/><!-- between --><Column"
                + " header = 'Street' attribute='street' width='80' custom='keep'/>"));
    var next = new TableDocument(moved);
    assertEquals(START, apply(moved, next.moveColumn(t, next.columns(t).getFirst().index(), 1)));
    assertTrue(d.moveColumn(t, c, -1).isEmpty());
  }

  /**
   * Verifies that table document creates and removes tables and columns in supported containers.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void createsAndRemovesTablesAndColumnsInSupportedContainers() throws Exception {
    for (String root :
        List.of(
            "<VBox/>",
            "<VBox><children/></VBox>",
            "<VBox><children><!--keep--></children></VBox>")) {
      var d = new TableDocument(root);
      String created = apply(root, d.create("visits", "app.Row"));
      var n = new TableDocument(created);
      int t = n.tables.getFirst().index();
      String withColumn = apply(created, n.writeColumn(t, null, "street", "Street", "120"));
      var c = new TableDocument(withColumn);
      assertTrue(c.errors().isEmpty());
      assertTrue(apply(withColumn, c.removeTable(t)).contains("VBox"));
      String removed = apply(withColumn, c.removeColumn(t, c.columns(t).getFirst().index()));
      assertTrue(
          new TableDocument(removed).errors().stream().anyMatch(e -> e.contains("at least one")));
    }
  }

  /**
   * Verifies that removing table also removes its target bindings.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void removingTableAlsoRemovesItsTargetBindings() throws Exception {
    String declaration = "<DirectBinding control='t' property='visible' path='enabled'/>";
    String text =
        START.replace(
            "<!-- keep -->",
            "<f:define><BindingList><!-- binding -->"
                + declaration
                + "</BindingList></f:define><!-- keep -->");
    var d = new TableDocument(text);
    String result = apply(text, d.removeTable(d.tables.getFirst().index()));
    assertFalse(result.contains(declaration));
    assertTrue(result.contains("<!-- binding -->"));
    assertTrue(result.contains("<Label text='untouched'/>"));
  }

  /**
   * Verifies that table document preserves nested declarations and rejects ambiguous containers.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void preservesNestedDeclarationsAndRejectsAmbiguousContainers() throws Exception {
    String text =
        START.replace("width='80' custom='keep'/>", "width='80'><header>Nested</header></Column>");
    var d = new TableDocument(text);
    int t = d.tables.getFirst().index();
    assertFalse(d.columns(t).getFirst().editable());
    assertThrows(
        IllegalArgumentException.class,
        () -> d.writeColumn(t, d.columns(t).getFirst().index(), "street", "X", ""));
    var mixed =
        new TableDocument(
            START.replace("<columns>", "<Column header='Other' attribute='other'/><columns>"));
    assertThrows(
        IllegalArgumentException.class, () -> mixed.columns(mixed.tables.getFirst().index()));
    var root = new TableDocument("<de.neitzel.fx.view.Table collection='visits' row='app.Row'/>");
    assertThrows(IllegalArgumentException.class, () -> root.removeTable(0));
    assertThrows(
        IllegalArgumentException.class,
        () -> new TableDocument("<Label/>").create("visits", "app.Row"));
  }

  /**
   * Verifies that diagnoses invalid declarations without preventing edits.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void diagnosesInvalidDeclarationsWithoutPreventingEdits() throws Exception {
    for (String width : List.of("0", "-2", "NaN", "Infinity", "oops")) {
      var d = new TableDocument(START);
      int t = d.tables.getFirst().index();
      var changed =
          new TableDocument(
              apply(START, d.writeColumn(t, d.columns(t).getFirst().index(), "number", "", width)));
      assertTrue(changed.errors().stream().anyMatch(e -> e.contains("Duplicate")));
      assertTrue(changed.errors().stream().anyMatch(e -> e.contains("positive and finite")));
      assertTrue(changed.errors().stream().anyMatch(e -> e.contains("header")));
    }
    var invalid =
        new TableDocument(START.replace("collection = 'visits'", "collection='invalid path'"));
    assertFalse(invalid.errors().isEmpty());
  }

  /**
   * Verifies that table document ignores unrelated imported names.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void ignoresUnrelatedImportedNames() throws Exception {
    assertTrue(new TableDocument("<?import app.Table?><VBox><Table/></VBox>").tables.isEmpty());
  }
}
