package de.neitzel.fxdesigner.kit;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class GridDockDocumentTest {
  @Test
  void updatingOneGroupLabelRetainsReferencesCommentsAndNestedEntries() throws Exception {
    String source =
        """
        <?import de.neitzel.fx.view.*?>
        <DataGrid><DataGridColumn id="folder" header="Folder"><groupLabels other="%localized" Post='old'>
        <!-- keep --><custom><Unknown/></custom></groupLabels></DataGridColumn></DataGrid>
        """;
    var doc = new GridDockDocument(source);
    var col = doc.branches(doc.roots().getFirst()).getFirst();
    assertEquals(
        source.replace("Post='old'", "Post='Post &amp; Briefe'"),
        doc.xml.source.apply(doc.groupLabel(col, "Post", "Post & Briefe", false)));
    assertThrows(
        IllegalArgumentException.class, () -> doc.groupLabel(col, "other", "changed", false));
    assertThrows(IllegalArgumentException.class, () -> doc.groupLabel(col, "custom", "", true));
    assertThrows(IllegalArgumentException.class, () -> doc.set(col, "fixedPosition", "2"));
  }

  @Test
  void implicitRowAttributeAndGroupingSurviveRename() throws Exception {
    var source =
        """
        <?import de.neitzel.fx.view.DataGrid?>
        <?import de.neitzel.fx.view.DataGridColumn?>
        <DataGrid groupBy="name"><columns>
          <DataGridColumn id="name" header="Name"/>
          <DataGridColumn id="age"/>
        </columns></DataGrid>
        """;
    var doc = new GridDockDocument(source);
    var grid = doc.roots().getFirst();
    var col = doc.branches(grid).getFirst();
    assertThrows(IllegalArgumentException.class, () -> doc.removeColumn(col));
    assertThrows(IllegalArgumentException.class, () -> doc.set(col, "id", "age"));
    var renamed = doc.xml.source.apply(doc.set(col, "id", "title"));
    assertTrue(renamed.contains("groupBy=\"title\""));
    assertTrue(renamed.contains("attribute=\"name\""));
    var removed = doc.xml.source.apply(doc.removeColumn(doc.branches(grid).getLast()));
    assertEquals(source.replace("  <DataGridColumn id=\"age\"/>\n", ""), removed);
  }

  @Test
  void rootDockProjectionAndAmbiguousImportPreserveOriginal() throws Exception {
    String source =
        """
        <?import de.neitzel.fx.docking.*?>
        <DockPane><initialLayout><DockLayout><center><DockGroupDefinition destinationId='main'/></center></DockLayout></initialLayout></DockPane>
        """;
    var projection = new FxmlProjection(source);
    assertEquals(source, projection.restore(projection.project()));
    String conflict = source.replace("<DockPane>", "<?import my.docks.*?>\n<DockPane>");
    var ex = assertThrows(java.io.IOException.class, () -> new FxmlProjection(conflict).project());
    assertTrue(ex.getMessage().contains("<DockPane> at line 3, column 1"), ex::getMessage);
  }
}
