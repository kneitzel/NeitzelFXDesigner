package de.neitzel.fxdesigner.kit;

import java.io.*;
import java.util.*;
import javax.xml.parsers.*;
import javax.xml.transform.*;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.w3c.dom.*;

/**
 * Bounded scalar/layout projection. Original XML owns bindings, controllers and unknown metadata.
 */
public final class FxmlProjection {
  /** FX identifier {@code http://javafx.com/fxml/1}. */
  private static final String FX = "http://javafx.com/fxml/1";
  /** Editable retained for FXML projection. */
  private static final Set<String> EDITABLE =
      Set.of(
          "caption",
          "text",
          "prefWidth",
          "prefHeight",
          "minWidth",
          "minHeight",
          "maxWidth",
          "maxHeight",
          "layoutX",
          "layoutY",
          "visible",
          "managed",
          "disable",
          "opacity",
          "alignment",
          "spacing",
          "hgap",
          "vgap",
          "GridPane.columnIndex",
          "GridPane.rowIndex",
          "GridPane.hgrow",
          "GridPane.vgrow",
          "GridPane.columnSpan",
          "GridPane.rowSpan",
          "AnchorPane.topAnchor",
          "AnchorPane.bottomAnchor",
          "AnchorPane.leftAnchor",
          "AnchorPane.rightAnchor",
          "HBox.hgrow",
          "VBox.vgrow",
          "StackPane.alignment",
          "HBox.alignment",
          "VBox.alignment",
          "translateX",
          "translateY",
          "rotate",
          "scaleX",
          "scaleY",
          "style",
          "wrapText");
  /** Original used by FXML projection. */
  private final Document original;
  /** Input source for the operation. */
  private final XmlSource source;
  /** Source nodes retained for FXML projection. */
  private final Map<String, Integer> sourceNodes = new LinkedHashMap<>();
  /** Source elements retained for FXML projection. */
  private final Map<String, Element> sourceElements = new LinkedHashMap<>();
  /** Synthetic retained for FXML projection. */
  private final Set<String> synthetic = new HashSet<>();
  /** State captured before applying the change. */
  private Document baseline;
  /** Repeated retained for FXML projection. */
  private final Map<String, String> repeated = new LinkedHashMap<>();

  /**
   * Lists application types available for navigation from the form.
   *
   * @return application types available for navigation from the form
   */
  public Map<String, String> navigationTypes() {
    var result = new LinkedHashMap<>(components);
    result.putAll(repeated);
    return Map.copyOf(result);
  }

  /** Application components selected for the view. */
  private final Map<String, String> components = new LinkedHashMap<>();

  /**
   * Creates FXML projection from text.
   *
   * @param text text to read or replace
   * @throws Exception if the supplied state cannot be initialized
   */
  public FxmlProjection(String text) throws Exception {
    original = parse(text);
    source = new XmlSource(text);
  }

  /**
   * Reads FXML into a bounded projection suitable for the host designer.
   *
   * @param text text to read or replace
   * @return parsed representation of the supplied input
   * @throws Exception if the XML is malformed or violates the parser's safety constraints
   */
  static Document parse(String text) throws Exception {
    var f = DocumentBuilderFactory.newInstance();
    f.setNamespaceAware(true);
    f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
    f.setXIncludeAware(false);
    f.setExpandEntityReferences(false);
    return f.newDocumentBuilder().parse(new org.xml.sax.InputSource(new StringReader(text)));
  }

  /**
   * Produces the XML text for the current projection.
   *
   * @param d parsed XML document containing the declaration
   * @return FXML source to inspect or edit
   * @throws Exception if the projected XML document cannot be serialized
   */
  static String xml(Document d) throws Exception {
    var t = TransformerFactory.newInstance().newTransformer();
    var w = new StringWriter();
    t.transform(new DOMSource(d), new StreamResult(w));
    return w.toString();
  }

  /**
   * Locates the corresponding element in the original document.
   *
   * @param id identifier used to locate the requested entry
   * @return zero-based index in the authoritative document
   */
  Integer sourceIndex(String id) {
    return sourceNodes.get(id);
  }

  /**
   * Maps a source element to its projection identifier.
   *
   * @param index zero-based position in the selection
   * @return identifier used by the Kit projection for this source element
   */
  String canvasId(int index) {
    return sourceNodes.entrySet().stream()
        .filter(e -> e.getValue() == index)
        .map(Map.Entry::getKey)
        .findFirst()
        .orElse(null);
  }

  /**
   * Lists application components represented by placeholders.
   *
   * @return application components selected for the view
   */
  public Map<String, String> components() {
    return Map.copyOf(components);
  }

