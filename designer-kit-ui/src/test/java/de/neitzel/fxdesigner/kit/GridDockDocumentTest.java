package de.neitzel.fxdesigner.kit;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class GridDockDocumentTest {
  @Test
  void columnBoundsIncludeDefaultsResetsAndKnownPartsOfDynamicWidths() throws Exception {
    var doc =
        new GridDockDocument(
            "<?import de.neitzel.fx.view.*?><DataGridColumn width='230' minimumWidth='200'/>");
    var col = doc.xml.elements.getFirst();
    assertThrows(IllegalArgumentException.class, () -> doc.set(col, "width", ""));
    assertThrows(IllegalArgumentException.class, () -> doc.set(col, "minimumWidth", "300"));
    assertThrows(IllegalArgumentException.class, () -> doc.set(col, "maximumWidth", "100"));
    assertThrows(IllegalArgumentException.class, () -> doc.set(col, "width", "%size"));
    assertDoesNotThrow(() -> doc.set(col, "maximumWidth", "230"));
    assertDoesNotThrow(() -> doc.set(col, "minimumWidth", ""));
    var dynamic =
        new GridDockDocument(
            "<?import de.neitzel.fx.view.*?><DataGridColumn width='%start' maximumWidth='200'/>");
    var bound = dynamic.xml.elements.getFirst();
    assertTrue(
        assertThrows(
                IllegalArgumentException.class, () -> dynamic.set(bound, "minimumWidth", "201"))
            .getMessage()
            .contains("%start (resolved at runtime)"));
    assertEquals(
        dynamic.xml.text.replace("200", "210"),
        dynamic.xml.source.apply(dynamic.set(bound, "maximumWidth", "210")));
    assertThrows(IllegalArgumentException.class, () -> dynamic.set(bound, "width", ""));
  }

  @Test
  void dockMinimaAllowZeroWithoutChangingGridColumnRules() throws Exception {
    var source =
        "<?import de.neitzel.fx.docking.*?><DockGroupDefinition destinationId='messages'/>";
    var doc = new GridDockDocument(source);
    var group = doc.xml.elements.getFirst();
    for (String field : java.util.List.of("minimumWidth", "minimumHeight")) {
      for (String invalid : java.util.List.of("-1", "NaN", "Infinity", "wide"))
        assertThrows(IllegalArgumentException.class, () -> doc.set(group, field, invalid));
      var changed = new GridDockDocument(doc.xml.source.apply(doc.set(group, field, "0")));
      var reset =
          new GridDockDocument(
              changed.xml.source.apply(changed.set(changed.xml.elements.getFirst(), field, "")));
      var result = reset.xml.elements.getFirst();
      assertFalse(result.hasAttribute(field));
      assertEquals("messages", result.getAttribute("destinationId"));
    }
    assertThrows(IllegalArgumentException.class, () -> doc.set(group, "persistent", "yes"));
    assertThrows(IllegalArgumentException.class, () -> doc.set(group, "splitDirections", "RIGHT"));
    var grid = new GridDockDocument("<?import de.neitzel.fx.view.*?><DataGridColumn/>");
    assertThrows(
        IllegalArgumentException.class,
        () -> grid.set(grid.xml.elements.getFirst(), "minimumWidth", "0"));
  }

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
