package de.neitzel.fxdesigner.kit;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** Verifies grid dock document behavior. */
class GridDockDocumentTest {

  /** Creates the GridDockDocumentTest fixture. */
  GridDockDocumentTest() {}

  /**
   * Verifies that column bounds include defaults resets and known parts of dynamic widths.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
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

  /**
   * Verifies that dock minima allow zero without changing grid column rules.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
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

  /**
   * Verifies that updating one group label retains references comments and nested entries.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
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

  /**
   * Verifies that path labels round trip without changing neighbouring map entries.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void pathLabelsRoundTripWithoutChangingNeighbouringMapEntries() throws Exception {
    String source =
        """
        <?import de.neitzel.fx.view.*?>
        <DataGridColumn><groupLabels Post='Alt' another="%reference"/><!-- keep --></DataGridColumn>
        """;
    for (String key : java.util.List.of("/", "Post/Eingang West", "Ohne Endung", "$path & more")) {
      var doc = new GridDockDocument(source);
      String edited =
          doc.xml.source.apply(doc.groupLabel(doc.xml.elements.getFirst(), key, "%T & T", false));
      var changed = new GridDockDocument(edited);
      var col = changed.xml.elements.getFirst();
      assertEquals("%T & T", changed.groupLabels(col).get(key));
      assertTrue(edited.contains("<groupLabels Post='Alt' another=\"%reference\"/><!-- keep -->"));
      String removed = changed.xml.source.apply(changed.groupLabel(col, key, "", true));
      var restored = new GridDockDocument(removed);
      assertEquals(
          java.util.Map.of("Post", "Alt"), restored.groupLabels(restored.xml.elements.getFirst()));
      assertTrue(removed.contains("<groupLabels Post='Alt' another=\"%reference\"/><!-- keep -->"));
    }
  }

  /**
   * Verifies that deleting a pair preserves siblings and references.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void deletingAPairPreservesSiblingsAndReferences() throws Exception {
    String source =
        """
        <?import de.neitzel.fx.view.*?>
        <DataGridColumn><DataGridColumn.groupLabel><!-- keep -->
        <javafx.util.Pair key="/" value="Archiv"/><javafx.util.Pair key="Post/Eingang" value="%title"/>
        </DataGridColumn.groupLabel></DataGridColumn>
        """;
    var doc = new GridDockDocument(source);
    var col = doc.xml.elements.getFirst();
    assertEquals(
        source.replace("<javafx.util.Pair key=\"/\" value=\"Archiv\"/>", ""),
        doc.xml.source.apply(doc.groupLabel(col, "/", "", true)));
    assertThrows(
        IllegalArgumentException.class, () -> doc.groupLabel(col, "Post/Eingang", "", true));
  }

  /**
   * Verifies that implicit row attribute and grouping survive rename.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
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

  /**
   * Verifies that root dock projection and ambiguous import preserve original.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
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