  /**
   * Identifies components used within repeated rows.
   *
   * @return components used within repeated rows
   */
  public Set<String> rowComponents() {
    var result = new LinkedHashSet<String>();
    var nodes = original.getElementsByTagName("*");
    for (int i = 0; i < nodes.getLength(); i++) {
      var node = (Element) nodes.item(i);
      if (node.hasAttribute("row")) result.add(node.getAttribute("row"));
    }
    return Set.copyOf(result);
  }

  /**
   * Produces the bounded FXML representation that Scene Builder Kit can edit.
   *
   * @return project owning the resources
   * @throws Exception if the source cannot be parsed or converted to the bounded Kit representation
   */
  public String project() throws Exception {
    components.clear();
    repeated.clear();
    var declarations = original.getElementsByTagName("*");
    for (int i = 0; i < declarations.getLength(); i++) {
      var element = (Element) declarations.item(i);
      if ((element.getTagName().equals("Repeat")
              || element.getTagName().equals("de.neitzel.fx.view.Repeat"))
          && element.hasAttribute("pane")
          && element.hasAttribute("component"))
        repeated.put(element.getAttribute("pane"), element.getAttribute("component"));
    }
    sourceNodes.clear();
    sourceElements.clear();
    synthetic.clear();
    var d = (Document) original.cloneNode(true);
    var all = d.getElementsByTagName("*");
    var originals = original.getElementsByTagName("*");
    var reserved = new HashSet<String>();
    for (int i = 0; i < all.getLength(); i++) {
      String id = ((Element) all.item(i)).getAttributeNS(FX, "id");
      if (!id.isBlank() && !reserved.add(id)) throw new IOException("Duplicate fx:id: " + id);
    }
    for (int i = 0; i < all.getLength(); i++) {
      var element = (Element) all.item(i);
      if (!isObject(element)
          && !(i == 0
              && FX.equals(element.getNamespaceURI())
              && "root".equals(element.getLocalName()))) continue;
      String id = element.getAttributeNS(FX, "id");
      if (id.isBlank()) {
        id = "__designer_" + i;
        while (reserved.contains(id)) id += "_";
        reserved.add(id);
        synthetic.add(id);
        element.setAttributeNS(FX, "fx:id", id);
      }
      element.removeAttributeNS(FX, "id");
      element.setAttributeNS(FX, "fx:id", id);
      sourceNodes.put(id, i);
      sourceElements.put(id, (Element) originals.item(i));
    }
    if (!d.getDocumentElement().hasAttribute("xmlns:fx"))
      d.getDocumentElement().setAttribute("xmlns:fx", FX);
    var root = d.getDocumentElement();
    if (FX.equals(root.getNamespaceURI()) && "root".equals(root.getLocalName())) {
      String type = root.getAttribute("type");
      if (type.isBlank()) throw new IOException("fx:root requires a type");
      d.renameNode(root, null, type);
      root.removeAttribute("type");
    }
    var imports = new HashMap<String, String>();
    var remove = new ArrayList<Node>();
    var explicit = new HashMap<String, String>();
    var conflicts = new HashSet<String>();
    var unknownPackages = new ArrayList<String>();
    boolean docking = false;
    for (Node n = d.getFirstChild(); n != null; n = n.getNextSibling())
      if (n instanceof ProcessingInstruction pi && pi.getTarget().equals("import")) {
        String type = pi.getData().trim();
        String simple = type.substring(type.lastIndexOf('.') + 1);
        if (!simple.equals("*")) {
          var previous = explicit.putIfAbsent(simple, type);
          if (previous != null && !previous.equals(type)) conflicts.add(simple);
        }
        if (type.startsWith("javafx.")) continue;
        if (type.equals("de.neitzel.fx.docking.*")) docking = true;
        else if (simple.equals("*")) unknownPackages.add(type);
        else imports.put(simple, type);
        remove.add(n);
      }
    for (int i = 0; i < originals.getLength(); i++) {
      var element = (Element) originals.item(i);
      String tag = element.getTagName();
      if (!isObject(element) || tag.contains(".")) continue;
      if (conflicts.contains(tag)) throw importError(i, tag, "Conflicting explicit imports");
      if (explicit.containsKey(tag)) continue;
      if (!unknownPackages.isEmpty()) {
        throw importError(
            i, tag, "Unresolved wildcard import (" + String.join(", ", unknownPackages) + ")");
      }
      if (docking
          && Set.of("DockPane", "DockLayout", "DockGroupDefinition", "DockSplitDefinition")
              .contains(tag)) imports.put(tag, "de.neitzel.fx.docking." + tag);
    }
    remove.forEach(d::removeChild);
    d.insertBefore(
        d.createProcessingInstruction("import", SnapshotRegion.class.getName()),
        d.getDocumentElement());
    var definitions = d.getElementsByTagNameNS(FX, "define");
    while (definitions.getLength() > 0) {
      Node n = definitions.item(0);
      n.getParentNode().removeChild(n);
    }
    var nodes = d.getElementsByTagName("*");
    for (int i = 0; i < nodes.getLength(); i++) {
      var e = (Element) nodes.item(i);
      String tag = e.getTagName();
      if (FX.equals(e.getNamespaceURI()))
        throw new IOException("This minimal projection does not support " + tag);
      String componentType = imports.get(tag);
      if (componentType == null
          && tag.contains(".")
          && Character.isUpperCase(tag.charAt(tag.lastIndexOf('.') + 1))
          && !tag.startsWith("javafx.")) componentType = tag;
      if (componentType != null && componentType.startsWith("java.lang.")) componentType = null;
      if (componentType == null && repeated.containsKey(e.getAttributeNS(FX, "id")))
        componentType = tag.contains(".") ? tag : "javafx.scene.layout." + tag;
      if (componentType != null) {
        String id = e.getAttributeNS(FX, "id");
        components.put(id, componentType);
        // Component internals belong to the target runtime and their own source document.
        while (e.hasChildNodes()) e.removeChild(e.getFirstChild());
        d.renameNode(e, null, "SnapshotRegion");
        var attrs = e.getAttributes();
        for (int a = attrs.getLength() - 1; a >= 0; a--) {
          var attr = (Attr) attrs.item(a);
          if ((!EDITABLE.contains(attr.getName())
                  || attr.getName().equals("text")
                  || attr.getName().equals("wrapText")
                  || attr.getName().equals("spacing")
                  || attr.getName().equals("hgap")
                  || attr.getName().equals("vgap"))
              && !attr.getName().equals("fx:id")) e.removeAttributeNode(attr);
        }
      } else if (isObject(e)
          && Character.isUpperCase(tag.charAt(0))
          && tag.contains(".")
          && !tag.startsWith("javafx."))
        throw new IOException("Unsupported application element: " + tag);
      e.removeAttributeNS(FX, "controller");
      var attrs = e.getAttributes();
      for (int a = attrs.getLength() - 1; a >= 0; a--) {
        var attr = (Attr) attrs.item(a);
        if (attr.getValue().startsWith("%")) attr.setValue(attr.getValue().substring(1));
        else if (attr.getValue().startsWith("#")
            || attr.getValue().startsWith("$")
            || attr.getName().startsWith("on")) e.removeAttributeNode(attr);
      }
    }
    baseline = (Document) d.cloneNode(true);
    return xml(d);
  }

