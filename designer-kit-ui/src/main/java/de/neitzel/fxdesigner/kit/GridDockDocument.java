package de.neitzel.fxdesigner.kit;

import de.neitzel.fxdesigner.contracts.EditBatch.Replacement;
import java.util.*;
import org.w3c.dom.*;

/** Address declarations by their source elements. Replacing a branch retains its complete XML. */
final class GridDockDocument {
  /** Dock identifier {@code de.neitzel.fx.docking.}. */
  static final String DOCK = "de.neitzel.fx.docking.";
  /** Areas retained for grid dock document. */
  static final List<String> AREAS = List.of("center", "left", "right", "top", "bottom");
  /** Settings retained for grid dock document. */
  static final Map<String, List<String>> SETTINGS =
      Map.of(
          "DataGrid",
              List.of(
                  "keyAttribute",
                  "setupId",
                  "setupVersion",
                  "pageSize",
                  "maximumPageSize",
                  "selectionMode",
                  "groupingEnabled",
                  "groupBy",
                  "groupsCollapsed",
                  "items",
                  "source"),
          "DataGridColumn",
              List.of(
                  "id",
                  "attribute",
                  "header",
                  "type",
                  "kind",
                  "width",
                  "minimumWidth",
                  "maximumWidth",
                  "filterable",
                  "checklist",
                  "groupAttribute",
                  "fixedPosition",
                  "groupLabels"),
          "DockGroupDefinition",
              List.of(
                  "destinationId",
                  "tabSide",
                  "mode",
                  "visibleWhenEmpty",
                  "releaseSpaceWhenEmpty",
                  "collapsible",
                  "preferredWidth",
                  "preferredHeight",
                  "minimumWidth",
                  "minimumHeight",
                  "persistent",
                  "splitDirections"),
          "DockSplitDefinition", List.of("destinationId", "orientation", "position"));

  /**
   * Lists settings available for the selected structural type.
   *
   * @param field field addressed by the declaration
   * @return available choices for the operation
   */
  static List<String> options(String field) {
    return switch (field) {
      case "filterable",
          "groupingEnabled",
          "groupsCollapsed",
          "visibleWhenEmpty",
          "persistent",
          "releaseSpaceWhenEmpty",
          "collapsible" ->
          List.of("true", "false");
      case "checklist" -> List.of("DISABLED", "INHERIT", "CURRENT_PAGE", "SOURCE_WIDE");
      case "selectionMode" -> List.of("NONE", "SINGLE", "MULTIPLE");
      case "tabSide" -> List.of("TOP", "RIGHT", "BOTTOM", "LEFT");
      case "mode" -> List.of("DOCKED", "OVERLAY");
      case "splitDirections" -> List.of("ALL", "NONE", "HORIZONTAL", "VERTICAL");
      case "orientation" -> List.of("HORIZONTAL", "VERTICAL");
      case "kind" -> List.of("TEXT", "INTEGER", "DECIMAL", "BOOLEAN");
      default -> List.of();
    };
  }

  /** FXML source to inspect or edit. */
  final BindingDocument xml;

  /**
   * Creates grid dock document from text.
   *
   * @param text text to read or replace
   * @throws Exception if the supplied state cannot be initialized
   */
  GridDockDocument(String text) throws Exception {
    xml = new BindingDocument(text);
  }

  /**
   * Resolves the structural type represented by the source element.
   *
   * @param e XML element whose declaration is being inspected
   * @return declared type or category
   */
  String type(Element e) {
    String tag = e.getTagName(), name = tag.substring(tag.lastIndexOf('.') + 1);
    if ((name.equals("DataGrid") || name.equals("DataGridColumn")) && xml.named(e, name))
      return name;
    if (Set.of("DockPane", "DockLayout", "DockGroupDefinition", "DockSplitDefinition")
            .contains(name)
        && xml.named(e, DOCK, name)) return name;
    return "";
  }

  /**
   * Lists the editable DataGrid and docking roots in the source.
   *
   * @return the editable DataGrid and docking roots in the source
   */
  List<Element> roots() {
    return xml.elements.stream()
        .filter(e -> Set.of("DataGrid", "DockPane").contains(type(e)))
        .toList();
  }

