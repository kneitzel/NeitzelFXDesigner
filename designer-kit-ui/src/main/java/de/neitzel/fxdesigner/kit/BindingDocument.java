package de.neitzel.fxdesigner.kit;

import de.neitzel.fxdesigner.contracts.EditBatch.Replacement;
import java.util.*;
import org.w3c.dom.*;

/** Binding edit intents translated into lexical ranges in one immutable source revision. */
final class BindingDocument {
  /** FX identifier {@code http://javafx.com/fxml/1}. */
  /** Package identifier {@code de.neitzel.fx.view.}. */
  static final String FX = "http://javafx.com/fxml/1", PACKAGE = "de.neitzel.fx.view.";

  /** Allowed kind values for binding document. */
  enum Kind {
    /** Connects a model attribute directly to a control property. */
    DIRECT,
    /** Obtains a control value through a computed model method. */
    COMPUTED,
    /** Invokes a named command in response to a control action. */
    COMMAND,
    /** Instantiates a component for each element in a bound collection. */
    REPEAT;

    /**
     * Locates an element in the parsed source.
     *
     * @return element being inspected
     */
    String element() {
      return switch (this) {
        case DIRECT -> "DirectBinding";
        case COMMAND -> "CommandBinding";
        case COMPUTED -> "ComputedBinding";
        case REPEAT -> "Repeat";
      };
    }
  }

  /**
   * Values for binding document carrying control, property and path.
   *
   * @param control control referenced by the declaration
   * @param property property addressed on the selected object
   * @param path location or property path to resolve
   * @param direction direction in which the binding propagates values
   * @param converter converter applied between model and control types
   * @param method method referenced by the declaration
   * @param pane designer surface used by the operation
   * @param component application component used in the view
   * @param collection collection bound to the repeated content
   */
  record Values(
      String control,
      String property,
      String path,
      String direction,
      String converter,
      String method,
      String pane,
      String component,
      String collection) {
    /**
     * Creates values from control, property and path.
     *
     * @param control control referenced by the declaration
     * @param property property addressed on the selected object
     * @param path location or property path to resolve
     * @param direction direction in which the binding propagates values
     * @param converter converter applied between model and control types
     */
    Values(String control, String property, String path, String direction, String converter) {
      this(control, property, path, direction, converter, "", "", "", "");
    }

    /**
     * Identifies a repeat declaration in the source.
     *
     * @param pane designer surface used by the operation
     * @param component application component used in the view
     * @param collection collection bound to the repeated content
     * @return a repeat declaration in the source
     */
    static Values repeat(String pane, String component, String collection) {
      return new Values("", "", "", "view", "", "", pane, component, collection);
    }

    /**
     * Identifies the control and property addressed by the binding.
     *
     * @return destination of the operation
     */
    String target() {
      return pane.isEmpty() ? control : pane;
    }

    /**
     * Identifies a computed binding declaration.
     *
     * @param control control referenced by the declaration
     * @param property property addressed on the selected object
     * @param method method referenced by the declaration
     * @return a computed binding declaration
     */
    static Values computed(String control, String property, String method) {
      return new Values(control, property, "", "view", "", method, "", "", "");
    }
  }

  /**
   * One model entry displayed in the Spring fixture's book view.
   *
   * @param index zero-based position in the selection
   * @param values values forming the operation's input
   * @param editable whether the source permits edits
   */
  record Entry(int index, Values values, boolean editable) {
    /**
     * Formats this entry for display by the host.
     *
     * @return formatted text
     */
    public String toString() {
      if (!values.pane().isEmpty())
        return values.pane() + " ← " + values.collection() + " (" + values.component() + ")";
      return values.control()
          + (values.property().isEmpty() ? "" : "." + values.property())
          + " ← "
          + (values.method().isEmpty() ? values.path() : values.method());
    }
  }

  /** Policy applied when a new declaration addresses an already bound property. */
  static final class Conflict extends IllegalArgumentException {
    /**
     * Creates conflict from target.
     *
     * @param target destination of the operation
     */
    Conflict(String target) {
      super(
          "Bindings already target "
              + target
              + ". Select Replace conflicting bindings to replace them in this action.");
    }
  }