  /**
   * Explains a type import that prevents projecting a node.
   *
   * @param index zero-based position in the selection
   * @param tag XML element name used to identify the declaration
   * @param message message delivered to the caller
   * @return io exception produced by the FXML projection operation
   */
  private IOException importError(int index, String tag, String message) {
    int offset = source.tags.get(index).start();
    int line = 1 + (int) source.text.substring(0, offset).chars().filter(c -> c == '\n').count();
    int column = offset - source.text.lastIndexOf('\n', offset);
    return new IOException(
        message
            + " for <"
            + tag
            + "> at line "
            + line
            + ", column "
            + column
            + ". Use one explicit import for this type.");
  }

  /**
   * Locates the original source element by its projection index.
   *
   * @param d parsed XML document containing the declaration
   * @return the original source element by its projection index
   * @throws IOException if reading or writing the required data fails
   */
  private static Map<String, Element> indexed(Document d) throws IOException {
    var result = new LinkedHashMap<String, Element>();

    var nodes = d.getElementsByTagName("*");
    for (int i = 0; i < nodes.getLength(); i++) {
      var e = (Element) nodes.item(i);
      String id = e.getAttributeNS(FX, "id");
      if (!id.isBlank() && result.putIfAbsent(id, e) != null)
        throw new IOException("Duplicate fx:id");
    }
    return result;
  }