  /**
   * Reads the direct XML children of the selected declaration.
   *
   * @param e XML element whose declaration is being inspected
   * @return the direct XML children of the selected declaration
   */
  static List<Element> children(Element e) {
    var result = new ArrayList<Element>();
    for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling())
      if (n instanceof Element c) result.add(c);
    return result;
  }

  /**
   * Locates the named FXML property on the declaration.
   *
   * @param e XML element whose declaration is being inspected
   * @param name name used for lookup or display
   * @return property addressed on the selected object
   */
  static Element property(Element e, String name) {
    var list = children(e).stream().filter(c -> c.getTagName().equals(name)).toList();
    if (list.size() > 1) throw new IllegalArgumentException("Multiple declarations of " + name);
    return list.isEmpty() ? null : list.getFirst();
  }

  /**
   * Finds the nearest enclosing declaration of the requested type.
   *
   * @param e XML element whose declaration is being inspected
   * @param type declared type or category
   * @return the nearest enclosing declaration of the requested type
   */
  Element parentOfType(Element e, String type) {
    for (Node n = e; n instanceof Element p; n = n.getParentNode())
      if (type(p).equals(type)) return p;
    throw new IllegalArgumentException("Missing " + type);
  }

  /**
   * Locates the component that owns the column declarations.
   *
   * @param grid grid control or source declaration currently under inspection
   * @return the component that owns the column declarations
   */
  private Element columnsOwner(Element grid) {
    var wrapper = property(grid, "columns");
    if (wrapper != null && children(grid).stream().anyMatch(c -> type(c).equals("DataGridColumn")))
      throw new IllegalArgumentException(
          "Mixed column containers. Edit the declaration in Source.");
    return wrapper == null ? grid : wrapper;
  }

  /**
   * Lists the branch nodes of a docking split.
   *
   * @param e XML element whose declaration is being inspected
   * @return the branch nodes of a docking split
   */
  List<Element> branches(Element e) {
    if (type(e).equals("DataGrid"))
      return children(columnsOwner(e)).stream()
          .filter(c -> type(c).equals("DataGridColumn"))
          .toList();
    if (type(e).equals("DataGridColumn") || type(e).equals("DockGroupDefinition")) return List.of();
    return children(e).stream()
        .filter(
            c ->
                !type(c).isEmpty()
                    || AREAS.contains(c.getTagName())
                    || Set.of("initialLayout", "first", "second").contains(c.getTagName()))
        .toList();
  }

  /**
   * Formats an element label for the inspector tree.
   *
   * @param e XML element whose declaration is being inspected
   * @return label shown to the user
   */
  String label(Element e) {
    String label = type(e);
    if (label.isEmpty()) return e.getTagName();
    String id =
        e.hasAttribute("destinationId") ? e.getAttribute("destinationId") : e.getAttribute("id");
    if (id.isEmpty()) id = e.getAttributeNS(BindingDocument.FX, "id");
    return id.isEmpty() ? label : label + " · " + id;
  }

  /**
   * Identifies the lexical tag of the XML element.
   *
   * @param e XML element whose declaration is being inspected
   * @return XML element name used to identify the declaration
   */
  private XmlSource.Tag tag(Element e) {
    return xml.source.tags.get(xml.elements.indexOf(e));
  }

  /**
   * Extracts an element's lexical source fragment.
   *
   * @param e XML element whose declaration is being inspected
   * @return original XML text covering the selected declaration
   */
  private String fragment(Element e) {
    var t = tag(e);
    return xml.text.substring(t.start(), t.end());
  }

  /**
   * Computes a revision-relative replacement for the requested XML.
   *
   * @param e XML element whose declaration is being inspected
   * @param snippet FXML fragment to insert into the source
   * @return a revision-relative replacement for the requested XML
   */
  private Replacement replace(Element e, String snippet) {
    var t = tag(e);
    return new Replacement(t.start(), t.end(), snippet);
  }

  /**
   * Checks whether group-related settings apply to this declaration.
   *
   * @param grid grid control or source declaration currently under inspection
   * @return matching text entries for grid dock document
   */
  private List<String> grouped(Element grid) {
    return Arrays.stream(grid.getAttribute("groupBy").split(","))
        .map(String::trim)
        .filter(s -> !s.isEmpty())
        .toList();
  }

  /**
   * Lists legal docking destinations in the current tree.
   *
   * @param e XML element whose declaration is being inspected
   * @return legal docking destinations in the current tree
   */
  private List<Element> destinations(Element e) {
    var pane = parentOfType(e, "DockPane");
    return xml.elements.stream()
        .filter(
            c ->
                (pane.compareDocumentPosition(c) & Node.DOCUMENT_POSITION_CONTAINED_BY) != 0
                    && Set.of("DockGroupDefinition", "DockSplitDefinition").contains(type(c)))
        .toList();
  }

  /**
   * Allocates an unused identifier within this document.
   *
   * @param elements elements in declaration order
   * @param attr name or declaration of the inspected attribute
   * @param base base location or type for the resolution
   * @return identifier that does not collide with existing declarations
   */
  private String fresh(List<Element> elements, String attr, String base) {
    var used = new HashSet<String>();
    elements.forEach(e -> used.add(e.getAttribute(attr)));
    String id = base;
    for (int i = 2; used.contains(id); i++) id = base + i;
    return id;
  }

  /**
   * Collects the group label declarations in source order.
   *
   * @param column column to inspect or edit
   * @return the group label declarations in source order
   */
  Map<String, String> groupLabels(Element column) {
    var names = new TreeMap<String, String>();
    var map = property(column, "groupLabels");
    if (map != null)
      for (int i = 0; i < map.getAttributes().getLength(); i++) {
        var attr = map.getAttributes().item(i);
        if (attr.getNamespaceURI() == null
            && literalKey(attr.getNodeName())
            && !reference(attr.getNodeValue()))
          names.put(attr.getNodeName(), literal(attr.getNodeValue()));
      }
    for (var pair : labelPairs(column)) {
      if (pair.hasAttribute("key")
          && pair.hasAttribute("value")
          && !reference(pair.getAttribute("key"))
          && !reference(pair.getAttribute("value"))) {
        names.put(literal(pair.getAttribute("key")), literal(pair.getAttribute("value")));
      }
    }
    return names;
  }

  /**
   * Reads the declared group key and label pairs.
   *
   * @param column column to inspect or edit
   * @return the declared group key and label pairs
   */
  private List<Element> labelPairs(Element column) {
    return children(column).stream()
        .filter(
            child -> {
              String tag = child.getTagName();
              String suffix = ".groupLabel";
              return tag.endsWith(suffix)
                  && xml.resolves(
                      tag.substring(0, tag.length() - suffix.length()),
                      "de.neitzel.fx.view.",
                      "DataGridColumn");
            })
        .flatMap(child -> children(child).stream())
        .filter(child -> xml.named(child, "javafx.util.", "Pair"))
        .toList();
  }

  /**
   * Recognizes a literal setting that can be interpreted without the target runtime.
   *
   * @param value value supplied to the operation
   * @return literal value available without resolving an FXML expression
   */
  private static String literal(String value) {
    return value.startsWith("\\") ? value.substring(1) : value;
  }

  /**
   * Escapes a literal value for use in FXML.
   *
   * @param value value supplied to the operation
   * @return text produced for grid dock document
   */
  private static String fxmlLiteral(String value) {
    return reference(value) || value.startsWith("\\") ? "\\" + value : value;
  }

  /**
   * Extracts the literal group key from a map entry.
   *
   * @param key lookup key
   * @return whether the literal key condition holds
   */
  private static boolean literalKey(String key) {
    // FXMLLoader reads an inline, read-only Map's ordinary property attributes as keys.
    return key.matches("[\\p{L}_][\\p{L}\\p{N}_-]*")
        && !key.equals("xmlns")
        && !key.startsWith("on");
  }

  /**
   * Recognizes a value that references another FXML object.
   *
   * @param text text to read or replace
   * @return whether the reference condition holds
   */
  private static boolean reference(String text) {
    return !text.isEmpty() && "%@$".indexOf(text.charAt(0)) >= 0;
  }

  /**
   * Reads the displayed label for a group key.
   *
   * @param column column to inspect or edit
   * @param key lookup key
   * @param label label shown to the user
   * @param remove whether remove applies
   * @return the displayed label for a group key
   */
  List<Replacement> groupLabel(Element column, String key, String label, boolean remove) {
    if (!type(column).equals("DataGridColumn") || key.isEmpty())
      throw new IllegalArgumentException("Enter a group key.");
    if (column.hasAttribute("groupLabels"))
      throw new IllegalArgumentException("This groupLabels map is supplied by an attribute.");
    var map = property(column, "groupLabels");
    if (map != null
        && literalKey(key)
        && (property(map, key) != null || reference(map.getAttribute(key))))
      throw new IllegalArgumentException("This key is supplied by a nested value or reference.");
    if (!remove && label.isBlank()) throw new IllegalArgumentException("Enter a group label.");
    String encoded = fxmlLiteral(label);
    var pairs =
        labelPairs(column).stream()
            .filter(
                pair ->
                    pair.hasAttribute("key")
                        && !reference(pair.getAttribute("key"))
                        && literal(pair.getAttribute("key")).equals(key))
            .toList();
    if (pairs.size() > 1
        || !pairs.isEmpty() && literalKey(key) && map != null && map.hasAttribute(key))
      throw new IllegalArgumentException(
          "Duplicate group key. Resolve the declarations in Source.");
    if (!pairs.isEmpty()) {
      var pair = pairs.getFirst();
      if (!pair.hasAttribute("value")
          || reference(pair.getAttribute("value"))
          || !children(pair).isEmpty())
        throw new IllegalArgumentException("This key is supplied by a nested value or reference.");
      if (remove) {
        var property = (Element) pair.getParentNode();
        if (children(property).size() > 1) return List.of(replace(pair, ""));
        var wrapper = tag(property);
        var entry = tag(pair);
        String remaining =
            xml.text.substring(wrapper.openEnd(), entry.start())
                + xml.text.substring(entry.end(), wrapper.closeStart());
        return List.of(replace(property, remaining.isBlank() ? "" : remaining));
      }
      return xml.source.attributes(xml.elements.indexOf(pair), Map.of("value", encoded));
    }
    if (remove && (map == null || !map.hasAttribute(key))) return List.of();
    if (!literalKey(key)) {
      String property = column.getTagName() + ".groupLabel";
      String snippet =
          "<"
              + property
              + "><javafx.util.Pair key=\""
              + XmlSource.escape(fxmlLiteral(key), '"')
              + "\" value=\""
              + XmlSource.escape(encoded, '"')
              + "\"/></"
              + property
              + ">";
      return List.of(xml.append(column, snippet, ""));
    }
    if (map == null)
      return List.of(
          xml.append(
              column, "<groupLabels " + key + "=\"" + XmlSource.escape(encoded, '"') + "\"/>", ""));
    return xml.source.attributes(
        xml.elements.indexOf(map), Collections.singletonMap(key, remove ? null : encoded));
  }

  // DataGridColumn defaults in the target library. The Kit does not load target classes.
  /** Column widths retained for grid dock document. */
  static final Map<String, String> COLUMN_WIDTHS =
      Map.of("minimumWidth", "80", "width", "150", "maximumWidth", "1200");

  /**
   * Column width for grid dock document carrying description and literal.
   *
   * @param description user-facing explanation of the selected item
   * @param literal literal value available without resolving an FXML expression
   */
  private record ColumnWidth(String description, Double literal) {
    /**
     * Reads the setting currently declared in the source.
     *
     * @param column column to inspect or edit
     * @param name name used for lookup or display
     * @param edited source or value after the proposed change
     * @param proposed candidate value to validate before committing it
     * @return decoded column width
     */
    static ColumnWidth read(Element column, String name, String edited, String proposed) {
      String text = column.getAttribute(name);
      if (name.equals(edited)) text = proposed;
      else {
        var nested = property(column, name);
        if (nested != null) {
          if (!children(nested).isEmpty()) return new ColumnWidth(name + "=<nested FXML>", null);
          text = nested.getTextContent().strip();
        }
      }
      boolean useDefault = text.isEmpty();
      if (useDefault) text = COLUMN_WIDTHS.get(name);
      String label = name + "=" + text;
      if (reference(text) || text.startsWith("#")) {
        if (name.equals(edited))
          throw new IllegalArgumentException("Enter a literal pixel width for " + name);
        return new ColumnWidth(label + " (resolved at runtime)", null);
      }
      double pixels;
      try {
        pixels = Double.parseDouble(text);
      } catch (NumberFormatException ex) {
        throw new IllegalArgumentException("Expected a pixel width for " + label);
      }
      if (!Double.isFinite(pixels) || pixels <= 0)
        throw new IllegalArgumentException("Expected a finite, positive pixel width for " + label);
      return new ColumnWidth(label + (useDefault ? " (default)" : ""), pixels);
    }

    /**
     * Checks a literal width against its configured bound.
     *
     * @param other second candidate involved in the comparison
     * @return whether the exceeds condition holds
     */
    boolean exceeds(ColumnWidth other) {
      return literal != null && other.literal != null && literal > other.literal;
    }
  }

  /**
   * Checks the constraints on the declared column widths.
   *
   * @param column column to inspect or edit
   * @param edited source or value after the proposed change
   * @param proposed candidate value to validate before committing it
   */
  private static void validateColumnWidths(Element column, String edited, String proposed) {
    var minimum = ColumnWidth.read(column, "minimumWidth", edited, proposed);
    var width = ColumnWidth.read(column, "width", edited, proposed);
    var maximum = ColumnWidth.read(column, "maximumWidth", edited, proposed);
    if (minimum.exceeds(width) || width.exceeds(maximum) || minimum.exceeds(maximum))
      throw new IllegalArgumentException(
          "Expected minimumWidth ≤ width ≤ maximumWidth: "
              + minimum.description()
              + ", "
              + width.description()
              + ", "
              + maximum.description());
  }

  /**
   * Updates one declarative setting using a lexical source edit.
   *
   * @param e XML element whose declaration is being inspected
   * @param field field addressed by the declaration
   * @param value new  value
   * @return matching replacement entries for grid dock document
   */
  List<Replacement> set(Element e, String field, String value) {
    if (!SETTINGS.getOrDefault(type(e), List.of()).contains(field)
        || Set.of("items", "source", "groupLabels").contains(field))
      throw new IllegalArgumentException("Use a model binding for the data input.");
    if (property(e, field) != null)
      throw new IllegalArgumentException(
          "The property has a nested declaration. Edit it in Source.");
    if (reference(e.getAttribute(field)) || e.getAttribute(field).startsWith("#"))
      throw new IllegalArgumentException("This property is a reference. Edit it in Source.");
    boolean required =
        field.equals("id") || field.equals("destinationId") || field.equals("header");
    if (required && value.isBlank())
      throw new IllegalArgumentException("A value is required for " + field);
    var opts = options(field);
    if (!value.isEmpty() && !opts.isEmpty() && !opts.contains(value))
      throw new IllegalArgumentException("Choose one of " + opts);
    if (type(e).equals("DataGridColumn") && COLUMN_WIDTHS.containsKey(field)) {
      validateColumnWidths(e, field, value);
    } else if (!value.isEmpty()
        && Set.of(
                "width",
                "minimumWidth",
                "minimumHeight",
                "maximumWidth",
                "preferredWidth",
                "preferredHeight",
                "position")
            .contains(field)) {
      double n = Double.parseDouble(value);
      boolean groupMinimum =
          type(e).equals("DockGroupDefinition")
              && (field.equals("minimumWidth") || field.equals("minimumHeight"));
      if (groupMinimum) {
        if (!Double.isFinite(n) || n < 0)
          throw new IllegalArgumentException("Enter a finite group minimum of 0 or more pixels.");
      } else if (!Double.isFinite(n) || n <= 0 || field.equals("position") && n >= 1) {
        throw new IllegalArgumentException("Invalid " + field);
      }
    }
    if (!value.isEmpty()
        && Set.of("pageSize", "maximumPageSize").contains(field)
        && Integer.parseInt(value) < 1)
      throw new IllegalArgumentException("Positive page size required");
    if (field.equals("setupVersion") && !value.isEmpty() && Integer.parseInt(value) < 1)
      throw new IllegalArgumentException("Setup version must be a positive integer.");
    if (field.equals("fixedPosition") && !value.isEmpty()) {
      int index = branches(parentOfType(e, "DataGrid")).indexOf(e);
      int fixed = Integer.parseInt(value);
      if (fixed != -1 && fixed != index)
        throw new IllegalArgumentException(
            "Use " + index + " for this column, or -1 to allow moving it.");
    }
    var edits = new ArrayList<Replacement>();
    if (field.equals("destinationId")
        && destinations(e).stream().anyMatch(c -> c != e && c.getAttribute(field).equals(value)))
      throw new IllegalArgumentException("Destination already exists: " + value);
    if (field.equals("id")) {
      var grid = parentOfType(e, "DataGrid");
      if (branches(grid).stream().anyMatch(c -> c != e && c.getAttribute("id").equals(value)))
        throw new IllegalArgumentException("Column already exists: " + value);
      var groups = new ArrayList<>(grouped(grid));
      if (Collections.replaceAll(groups, e.getAttribute("id"), value))
        edits.addAll(
            xml.source.attributes(
                xml.elements.indexOf(grid), Map.of("groupBy", String.join(", ", groups))));
      // The library defaults the row attribute to the column id.
      if (!e.hasAttribute("attribute")
          && !e.getAttribute("id").equals(value)
          && !e.getAttribute("id").isEmpty()) {
        edits.addAll(
            xml.source.attributes(
                xml.elements.indexOf(e), Map.of("id", value, "attribute", e.getAttribute("id"))));
        return edits;
      }
    }
    if (field.equals("groupBy") && !value.isBlank()) {
      var ids = branches(e).stream().map(c -> c.getAttribute("id")).toList();
      var seen = new HashSet<String>();
      for (String token : value.split(",", -1))
        if (!ids.contains(token.trim()) || !seen.add(token.trim()))
          throw new IllegalArgumentException("Unknown or repeated grouping column: " + token);
    }
    edits.addAll(
        xml.source.attributes(
            xml.elements.indexOf(e),
            Collections.singletonMap(field, value.isEmpty() ? null : value)));
    return edits;
  }

  /**
   * Adds a column declaration at the requested position.
   *
   * @param e XML element whose declaration is being inspected
   * @return matching replacement entries for grid dock document
   */
  List<Replacement> addColumn(Element e) {
    var grid = parentOfType(e, "DataGrid");
    var cols = branches(grid);
    String id = fresh(cols, "id", "column");
    // Start with an existing row attribute so the new column can render immediately.
    String attribute = cols.isEmpty() ? "value" : cols.getFirst().getAttribute("attribute");
    if (attribute.isEmpty() && !cols.isEmpty()) attribute = cols.getFirst().getAttribute("id");
    return List.of(
        xml.append(
            columnsOwner(grid),
            "<de.neitzel.fx.view.DataGridColumn id=\""
                + id
                + "\" attribute=\""
                + XmlSource.escape(attribute, '"')
                + "\" header=\""
                + id
                + "\"/>",
            ""));
  }

  /**
   * Computes the edit for reordering the selected declaration.
   *
   * @param col XML element
   * @param delta relative change from the current position
   * @return the edit for reordering the selected declaration
   */
  List<Replacement> move(Element col, int delta) {
    var columns = branches(parentOfType(col, "DataGrid"));
    int index = columns.indexOf(col);
    if (index < 0) throw new IllegalArgumentException("Select a column.");
    if (index + delta < 0 || index + delta >= columns.size()) return List.of();
    var other = columns.get(index + delta);
    if (fixed(col) || fixed(other))
      throw new IllegalArgumentException("Clear the fixed position before moving these columns.");
    return List.of(replace(other, fragment(col)), replace(col, fragment(other)));
  }

  /**
   * Determines whether the column has a fixed width.
   *
   * @param col XML element
   * @return whether the fixed condition holds
   */
  private boolean fixed(Element col) {
    return property(col, "fixedPosition") != null
        || col.hasAttribute("fixedPosition") && !col.getAttribute("fixedPosition").equals("-1");
  }

  /**
   * Removes a column while retaining neighboring source declarations.
   *
   * @param col XML element
   * @return matching replacement entries for grid dock document
   */
  List<Replacement> removeColumn(Element col) {
    if (!type(col).equals("DataGridColumn")) throw new IllegalArgumentException("Select a column.");
    if (grouped(parentOfType(col, "DataGrid")).contains(col.getAttribute("id")))
      throw new IllegalArgumentException("Remove the column from groupBy first.");
    var columns = branches(parentOfType(col, "DataGrid"));
    if (columns.subList(columns.indexOf(col) + 1, columns.size()).stream().anyMatch(this::fixed))
      throw new IllegalArgumentException(
          "Removing this column shifts a fixed column. Clear its fixed position first.");
    var span = tag(col);
    int start = xml.text.lastIndexOf('\n', span.start() - 1) + 1;
    int end = xml.text.indexOf('\n', span.end());
    if (end >= 0
        && xml.text.substring(start, span.start()).isBlank()
        && xml.text.substring(span.end(), end).isBlank())
      return List.of(new Replacement(start, end + 1, ""));
    return List.of(replace(col, ""));
  }

  /**
   * Locates the group associated with a column or label entry.
   *
   * @param id identifier used to locate the requested entry
   * @return group that owns the item
   */
  private String group(String id) {
    return "<" + DOCK + "DockGroupDefinition destinationId=\"" + id + "\"/>";
  }

  /**
   * Inserts a dock area into the source-backed layout tree.
   *
   * @param e XML element whose declaration is being inspected
   * @param area selected docking or editing region
   * @return matching replacement entries for grid dock document
   */
  List<Replacement> addArea(Element e, String area) {
    if (!AREAS.contains(area)) throw new IllegalArgumentException("Choose a dock area.");
    var pane = parentOfType(e, "DockPane");
    var initial = property(pane, "initialLayout");
    var child =
        "<"
            + area
            + ">"
            + group(fresh(destinations(pane), "destinationId", area))
            + "</"
            + area
            + ">";
    if (initial == null) {
      if (pane.hasAttribute("initialLayout"))
        throw new IllegalArgumentException("The layout is supplied by reference.");
      if (!area.equals("center"))
        throw new IllegalArgumentException("Create the center area first.");
      return List.of(
          xml.append(
              pane,
              "<initialLayout><"
                  + DOCK
                  + "DockLayout>"
                  + child
                  + "</"
                  + DOCK
                  + "DockLayout></initialLayout>",
              ""));
    }
    var layout =
        children(initial).stream()
            .filter(c -> type(c).equals("DockLayout"))
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException("An inline DockLayout is required."));
    if (property(layout, area) != null || layout.hasAttribute(area))
      throw new IllegalArgumentException("Area already exists: " + area);
    return List.of(xml.append(layout, child, ""));
  }

  /**
   * Moves a dock area to another legal destination.
   *
   * @param origin location or declaration from which the value was obtained
   * @param target destination of the operation
   * @return matching replacement entries for grid dock document
   */
  List<Replacement> moveArea(Element origin, String target) {
    if (!AREAS.contains(origin.getTagName())
        || !AREAS.contains(target)
        || origin.getTagName().equals("center"))
      throw new IllegalArgumentException("Select a side area to move.");
    var layout = parentOfType(origin, "DockLayout");
    if (property(layout, target) != null || layout.hasAttribute(target))
      throw new IllegalArgumentException("Area already exists: " + target);
    var t = tag(origin);
    String name = origin.getTagName();
    if (t.selfClosing())
      return List.of(new Replacement(t.start() + 1, t.start() + 1 + name.length(), target));
    return List.of(
        new Replacement(t.start() + 1, t.start() + 1 + name.length(), target),
        new Replacement(t.closeStart() + 2, t.closeStart() + 2 + name.length(), target));
  }

  /**
   * Wraps a dock destination in a split with a new branch.
   *
   * @param e XML element whose declaration is being inspected
   * @return divider or branch selected for adjustment
   */
  List<Replacement> split(Element e) {
    if (!Set.of("DockGroupDefinition", "DockSplitDefinition").contains(type(e)))
      throw new IllegalArgumentException("Select a dock group or split.");
    var destinations = destinations(e);
    String id = fresh(destinations, "destinationId", "split");
    return List.of(
        replace(
            e,
            "<"
                + DOCK
                + "DockSplitDefinition destinationId=\""
                + id
                + "\" orientation=\"HORIZONTAL\"><first>"
                + fragment(e)
                + "</first><second>"
                + group(fresh(destinations, "destinationId", "group"))
                + "</second></"
                + DOCK
                + "DockSplitDefinition>"));
  }
}