  /** Category used to interpret the remaining data. */
  final Kind kind;
  /** Text to read or replace. */
  final String text;
  /** Source document involved in the operation. */
  final Document document;
  /** Input source for the operation. */
  final XmlSource source;
  /** Elements retained for binding document. */
  final List<Element> elements = new ArrayList<>();
  /** Entries retained for binding document. */
  final List<Entry> entries = new ArrayList<>();
  /** Imports retained for binding document. */
  private final List<String> imports = new ArrayList<>();
  /** Indexes retained for binding document. */
  private final Map<Element, Integer> indexes = new IdentityHashMap<>();

  /**
   * Creates binding document from text.
   *
   * @param text text to read or replace
   * @throws Exception if the supplied state cannot be initialized
   */
  BindingDocument(String text) throws Exception {
    this(text, Kind.DIRECT);
  }

  /**
   * Initializes binding document with text and kind.
   *
   * @param text text to read or replace
   * @param kind category used to interpret the remaining data
   * @throws Exception if the supplied state cannot be initialized
   */
  BindingDocument(String text, Kind kind) throws Exception {
    this.kind = kind;
    this.text = text;
    document = FxmlProjection.parse(text);
    source = new XmlSource(text);
    for (Node n = document.getFirstChild(); n != null; n = n.getNextSibling())
      if (n instanceof ProcessingInstruction pi && pi.getTarget().equals("import"))
        imports.add(pi.getData().trim());
    var nodes = document.getElementsByTagName("*");
    for (int i = 0; i < nodes.getLength(); i++) {
      var e = (Element) nodes.item(i);
      elements.add(e);
      indexes.put(e, i);
    }
    if (elements.size() != source.tags.size())
      throw new IllegalArgumentException("XML source ranges do not match parsed elements");
    for (var e : elements)
      if (binding(e, kind.element()))
        entries.add(new Entry(indexes.get(e), values(e), !hasElementChildren(e)));
  }

  /**
   * Checks the XML tag against the requested declaration name.
   *
   * @param e XML element whose declaration is being inspected
   * @param type declared type or category
   * @return whether the named condition holds
   */
  boolean named(Element e, String type) {
    return named(e, PACKAGE, type);
  }

  /**
   * Checks the XML tag against the requested declaration name.
   *
   * @param e XML element whose declaration is being inspected
   * @param pkg Java package used to qualify the type name
   * @param type declared type or category
   * @return whether the named condition holds
   */
  boolean named(Element e, String pkg, String type) {
    return resolves(e.getTagName(), pkg, type);
  }

  /**
   * Checks whether the element name resolves to the expected binding type.
   *
   * @param tag XML element name used to identify the declaration
   * @param pkg Java package used to qualify the type name
   * @param type declared type or category
   * @return whether the source name resolves to the requested type
   */
  boolean resolves(String tag, String pkg, String type) {
    if (tag.equals(pkg + type)) return true;
    if (!tag.equals(type)) return false;
    boolean own = imports.contains(pkg + type) || imports.contains(pkg + "*");
    boolean other = imports.stream().anyMatch(i -> i.endsWith("." + type) && !i.equals(pkg + type));
    return own && !other;
  }

  /**
   * Lists the binding declarations in source order.
   *
   * @param e XML element whose declaration is being inspected
   * @return whether the list condition holds
   */
  private boolean list(Element e) {
    return named(e, "BindingList")
        && e.getParentNode() instanceof Element p
        && FX.equals(p.getNamespaceURI())
        && p.getLocalName().equals("define")
        && p.getParentNode() == document.getDocumentElement();
  }

  /**
   * Locates the containing binding list for the given element.
   *
   * @param e XML element whose declaration is being inspected
   * @return the containing binding list for the given element
   */
  private Element bindingList(Element e) {
    Node parent = e.getParentNode();
    if (parent instanceof Element p && p.getTagName().equals("elements"))
      parent = p.getParentNode();
    return parent instanceof Element p && list(p) ? p : null;
  }

  /**
   * Identifies the source element for a binding declaration.
   *
   * @param e XML element whose declaration is being inspected
   * @param name name used for lookup or display
   * @return whether the binding condition holds
   */
  private boolean binding(Element e, String name) {
    return named(e, name) && bindingList(e) != null;
  }

