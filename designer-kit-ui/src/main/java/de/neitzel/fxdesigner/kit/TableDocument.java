package de.neitzel.fxdesigner.kit;

import de.neitzel.fxdesigner.contracts.EditBatch.Replacement;
import java.util.*;
import org.w3c.dom.*;

/** Table/Column intents over the authoritative XML, never over Kit's projection. */
final class TableDocument {
  /**
   * Table for table document carrying index, ID and collection.
   *
   * @param index zero-based position in the selection
   * @param id identifier used to locate the requested entry
   * @param collection collection bound to the repeated content
   * @param row row to inspect or edit
   * @param editable whether the source permits edits
   */
  record Table(int index, String id, String collection, String row, boolean editable) {
    /**
     * Formats this entry for display by the host.
     *
     * @return formatted text
     */
    public String toString() {
      return (id.isEmpty() ? "Table #" + index : id) + " ← " + collection;
    }
  }

  /**
   * Column for table document carrying index, attribute and header.
   *
   * @param index zero-based position in the selection
   * @param attribute model attribute or XML attribute addressed by the operation
   * @param header text shown above the column
   * @param width declared width value as written in FXML
   * @param editable whether the source permits edits
   */
  record Column(int index, String attribute, String header, String width, boolean editable) {
    /**
     * Formats this entry for display by the host.
     *
     * @return formatted text
     */
    public String toString() {
      return header + " (" + attribute + ")";
    }
  }

  /** FXML source to inspect or edit. */
  final BindingDocument xml;
  /** Tables retained for table document. */
  final List<Table> tables = new ArrayList<>();

  /**
   * Creates table document from text.
   *
   * @param text text to read or replace
   * @throws Exception if the supplied state cannot be initialized
   */
  TableDocument(String text) throws Exception {
    xml = new BindingDocument(text);
    for (int i = 0; i < xml.elements.size(); i++) {
      var e = xml.elements.get(i);
      if (xml.named(e, "Table"))
        tables.add(
            new Table(
                i,
                e.getAttributeNS(BindingDocument.FX, "id"),
                e.getAttribute("collection"),
                e.getAttribute("row"),
                !property(e, "collection") && !property(e, "row")));
    }
  }

  /**
   * Finds the named table property element.
   *
   * @param e XML element whose declaration is being inspected
   * @param name name used for lookup or display
   * @return whether the property condition holds
   */
  private boolean property(Element e, String name) {
    return children(e).stream().anyMatch(c -> c.getTagName().equals(name));
  }