  /**
   * Records the source structure used to validate projection edits.
   *
   * @param document IDE document or parsed source used by this operation
   * @return ordered entries produced by the FXML projection operation
   */
  private static java.util.List<String> structure(Document document) {
    var result = new java.util.ArrayList<String>();
    var objects = new IdentityHashMap<Node, Integer>();
    var nodes = document.getElementsByTagName("*");
    for (int i = 0; i < nodes.getLength(); i++) {
      var e = (Element) nodes.item(i);
      String tag = e.getTagName();
      if (isObject(e)) {
        Node parent = e.getParentNode();
        var propertyPath = new ArrayList<String>();
        while (parent != null && !objects.containsKey(parent)) {
          if (parent instanceof Element wrapper && !wrapper.getTagName().equals("children"))
            propertyPath.add(wrapper.getTagName());
          parent = parent.getParentNode();
        }
        var fixed = new TreeMap<String, String>();
        if (e != document.getDocumentElement() && e.getAttributeNS(FX, "id").isBlank())
          for (int a = 0; a < e.getAttributes().getLength(); a++) {
            var attr = e.getAttributes().item(a);
            if (!attr.getNodeName().startsWith("xmlns"))
              fixed.put(attr.getNodeName(), attr.getNodeValue());
          }
        result.add(
            tag.substring(tag.lastIndexOf('.') + 1)
                + ":"
                + e.getAttributeNS(FX, "id")
                + ":"
                + objects.getOrDefault(parent, -1)
                + ":"
                + fixed
                + ":"
                + propertyPath);
        objects.put(e, objects.size());
      } else if (!e.getTextContent().isBlank() && e.getElementsByTagName("*").getLength() == 0) {
        result.add("property:" + tag + ":" + e.getTextContent());
      }
    }
    return result;
  }

  /**
   * Collects object declarations in document order.
   *
   * @param document IDE document or parsed source used by this operation
   * @return object declarations in document order
   */
  private static List<Element> objectElements(Document document) {
    var result = new ArrayList<Element>();
    var all = document.getElementsByTagName("*");
    for (int i = 0; i < all.getLength(); i++)
      if (isObject((Element) all.item(i))) result.add((Element) all.item(i));
    return result;
  }

  /**
   * Distinguishes object declarations from property containers in FXML.
   *
   * @param e XML element whose declaration is being inspected
   * @return whether the source element declares an FXML object
   */
  private static boolean isObject(Element e) {
    String tag = e.getTagName();
    return !FX.equals(e.getNamespaceURI())
        && Character.isUpperCase(tag.charAt(tag.lastIndexOf('.') + 1));
  }

  /**
   * Translates supported projection edits back to original source ranges.
   *
   * @param projected state represented in the editable Kit projection
   * @return text produced for FXML projection
   * @throws Exception if the edited projection cannot be mapped to the original source structure
   */
  public String restore(String projected) throws Exception {
    return source.apply(edits(projected));
  }