  /**
   * Reads the editable attributes of a binding declaration.
   *
   * @param e XML element whose declaration is being inspected
   * @return values forming the operation's input
   */
  private Values values(Element e) {
    if (kind == Kind.REPEAT)
      return Values.repeat(
          e.getAttribute("pane"), e.getAttribute("component"), e.getAttribute("collection"));
    if (kind == Kind.COMPUTED)
      return Values.computed(
          e.getAttribute("control"), e.getAttribute("property"), e.getAttribute("method"));
    return new Values(
        e.getAttribute("control"),
        e.getAttribute("property"),
        e.getAttribute("path"),
        e.getAttribute("direction"),
        e.getAttribute("converter"));
  }

  /**
   * Checks whether the element contains nested declaration elements.
   *
   * @param e XML element whose declaration is being inspected
   * @return whether the element contains a nested element
   */
  private static boolean hasElementChildren(Element e) {
    for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling())
      if (n instanceof Element) return true;
    return false;
  }

  /**
   * Reads one binding and its editable lexical location.
   *
   * @param index zero-based position in the selection
   * @return selected record within the fixture model or source index
   */
  private Element entry(int index) {
    return entries.stream()
        .filter(e -> e.index() == index)
        .findFirst()
        .map(e -> elements.get(index))
        .orElseThrow(() -> new IllegalArgumentException("Binding selection is no longer valid"));
  }

  /**
   * Collects problems that prevent the proposed binding edit.
   *
   * @return problems that prevent the proposed binding edit
   */
  List<String> errors() {
    var errors = new ArrayList<String>();
    var ids = new HashMap<String, Integer>();
    for (var e : elements) {
      String id = e.getAttributeNS(FX, "id");
      if (!id.isEmpty()) ids.merge(id, 1, Integer::sum);
    }
    var occupied = new HashSet<String>();
    for (var e : elements)
      if (binding(e, "DirectBinding") || binding(e, "ComputedBinding")) {
        String target = e.getAttribute("control") + "." + e.getAttribute("property");
        if (!occupied.add(target)) errors.add("Duplicate binding target: " + target);
        if (!hasElementChildren(e)) {
          if (ids.getOrDefault(e.getAttribute("control"), 0) != 1)
            errors.add("Missing or ambiguous control: " + e.getAttribute("control"));
          if (e.getAttribute("property").isBlank()) errors.add("Missing property: " + target);
          if (binding(e, "ComputedBinding")
              && !e.getAttribute("method")
                  .matches("#?[\\p{javaJavaIdentifierStart}][\\p{javaJavaIdentifierPart}]*"))
            errors.add("Invalid or missing Controller method: " + target);
          if (binding(e, "DirectBinding")) {
            if (!e.getAttribute("path")
                .matches(
                    "[\\p{javaJavaIdentifierStart}][\\p{javaJavaIdentifierPart}]*(\\.[\\p{javaJavaIdentifierStart}][\\p{javaJavaIdentifierPart}]*)*"))
              errors.add("Invalid or missing Model path: " + target);
            if (!Set.of("view", "model", "both").contains(e.getAttribute("direction")))
              errors.add("Invalid or missing direction: " + target);
          }
        }
      }
    var panes = new HashSet<String>();
    for (var e : elements)
      if (binding(e, "Repeat")) {
        if (hasElementChildren(e)) continue;
        String pane = e.getAttribute("pane");
        if (!panes.add(pane)) errors.add("Duplicate Repeat pane: " + pane);
        if (ids.getOrDefault(pane, 0) != 1) errors.add("Missing or ambiguous Repeat pane: " + pane);
        if (!qualifiedName(e.getAttribute("collection")))
          errors.add("Invalid or missing Repeat collection: " + pane);
        if (!qualifiedName(e.getAttribute("component")))
          errors.add("Invalid or missing Repeat Component class: " + pane);
      }
    return List.copyOf(errors);
  }

  /**
   * Builds the XML name using the document's prefix conventions.
   *
   * @param value value supplied to the operation
   * @return whether the qualified name condition holds
   */
  private static boolean qualifiedName(String value) {
    return value.matches(
        "[\\p{javaJavaIdentifierStart}][\\p{javaJavaIdentifierPart}]*(\\.[\\p{javaJavaIdentifierStart}][\\p{javaJavaIdentifierPart}]*)*");
  }

  /**
   * Locates binding declarations that would compete for the selected target property.
   *
   * @param e XML element whose declaration is being inspected
   * @param value value supplied to the operation
   * @return whether the conflicts condition holds
   */
  private boolean conflicts(Element e, Values value) {
    if (kind == Kind.REPEAT)
      return binding(e, "Repeat") && e.getAttribute("pane").equals(value.pane());
    if (e.getAttribute("control").equals(value.control())) {
      if (kind == Kind.COMMAND)
        return binding(e, "CommandBinding")
            || ((binding(e, "DirectBinding") || binding(e, "ComputedBinding"))
                && Set.of("disable", "onAction").contains(e.getAttribute("property")));
      if (binding(e, "CommandBinding"))
        return Set.of("disable", "onAction").contains(value.property());
    }
    return (binding(e, "DirectBinding") || binding(e, "ComputedBinding"))
        && e.getAttribute("control").equals(value.control())
        && e.getAttribute("property").equals(value.property());
  }

  /**
   * Computes a source edit that deletes the selected binding declaration.
   *
   * @param index zero-based position in the selection
   * @return a source edit that deletes the selected binding declaration
   */
  List<Replacement> remove(int index) {
    Element e = entry(index);
    var t = source.tags.get(indexes.get(e));
    return List.of(new Replacement(t.start(), t.end(), ""));
  }

  /**
   * Computes lexical source replacements for the requested binding change.
   *
   * @param index zero-based position in the selection
   * @param value value supplied to the operation
   * @param replaceConflicts whether replace conflicts applies
   * @return lexical source replacements for the requested binding change
   */
  List<Replacement> write(Integer index, Values value, boolean replaceConflicts) {
    if (kind == Kind.REPEAT && value.pane().isBlank())
      throw new IllegalArgumentException("Choose a pane");
    if (kind != Kind.REPEAT
        && (value.control().isBlank() || (kind != Kind.COMMAND && value.property().isBlank())))
      throw new IllegalArgumentException("Choose a control and property");
    if (kind == Kind.COMMAND && (!qualifiedName(value.path()) || value.path().contains(".")))
      throw new IllegalArgumentException("Choose a simple Command path");
    Element original = index == null ? null : entry(index);
    if (original != null && hasElementChildren(original))
      throw new IllegalArgumentException(
          "This declaration uses nested property elements; edit it in Source.");
    var conflicts = elements.stream().filter(e -> e != original && conflicts(e, value)).toList();
    if (!conflicts.isEmpty() && !replaceConflicts)
      throw new Conflict(
          kind == Kind.REPEAT
              ? "Repeat pane " + value.pane()
              : value.control() + "." + value.property());
    var edits = new ArrayList<Replacement>();
    for (var e : conflicts) {
      var t = source.tags.get(indexes.get(e));
      edits.add(new Replacement(t.start(), t.end(), ""));
    }
    if (original != null) {
      var changed = new LinkedHashMap<String, String>();
      Map<String, String> fields =
          kind == Kind.REPEAT
              ? Map.of(
                  "pane",
                  value.pane(),
                  "component",
                  value.component(),
                  "collection",
                  value.collection())
              : kind == Kind.COMMAND
                  ? Map.of("control", value.control(), "path", value.path())
                  : kind == Kind.COMPUTED
                      ? Map.of(
                          "control",
                          value.control(),
                          "property",
                          value.property(),
                          "method",
                          value.method())
                      : Map.of(
                          "control",
                          value.control(),
                          "property",
                          value.property(),
                          "path",
                          value.path(),
                          "direction",
                          value.direction(),
                          "converter",
                          value.converter());
      for (var f : fields.entrySet())
        if (!original.getAttribute(f.getKey()).equals(f.getValue()))
          changed.put(
              f.getKey(),
              f.getValue().isEmpty() && f.getKey().equals("converter") ? null : f.getValue());
      edits.addAll(source.attributes(index, changed));
    } else {
      String node =
          "<"
              + PACKAGE
              + kind.element()
              + " control=\""
              + XmlSource.escape(value.control(), '"')
              + "\" property=\""
              + XmlSource.escape(value.property(), '"')
              + "\"";
      if (kind == Kind.REPEAT)
        node =
            "<"
                + PACKAGE
                + kind.element()
                + " pane=\""
                + XmlSource.escape(value.pane(), '"')
                + "\" component=\""
                + XmlSource.escape(value.component(), '"')
                + "\" collection=\""
                + XmlSource.escape(value.collection(), '"')
                + "\"";
      else if (kind == Kind.COMMAND)
        node =
            "<"
                + PACKAGE
                + "CommandBinding control=\""
                + XmlSource.escape(value.control(), '"')
                + "\" path=\""
                + XmlSource.escape(value.path(), '"')
                + "\"";
      else if (kind == Kind.COMPUTED)
        node += " method=\"" + XmlSource.escape(value.method(), '"') + "\"";
      else
        node +=
            " path=\""
                + XmlSource.escape(value.path(), '"')
                + "\" direction=\""
                + XmlSource.escape(value.direction(), '"')
                + "\""
                + (value.converter().isEmpty()
                    ? ""
                    : " converter=\"" + XmlSource.escape(value.converter(), '"') + "\"");
      node += "/>";
      var lists = elements.stream().filter(this::list).toList();
      if (!lists.isEmpty()) {
        Element container = lists.getFirst();
        for (Node n = container.getFirstChild(); n != null; n = n.getNextSibling())
          if (n instanceof Element e && e.getTagName().equals("elements")) {
            container = e;
            break;
          }
        edits.add(append(container, node, ""));
      } else {
        String body =
            "<"
                + PACKAGE
                + "BindingList>"
                + newline()
                + "  "
                + node
                + newline()
                + "</"
                + PACKAGE
                + "BindingList>";
        Element root = document.getDocumentElement();
        Element define =
            elements.stream()
                .filter(
                    e ->
                        FX.equals(e.getNamespaceURI())
                            && e.getLocalName().equals("define")
                            && e.getParentNode() == root)
                .findFirst()
                .orElse(null);
        if (define != null) edits.add(append(define, body, ""));
        else {
          String prefix = root.lookupPrefix(FX), attribute = "";
          if (prefix == null) {
            prefix = "fx";
            int suffix = 1;
            while (root.lookupNamespaceURI(prefix) != null) prefix = "fx" + (suffix++);
            attribute = " xmlns:" + prefix + "=\"" + FX + "\"";
          }
          body =
              "<" + prefix + ":define>" + newline() + body + newline() + "</" + prefix + ":define>";
          var tag = source.tags.get(indexes.get(root));
          if (!attribute.isEmpty() && !tag.selfClosing())
            edits.add(new Replacement(tag.insert(), tag.insert(), attribute));
          edits.add(append(root, body, tag.selfClosing() ? attribute : ""));
        }
      }
    }
    return List.copyOf(edits);
  }

  /**
   * Determines the newline representation for inserted source.
   *
   * @return the newline representation for inserted source
   */
  private String newline() {
    return text.contains("\r\n") ? "\r\n" : "\n";
  }

  /**
   * Computes where to insert the new declaration in its existing container.
   *
   * @param container enclosing node or property that owns the content
   * @param child element below the selected container
   * @param attributes declared attributes available for inspection
   * @return where to insert the new declaration in its existing container
   */
  Replacement append(Element container, String child, String attributes) {
    var t = source.tags.get(indexes.get(container));
    String eol = newline();
    if (t.selfClosing())
      return new Replacement(
          t.insert(),
          t.openEnd(),
          attributes + ">" + eol + child + eol + "</" + container.getTagName() + ">");
    int line = text.lastIndexOf('\n', t.closeStart() - 1) + 1;
    String indent = text.substring(line, t.closeStart());
    if (indent.isBlank()) {
      // Keep the closing tag on its indented line. Blank lines with spaces can trigger
      // IntelliJ's strip-trailing-whitespace edit on the next automatic save.
      return new Replacement(line, line, indent + "    " + child + eol);
    }
    return new Replacement(t.closeStart(), t.closeStart(), eol + child + eol);
  }
}