  /**
   * Collects direct child elements without rewriting their XML.
   *
   * @param e XML element whose declaration is being inspected
   * @return direct child elements without rewriting their XML
   */
  private static List<Element> children(Element e) {
    var result = new ArrayList<Element>();
    for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling())
      if (n instanceof Element c) result.add(c);
    return result;
  }

  /**
   * Resolves the table at the selected source index.
   *
   * @param index zero-based position in the selection
   * @return table declaration currently selected
   */
  private Element table(int index) {
    if (tables.stream().noneMatch(t -> t.index() == index))
      throw new IllegalArgumentException("Select a Table again");
    return xml.elements.get(index);
  }

  /**
   * Locates the XML property containing the table columns.
   *
   * @param index zero-based position in the selection
   * @return the XML property containing the table columns
   */
  private Element columnsContainer(int index) {
    var e = table(index);
    var wrappers = children(e).stream().filter(c -> c.getTagName().equals("columns")).toList();
    if (wrappers.size() > 1
        || !wrappers.isEmpty() && children(e).stream().anyMatch(c -> xml.named(c, "Column")))
      throw new IllegalArgumentException("Mixed Column containers; edit in Source");
    return wrappers.isEmpty() ? e : wrappers.getFirst();
  }

  /**
   * Lists the table's column declarations in source order.
   *
   * @param index zero-based position in the selection
   * @return ordered column declarations
   */
  List<Column> columns(int index) {
    return children(columnsContainer(index)).stream()
        .filter(e -> xml.named(e, "Column"))
        .map(
            e ->
                new Column(
                    xml.elements.indexOf(e),
                    e.getAttribute("attribute"),
                    e.getAttribute("header"),
                    e.getAttribute("width"),
                    children(e).isEmpty()))
        .toList();
  }

  /**
   * Computes source edits for the selected table settings.
   *
   * @param index zero-based position in the selection
   * @param collection collection bound to the repeated content
   * @param row row to inspect or edit
   * @return source edits for the selected table settings
   */
  List<Replacement> configure(int index, String collection, String row) {
    if (!tables.stream().filter(t -> t.index() == index).findFirst().orElseThrow().editable())
      throw new IllegalArgumentException("Nested Table properties must be edited in Source");
    return attributes(index, Map.of("collection", collection, "row", row));
  }

  /**
   * Inserts a table declaration in the selected binding container.
   *
   * @param collection collection bound to the repeated content
   * @param row row to inspect or edit
   * @return callback used to create the selected resource
   */
  List<Replacement> create(String collection, String row) {
    var root = xml.document.getDocumentElement();
    String name = root.getTagName();
    if (BindingDocument.FX.equals(root.getNamespaceURI()) && root.getLocalName().equals("root"))
      name = root.getAttribute("type");
    if (!Set.of(
            "VBox",
            "HBox",
            "Pane",
            "AnchorPane",
            "StackPane",
            "FlowPane",
            "TilePane",
            "GridPane",
            "javafx.scene.layout.VBox",
            "javafx.scene.layout.HBox",
            "javafx.scene.layout.Pane",
            "javafx.scene.layout.AnchorPane",
            "javafx.scene.layout.StackPane",
            "javafx.scene.layout.FlowPane",
            "javafx.scene.layout.TilePane",
            "javafx.scene.layout.GridPane")
        .contains(name))
      throw new IllegalArgumentException(
          "New Table requires a supported root Pane; insert it in Source for another parent");
    Element parent =
        children(root).stream()
            .filter(c -> c.getTagName().equals("children"))
            .findFirst()
            .orElse(root);
    String node =
        "<de.neitzel.fx.view.Table collection=\""
            + escape(collection)
            + "\" row=\""
            + escape(row)
            + "\"/>";
    return List.of(xml.append(parent, node, ""));
  }

  /**
   * Removes a table and bindings owned by that table.
   *
   * @param index zero-based position in the selection
   * @return matching replacement entries for table document
   * @throws Exception if the table cannot be removed together with its associated source declarations
   */
  List<Replacement> removeTable(int index) throws Exception {
    if (table(index) == xml.document.getDocumentElement())
      throw new IllegalArgumentException("A root Table cannot be removed; edit in Source");
    return new ReferenceDocument(xml.text).delete(index).edits();
  }

  /**
   * Writes only the edited portions of a column declaration.
   *
   * @param table table declaration currently selected
   * @param index zero-based position in the selection
   * @param attribute model attribute or XML attribute addressed by the operation
   * @param header text shown above the column
   * @param width declared width value as written in FXML
   * @return matching replacement entries for table document
   */
  List<Replacement> writeColumn(
      int table, Integer index, String attribute, String header, String width) {
    if (index != null) {
      var c = columns(table).stream().filter(v -> v.index() == index).findFirst().orElseThrow();
      if (!c.editable())
        throw new IllegalArgumentException("Nested Column properties must be edited in Source");
      var values = new LinkedHashMap<String, String>();
      values.put("attribute", attribute);
      values.put("header", header);
      values.put("width", width.isEmpty() ? null : width);
      return attributes(index, values);
    }
    return List.of(
        xml.append(
            columnsContainer(table),
            "<de.neitzel.fx.view.Column attribute=\""
                + escape(attribute)
                + "\" header=\""
                + escape(header)
                + "\""
                + (width.isEmpty() ? "" : " width=\"" + escape(width) + "\"")
                + "/>",
            ""));
  }

  /**
   * Computes the source replacement that removes a column.
   *
   * @param table table declaration currently selected
   * @param index zero-based position in the selection
   * @return the source replacement that removes a column
   */
  List<Replacement> removeColumn(int table, int index) {
    if (columns(table).stream().noneMatch(c -> c.index() == index))
      throw new IllegalArgumentException("Select a Column again");
    return remove(index);
  }

  /**
   * Reorders one column by moving its lexical XML range.
   *
   * @param table table declaration currently selected
   * @param index zero-based position in the selection
   * @param delta relative change from the current position
   * @return matching replacement entries for table document
   */
  List<Replacement> moveColumn(int table, int index, int delta) {
    var columns = columns(table);
    int from = -1;
    for (int i = 0; i < columns.size(); i++) if (columns.get(i).index() == index) from = i;
    if (from < 0) throw new IllegalArgumentException("Select a Column again");
    int to = from + delta;
    if (to < 0 || to >= columns.size()) return List.of();
    var a = xml.source.tags.get(index);
    var b = xml.source.tags.get(columns.get(to).index());
    return List.of(
        new Replacement(a.start(), a.end(), xml.text.substring(b.start(), b.end())),
        new Replacement(b.start(), b.end(), xml.text.substring(a.start(), a.end())));
  }

  /**
   * Computes the range for removing the selected declaration.
   *
   * @param index zero-based position in the selection
   * @return the range for removing the selected declaration
   */
  private List<Replacement> remove(int index) {
    var t = xml.source.tags.get(index);
    return List.of(new Replacement(t.start(), t.end(), ""));
  }

  /**
   * Collects the supported attributes of a table or column declaration.
   *
   * @param index zero-based position in the selection
   * @param values values forming the operation's input
   * @return declared attributes available for inspection
   */
  private List<Replacement> attributes(int index, Map<String, String> values) {
    var changed = new LinkedHashMap<String, String>();
    var e = xml.elements.get(index);
    values.forEach(
        (k, v) -> {
          if (v == null ? e.hasAttribute(k) : !v.equals(e.getAttribute(k))) changed.put(k, v);
        });
    return xml.source.attributes(index, changed);
  }

  /**
   * Escapes text for insertion into XML.
   *
   * @param v instance of {@code String} used for escape
   * @return formatted text
   */
  private static String escape(String v) {
    return XmlSource.escape(v, '"');
  }

  /**
   * Checks that a dotted attribute path contains valid Java identifiers.
   *
   * @param v instance of {@code String} used for path
   * @return path resolved for the selected declaration
   */
  private static boolean path(String v) {
    return v.matches(
        "[\\p{javaJavaIdentifierStart}][\\p{javaJavaIdentifierPart}]*(\\.[\\p{javaJavaIdentifierStart}][\\p{javaJavaIdentifierPart}]*)*");
  }

  /**
   * Collects structural problems that prevent a table edit.
   *
   * @return structural problems that prevent a table edit
   */
  List<String> errors() {
    var errors = new ArrayList<String>();
    for (var t : tables) {
      if (!t.editable()) continue;
      if (!path(t.collection())) errors.add("Invalid Table collection: " + t);
      if (!path(t.row())) errors.add("Invalid Table Row class: " + t);
      try {
        var columns = columns(t.index());
        if (columns.isEmpty()) errors.add("Table needs at least one Column: " + t);
        var seen = new HashSet<String>();
        for (var c : columns) {
          if (!c.editable()) continue;
          if (!path(c.attribute())) errors.add("Invalid Column Attribute: " + c.attribute());
          if (!seen.add(c.attribute())) errors.add("Duplicate Column Attribute: " + c.attribute());
          if (c.header().isBlank()) errors.add("Column needs a header: " + c.attribute());
          if (!c.width().isEmpty())
            try {
              double w = Double.parseDouble(c.width());
              if (!Double.isFinite(w) || w <= 0) throw new NumberFormatException();
            } catch (NumberFormatException e) {
              errors.add("Column width must be positive and finite: " + c.attribute());
            }
        }
      } catch (IllegalArgumentException e) {
        errors.add(e.getMessage());
      }
    }
    return List.copyOf(errors);
  }
}