  /**
   * Computes source replacements for supported changes in the projected form.
   *
   * @param projected state represented in the editable Kit projection
   * @return ordered source replacements for one host undo command
   * @throws Exception if the projected source contains an unsupported change or cannot be mapped to original source ranges
   */
  public java.util.List<de.neitzel.fxdesigner.contracts.EditBatch.Replacement> edits(
      String projected) throws Exception {
    var changed = parse(projected);
    var before = indexed(baseline);
    var result = new ArrayList<de.neitzel.fxdesigner.contracts.EditBatch.Replacement>();
    // Kit's identifier inspector can propose one rename. Normalize only for comparison;
    // the authoritative document and its binding references are edited together below.
    var oldObjects = objectElements(baseline);
    var newObjects = objectElements(changed);
    if (oldObjects.size() == newObjects.size()) {
      int renamed = -1;
      for (int i = 0; i < oldObjects.size(); i++)
        if (!oldObjects
            .get(i)
            .getAttributeNS(FX, "id")
            .equals(newObjects.get(i).getAttributeNS(FX, "id"))) {
          if (renamed >= 0)
            throw new IOException("Rename one identifier at a time through Structure");
          renamed = i;
        }
      if (renamed >= 0) {
        var old = oldObjects.get(renamed);
        var next = newObjects.get(renamed);
        String id = old.getAttributeNS(FX, "id");
        if (!sourceNodes.containsKey(id)) throw new IOException("Unknown source identity");
        result.addAll(
            new ReferenceDocument(source.text)
                .rename(sourceNodes.get(id), next.getAttributeNS(FX, "id"))
                .edits());
        next.setAttributeNS(FX, "fx:id", id);
      }
    }
    var after = indexed(changed);
    if (!before.keySet().equals(after.keySet()) || !structure(baseline).equals(structure(changed)))
      throw new IOException(
          "Use Bindings → Structure for reference-safe rename, copy, paste or delete");
    for (String id : before.keySet()) {
      var attributes = new HashSet<String>();
      for (Element element : List.of(before.get(id), after.get(id)))
        for (int i = 0; i < element.getAttributes().getLength(); i++)
          attributes.add(element.getAttributes().item(i).getNodeName());
      for (String attr : attributes)
        if (!EDITABLE.contains(attr)
            && !attr.startsWith("xmlns")
            && !before.get(id).getAttribute(attr).equals(after.get(id).getAttribute(attr)))
          throw new IOException("Edit " + attr + " in source; this projection does not support it");
    }
    var requiredImports = new TreeSet<String>();
    for (String id : before.keySet()) {
      var values = new HashMap<String, String>();
      for (String attr : EDITABLE) {
        String old = before.get(id).getAttribute(attr), value = after.get(id).getAttribute(attr);
        if (!old.equals(value)
            || before.get(id).hasAttribute(attr) != after.get(id).hasAttribute(attr)) {
          var target = sourceElements.get(id);
          String originalValue = target.getAttribute(attr);
          if (originalValue.startsWith("$")
              || originalValue.startsWith("#")
              || originalValue.startsWith("%"))
            throw new IOException("Bound attributes must be edited in source");
          values.put(attr, after.get(id).hasAttribute(attr) ? value : null);
          if (after.get(id).hasAttribute(attr) && attr.contains(".")) {
            String owner = "javafx.scene.layout." + attr.substring(0, attr.indexOf('.'));
            boolean imported = false;
            for (Node n = original.getFirstChild(); n != null; n = n.getNextSibling())
              if (n instanceof ProcessingInstruction pi
                  && pi.getTarget().equals("import")
                  && (pi.getData().trim().equals(owner)
                      || pi.getData().trim().equals("javafx.scene.layout.*"))) imported = true;
            if (!imported) requiredImports.add(owner);
          }
        }
      }
      result.addAll(source.attributes(sourceNodes.get(id), values));
    }
    if (!requiredImports.isEmpty()) {
      int at = source.text.matches("(?s)^<\\?xml\\s.*") ? source.text.indexOf("?>") + 2 : 0;
      String newline = source.text.contains("\r\n") ? "\r\n" : "\n";
      String declarations =
          (at == 0 ? "" : newline)
              + requiredImports.stream()
                  .map(type -> "<?import " + type + "?>" + newline)
                  .collect(java.util.stream.Collectors.joining());
      result.add(new de.neitzel.fxdesigner.contracts.EditBatch.Replacement(at, at, declarations));
    }
    return List.copyOf(result);
  }

  /**
   * Retains the source attributes of a projected component.
   *
   * @param id identifier used to locate the requested entry
   * @return entries indexed for FXML projection lookup
   */
  public Map<String, String> componentAttributes(String id) {
    var values = new TreeMap<String, String>();
    if (!components.containsKey(id)) return values;
    var attrs = sourceElements.get(id).getAttributes();
    for (int i = 0; i < attrs.getLength(); i++) {
      var attr = attrs.item(i);
      if (!attr.getNodeName().contains(":") && !attr.getNodeName().startsWith("on"))
        values.put(attr.getNodeName(), attr.getNodeValue());
    }
    return values;
  }

  /**
   * Checks whether an attribute belongs to a component declaration.
   *
   * @param id identifier used to locate the requested entry
   * @param name name used for lookup or display
   * @param value value supplied to the operation
   * @return matching replacement entries for FXML projection
   * @throws IOException if reading or writing the required data fails
   */
  public List<de.neitzel.fxdesigner.contracts.EditBatch.Replacement> componentAttribute(
      String id, String name, String value) throws IOException {
    if (!componentAttributes(id).containsKey(name))
      throw new IOException("Unknown declared Component property");
    if (sourceElements.get(id).getAttribute(name).equals(value)) return List.of();
    return source.attributes(sourceNodes.get(id), Collections.singletonMap(name, value));
  }

  /**
   * Produces target-preview FXML from the source representation.
   *
   * @return target-preview FXML from the source representation
   */
  public String previewText() {
    var edits = new ArrayList<de.neitzel.fxdesigner.contracts.EditBatch.Replacement>();
    for (String id : components.keySet()) {
      var attributes = new LinkedHashMap<String, String>();
      attributes.put("de.neitzel.fxdesigner.target.Occurrences.key", id);
      if (synthetic.contains(id)) attributes.put("fx:id", id);
      edits.addAll(source.attributes(sourceNodes.get(id), attributes));
    }
    if (!edits.isEmpty() && !original.getDocumentElement().hasAttribute("xmlns:fx"))
      edits.addAll(source.attributes(0, Map.of("xmlns:fx", FX)));
    return source.apply(edits);
  }
}
