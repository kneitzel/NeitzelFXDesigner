package de.neitzel.fxdesigner.kit;

import de.neitzel.fxdesigner.contracts.EditBatch.Replacement;
import java.util.*;
import javafx.scene.layout.*;
import org.w3c.dom.*;

/**
 * Visual form operations use ranges from the current source so bindings keep their original text.
 */
final class FormDocument {
  /** Viewer reference identifier {@code HtmlViewer reference}. */
  static final String VIEWER_REFERENCE = "HtmlViewer reference";
  /** Media button identifier {@code HtmlMediaButton}. */
  private static final String MEDIA_BUTTON = "HtmlMediaButton";
  /** Types retained for form document. */
  static final Map<String, String> TYPES = new TreeMap<>();

  static {
    register(
        "javafx.scene.control",
        "Label TextField TextArea PasswordField Button CheckBox ComboBox ToolBar Tab TabPane"
            + " ScrollPane SplitPane MenuItem ContextMenu");
    register(
        "javafx.scene.layout",
        "GridPane VBox HBox StackPane AnchorPane FlowPane TilePane Pane BorderPane");
    register(
        "de.neitzel.fx.control",
        "StatusBar ToolBarPane AutoCompleteTextField TagChip NonNegativeIntegerSpinner HtmlViewer");
    register("de.neitzel.archiver.ui", MEDIA_BUTTON);
    register("de.neitzel.fx.view", "DataGrid Table");
    register("de.neitzel.fx.docking", "DockPane");
  }

  /**
   * Registers each supported simple type name under its Java package.
   *
   * @param pkg Java package used to qualify the type name
   * @param names names admitted or referenced by the declaration
   */
  private static void register(String pkg, String names) {
    for (String name : names.split(" ")) TYPES.put(name, pkg + "." + name);
  }

  /**
   * Item for form document carrying index, type and ID.
   *
   * @param index zero-based position in the selection
   * @param type declared type or category
   * @param id identifier used to locate the requested entry
   */
  record Item(int index, String type, String id) {
    /**
     * Formats this entry for display by the host.
     *
     * @return formatted text
     */
    public String toString() {
      return type + (id.isEmpty() ? " [" + index + "]" : " #" + id);
    }
  }

  /**
   * Slot for form document carrying owner and property.
   *
   * @param owner object responsible for the associated state
   * @param property property addressed on the selected object
   */
  record Slot(Item owner, String property) {
    /**
     * Formats this entry for display by the host.
     *
     * @return formatted text
     */
    public String toString() {
      return owner + " / " + property;
    }
  }

  /**
   * Edit for form document carrying source, changes and select ID.
   *
   * @param source FXML source containing the declaration
   * @param changes changes in declaration order
   * @param selectId FXML ID to select after committing the change
   */
  record Edit(String source, List<Replacement> changes, String selectId) {}

  /**
   * Field for form document carrying name, type and fallback.
   *
   * @param name name used for lookup or display
   * @param type declared type or category
   * @param fallback value used when no explicit declaration is present
   * @param editable whether the source permits edits
   */
  record Field(String name, String type, String fallback, boolean editable) {
    /**
     * Determines which form properties can participate in bindings.
     *
     * @return whether the bindable condition holds
     */
    boolean bindable() {
      return type.equals("ObservableList<String>")
          || editable
              && !name.equals("dismissText")
              && Set.of("Integer", "String", "Boolean", "Number", "CSS", "Insets").contains(type);
    }

    /**
     * Formats this entry for display by the host.
     *
     * @return name used for lookup or display
     */
    public String toString() {
      return name;
    }
  }

  /** FXML source to inspect or edit. */
  private final BindingDocument xml;
  /** Items retained for form document. */
  final List<Item> items = new ArrayList<>();
  /** Slots retained for form document. */
  final List<Slot> slots = new ArrayList<>();
  /** Imports retained for form document. */
  private final Map<String, String> imports = new HashMap<>();
  /** Packages retained for form document. */
  private final Set<String> packages = new HashSet<>();
  /** Ids retained for form document. */
  /** Duplicate ids retained for form document. */
  private final Set<String> ids = new HashSet<>(), duplicateIds = new HashSet<>();

  /**
   * Creates form document from text.
   *
   * @param text text to read or replace
   * @throws Exception if the supplied state cannot be initialized
   */
  FormDocument(String text) throws Exception {
    this(new BindingDocument(text));
  }

  /**
   * Initializes form document with XML.
   *
   * @param xml FXML source to inspect or edit
   */
  FormDocument(BindingDocument xml) {
    this.xml = xml;
    for (Node n = xml.document.getFirstChild(); n != null; n = n.getNextSibling()) {
      if (n instanceof ProcessingInstruction pi && pi.getTarget().equals("import")) {
        String type = pi.getData().trim();
        if (type.endsWith(".*")) packages.add(type.substring(0, type.length() - 2));
        else imports.put(simple(type), type);
      }
    }
    for (int i = 0; i < xml.elements.size(); i++) {
      var e = xml.elements.get(i);
      String id = e.getAttributeNS(BindingDocument.FX, "id");
      if (!id.isEmpty() && !ids.add(id)) duplicateIds.add(id);
      String tag = e.getTagName();
      if (BindingDocument.FX.equals(e.getNamespaceURI()) && e.getLocalName().equals("root"))
        tag = e.getAttribute("type");
      String type = simple(tag);
      if (!TYPES.containsKey(type) || !resolves(tag, TYPES.get(type)) || inDefinition(e)) continue;
      var item = new Item(i, type, id);
      items.add(item);
      for (String property : childLists(type)) slots.add(new Slot(item, property));
    }
  }

  /**
   * Lists controls supported by the source-backed form palette.
   *
   * @return controls supported by the source-backed form palette
   */
  List<String> palette() {
    boolean mediaButtonInDocument = items.stream().anyMatch(i -> i.type().equals(MEDIA_BUTTON));
    return TYPES.keySet().stream()
        .filter(type -> !type.equals("ContextMenu"))
        .filter(
            type ->
                !type.equals(MEDIA_BUTTON)
                    || mediaButtonInDocument
                    || resolves(MEDIA_BUTTON, TYPES.get(MEDIA_BUTTON)))
        .toList();
  }

  /**
   * Lists source IDs available as viewer-reference targets.
   *
   * @param item item selected in the current hierarchy
   * @return source IDs available as viewer-reference targets
   */
  List<String> viewerTargets(Item item) {
    var owner = element(item);
    return xml.elements.subList(0, item.index()).stream()
        .filter(
            e ->
                isViewer(e)
                    && (e.compareDocumentPosition(owner) & Node.DOCUMENT_POSITION_CONTAINED_BY)
                        == 0)
        .map(e -> e.getAttributeNS(BindingDocument.FX, "id"))
        .filter(id -> !id.isEmpty() && !duplicateIds.contains(id))
        .map(id -> "$" + id)
        .toList();
  }

  /**
   * Tests whether the element declares a viewer supported by the form editor.
   *
   * @param e XML element whose declaration is being inspected
   * @return whether the declaration denotes a viewer component
   */
  private boolean isViewer(Element e) {
    String tag =
        BindingDocument.FX.equals(e.getNamespaceURI()) && "root".equals(e.getLocalName())
            ? e.getAttribute("type")
            : e.getTagName();
    return resolves(tag, TYPES.get("HtmlViewer"));
  }

  /**
   * Finds unresolved viewer references in the source.
   *
   * @return diagnostics for unresolved viewer references
   */
  List<String> viewerReferenceErrors() {
    var errors = new ArrayList<String>();
    for (var item : items) {
      if (!item.type().equals(MEDIA_BUTTON)) continue;
      String value = element(item).getAttribute("viewer");
      if (!value.isEmpty() && !value.startsWith("${") && !viewerTargets(item).contains(value))
        errors.add(viewerReferenceError(value));
    }
    return errors;
  }

  /**
   * Explains a viewer reference that cannot be resolved.
   *
   * @param value value supplied to the operation
   * @return explanation of the broken viewer reference, or an empty string when valid
   */
  private static String viewerReferenceError(String value) {
    return "HtmlMediaButton.viewer requires a unique HtmlViewer fx:id declared before the button: "
        + value;
  }

  /**
   * Checks resolution of a source tag against a known form type.
   *
   * @param tag XML element name used to identify the declaration
   * @param type declared type or category
   * @return whether the source name resolves to the requested type
   */
  private boolean resolves(String tag, String type) {
    if (tag.contains(".")) return tag.equals(type);
    if (imports.containsKey(tag)) return type.equals(imports.get(tag));
    return packages.contains(type.substring(0, type.lastIndexOf('.')));
  }

  /**
   * Extracts the unqualified type name of a form control.
   *
   * @param type declared type or category
   * @return unqualified type or declaration name
   */
  private static String simple(String type) {
    return type.substring(type.lastIndexOf('.') + 1);
  }

  /**
   * Checks whether a declaration is located under an FXML definition.
   *
   * @param e XML element whose declaration is being inspected
   * @return whether the in definition condition holds
   */
  private static boolean inDefinition(Element e) {
    for (Node n = e; n instanceof Element parent; n = n.getParentNode())
      if (BindingDocument.FX.equals(parent.getNamespaceURI())
          && parent.getLocalName().equals("define")) return true;
    return false;
  }

  /**
   * Identifies the list-valued child slots of a source element.
   *
   * @param type declared type or category
   * @return the list-valued child slots of a source element
   */
  private static List<String> childLists(String type) {
    return switch (type) {
      case "GridPane", "HBox", "VBox", "StackPane", "Pane", "AnchorPane", "FlowPane", "TilePane" ->
          List.of("children");
      case "TabPane" -> List.of("tabs");
      case "Tab", "ScrollPane" -> List.of("content");
      case "BorderPane" -> List.of("center", "top", "bottom", "left", "right");
      case "ContextMenu", "SplitPane", "ToolBarPane", "ToolBar" -> List.of("items");
      case "StatusBar" -> List.of("leftItems", "rightItems");
      default -> List.of();
    };
  }

  /**
   * Collects the child elements that form editable items.
   *
   * @param parent enclosing element or owner from which lookup begins
   * @return the child elements that form editable items
   */
  private static List<Element> children(Element parent) {
    var result = new ArrayList<Element>();
    for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling())
      if (n instanceof Element e) result.add(e);
    return result;
  }

  /**
   * Locates the declaration of an item's selected property.
   *
   * @param owner object responsible for the associated state
   * @param name name used for lookup or display
   * @return property addressed on the selected object
   */
  private static Element property(Element owner, String name) {
    var matches = children(owner).stream().filter(e -> e.getTagName().equals(name)).toList();
    if (matches.size() > 1)
      throw new IllegalArgumentException("Multiple " + name + " properties; edit in Source.");
    return matches.isEmpty() ? null : matches.getFirst();
  }

  /**
   * Locates the form item that owns a destination slot.
   *
   * @param slot destination property receiving a source item
   * @return object responsible for the associated state
   */
  private Element owner(Slot slot) {
    if (slot == null || !slots.contains(slot))
      throw new IllegalArgumentException("Choose a destination child list.");
    return element(slot.owner());
  }

  /**
   * Resolves an indexed item back to its source element.
   *
   * @param item item selected in the current hierarchy
   * @return element being inspected
   */
  private Element element(Item item) {
    if (item == null || !items.contains(item))
      throw new IllegalArgumentException("Select a control in the form.");
    return xml.elements.get(item.index());
  }

  /**
   * Builds or locates the markup for the selected form item.
   *
   * @param e XML element whose declaration is being inspected
   * @return XML element name used to identify the declaration
   */
  private XmlSource.Tag tag(Element e) {
    return xml.source.tags.get(xml.elements.indexOf(e));
  }

  /**
   * Extracts the source range belonging to the form element.
   *
   * @param e XML element whose declaration is being inspected
   * @return original XML text covering the selected declaration
   */
  private String fragment(Element e) {
    var t = tag(e);
    return xml.text.substring(t.start(), t.end());
  }

  /**
   * Creates a revision-relative change for the selected form operation.
   *
   * @param edits ordered source replacements for one host undo command
   * @param id identifier used to locate the requested entry
   * @return change to submit to the source owner
   */
  private Edit edit(List<Replacement> edits, String id) {
    return new Edit(xml.text, List.copyOf(edits), id);
  }

  /**
   * Allocates an identifier that does not collide with existing FXML IDs.
   *
   * @param type declared type or category
   * @return identifier that does not collide with existing declarations
   */
  private String fresh(String type) {
    String base = java.beans.Introspector.decapitalize(type), id = base;
    for (int suffix = 2; ids.contains(id); suffix++) id = base + suffix;
    return id;
  }

  /**
   * Resolves the namespace prefix used for FXML attributes.
   *
   * @param e XML element whose declaration is being inspected
   * @return FXML namespace prefix used by this document
   */
  private String fxPrefix(Element e) {
    String prefix = e.lookupPrefix(BindingDocument.FX);
    if (prefix != null) return prefix;
    prefix = "fx";
    for (int i = 2; e.lookupNamespaceURI(prefix) != null; i++) prefix = "fx" + i;
    return prefix;
  }

  /**
   * Locates the namespace declaration required for new FXML attributes.
   *
   * @param e XML element whose declaration is being inspected
   * @param prefix prefix used when constructing or resolving names
   * @return the namespace declaration required for new FXML attributes
   */
  private String namespace(Element e, String prefix) {
    return e.lookupNamespaceURI(prefix) == null
        ? " xmlns:" + prefix + "=\"" + BindingDocument.FX + "\""
        : "";
  }

  /**
   * Lists the current contents of a destination slot.
   *
   * @param slot destination property receiving a source item
   * @return the current contents of a destination slot
   */
  private List<Element> members(Slot slot) {
    Element host = owner(slot), list = property(host, slot.property());
    if (list == null
        && (slot.owner().type().equals("StatusBar") || slot.owner().type().equals("BorderPane")))
      return List.of();
    return children(list == null ? host : list).stream().filter(FormDocument::instance).toList();
  }

  /**
   * Checks which known form type is represented by the element.
   *
   * @param child element below the selected container
   * @return whether the instance condition holds
   */
  private static boolean instance(Element child) {
    if (BindingDocument.FX.equals(child.getNamespaceURI()))
      return Set.of("include", "reference", "copy").contains(child.getLocalName());
    return Character.isUpperCase(simple(child.getTagName()).charAt(0));
  }

  /**
   * Determines whether the destination slot accepts a single child.
   *
   * @param slot destination property receiving a source item
   * @return whether the single condition holds
   */
  private static boolean single(Slot slot) {
    return slot.property().equals("content") || slot.owner().type().equals("BorderPane");
  }

  /**
   * Describes the insertion destination and its accepted children.
   *
   * @param slot destination property receiving a source item
   * @return description of the selected insertion target
   */
  String destinationInfo(Slot slot) {
    if (slot == null || !single(slot)) return "";
    var host = owner(slot);
    if (host.hasAttribute(slot.property())) return "Single place · supplied by an FXML attribute.";
    var children = members(slot);
    if (!children.isEmpty()) {
      var child = children.getFirst();
      boolean movable = items.stream().anyMatch(item -> element(item) == child);
      return "Single place · occupied by "
          + child.getTagName()
          + (movable
              ? ". Move that child to a free destination first."
              : ". Choose another destination or edit this place in Source.");
    }
    var wrapper = property(host, slot.property());
    if (wrapper != null && (!children(wrapper).isEmpty() || !wrapper.getTextContent().isBlank()))
      return "Single place · supplied by FXML content. Review this place in Source.";
    return "Single place · empty";
  }

  /**
   * Checks whether the destination slot accepts the candidate child.
   *
   * @param type declared type or category
   * @param slot destination property receiving a source item
   * @param moving source item being moved to a new slot
   */
  private void accept(String type, Slot slot, Element moving) {
    if (type.equals("ContextMenu"))
      throw new IllegalArgumentException("A ContextMenu belongs to its owning control.");
    if (type.equals("MenuItem") != slot.owner().type().equals("ContextMenu"))
      throw new IllegalArgumentException(
          "A ContextMenu accepts MenuItems. Other destinations accept controls.");
    if (type.equals("Tab") != slot.property().equals("tabs"))
      throw new IllegalArgumentException(
          slot.property().equals("tabs")
              ? "TabPane.tabs accepts Tab only."
              : "A Tab belongs in TabPane.tabs. This destination accepts Nodes.");
    if (owner(slot).hasAttribute(slot.property()))
      throw new IllegalArgumentException("This destination is supplied by an FXML attribute.");
    var wrapper = property(owner(slot), slot.property());
    if (single(slot)
        && (members(slot).stream().anyMatch(e -> e != moving)
            || wrapper != null
                && members(slot).isEmpty()
                && (!wrapper.getTextContent().isBlank() || !children(wrapper).isEmpty())))
      throw new IllegalArgumentException("Occupied: " + slot + ". " + destinationInfo(slot));
  }

  /**
   * Measures the number of items in the selected destination.
   *
   * @param slot destination property receiving a source item
   * @return requested extent or number of entries
   */
  int size(Slot slot) {
    return members(slot).size();
  }

  /**
   * Creates the lexical edit for inserting content in a slot.
   *
   * @param slot destination property receiving a source item
   * @param position insertion position within the destination
   * @param snippet FXML fragment to insert into the source
   * @return source offset for insertion
   */
  private Replacement insert(Slot slot, int position, String snippet) {
    var owner = owner(slot);
    var members = members(slot);
    if (position < 0 || position > members.size())
      throw new IllegalArgumentException("Position must be between 0 and " + members.size());
    if (position < members.size()) {
      int start = tag(members.get(position)).start();
      return new Replacement(start, start, snippet + "\n");
    }
    var container = property(owner, slot.property());
    if (container != null) return xml.append(container, snippet, "");
    if ((single(slot) && members.isEmpty())
        || slot.owner().type().equals("StatusBar")
        || slot.owner().type().equals("ContextMenu")
        || (slot.owner().type().equals("ToolBarPane") && members.isEmpty()))
      snippet = "<" + slot.property() + ">" + snippet + "</" + slot.property() + ">";
    return xml.append(owner, snippet, "");
  }

  /**
   * A native autosave can strip trailing whitespace between selection and apply.
   *
   * @param edit change to submit to the source owner
   * @param current state observed at the time of the operation
   * @return matching replacement entries for form document
   */
  static List<Replacement> forCurrentText(Edit edit, String current) {
    if (edit.source().equals(current)) return edit.changes();
    var normalized = new StringBuilder();
    int[] offsets = new int[edit.source().length() + 1];
    var stripped = java.util.regex.Pattern.compile("(?m)[ \t]+$").matcher(edit.source());
    int start = 0;
    while (stripped.find()) {
      for (int i = start; i < stripped.start(); i++) {
        offsets[i] = normalized.length();
        normalized.append(edit.source().charAt(i));
      }
      Arrays.fill(offsets, stripped.start(), stripped.end(), normalized.length());
      start = stripped.end();
    }
    for (int i = start; i < edit.source().length(); i++) {
      offsets[i] = normalized.length();
      normalized.append(edit.source().charAt(i));
    }
    offsets[edit.source().length()] = normalized.length();
    if (!current.contentEquals(normalized))
      throw new ConcurrentModificationException("Form changed; select the control again.");
    return edit.changes().stream()
        .map(r -> new Replacement(offsets[r.start()], offsets[r.end()], r.text()))
        .toList();
  }

  /**
   * Builds the source replacements for adding a palette item.
   *
   * @param type declared type or category
   * @param slot destination property receiving a source item
   * @param at position at which the source change begins
   * @return the source replacements for adding a palette item
   */
  Edit add(String type, Slot slot, int at) {
    var host = owner(slot);
    if (!palette().contains(type)) throw new IllegalArgumentException("Choose a palette control.");
    accept(type, slot, null);
    String id = fresh(type), prefix = fxPrefix(host), qualified = TYPES.get(type);
    var edits = new ArrayList<Replacement>();
    String tagName = type;
    if (!resolves(type, qualified)) {
      if (imports.containsKey(type)) tagName = qualified;
      else {
        int start = tag(xml.document.getDocumentElement()).start();
        edits.add(new Replacement(start, start, "<?import " + qualified + "?>\n"));
      }
    }
    String extra =
        type.equals("Label")
                || type.equals("Button")
                || type.equals("MenuItem")
                || type.equals("TagChip")
                || type.equals("Tab")
            ? " text=\"" + type + "\""
            : "";
    if (slot.owner().type().equals("GridPane")) {
      int row = 0;
      for (var sibling : members(slot)) {
        try {
          row =
              Math.max(
                  row,
                  Math.addExact(
                      Integer.parseInt(
                          sibling.getAttribute("GridPane.rowIndex").isEmpty()
                              ? "0"
                              : sibling.getAttribute("GridPane.rowIndex")),
                      1));
        } catch (NumberFormatException ignored) {
          /* Dynamic constraints remain verbatim. */
        }
      }
      String grid =
          resolves("GridPane", TYPES.get("GridPane")) ? "GridPane" : TYPES.get("GridPane");
      extra += " " + grid + ".rowIndex=\"" + row + "\"";
    }
    edits.add(
        insert(
            slot,
            at,
            "<"
                + tagName
                + namespace(host, prefix)
                + " "
                + prefix
                + ":id=\""
                + id
                + "\""
                + extra
                + "/>"));
    return edit(edits, id);
  }

  /**
   * Computes a move while preserving the item's original XML.
   *
   * @param item item selected in the current hierarchy
   * @param slot destination property receiving a source item
   * @param at position at which the source change begins
   * @return a move while preserving the item's original XML
   */
  Edit move(Item item, Slot slot, int at) {
    Element source = element(item), host = owner(slot);
    if (slots.stream().noneMatch(s -> members(s).contains(source)))
      throw new IllegalArgumentException("Only a child in a supported list can be moved.");
    for (Node n = host; n != null; n = n.getParentNode())
      if (n == source) throw new IllegalArgumentException("Cannot move a control into itself.");
    accept(item.type(), slot, source);
    var current = members(slot);
    int old = current.indexOf(source);
    if (old >= 0 && (at == old || at == old + 1)) return edit(List.of(), item.id());
    var removed = tag(source);
    String body = fragment(source);
    // Moving across a locally declared namespace must preserve its interpretation.
    for (Node n = source.getParentNode(); n instanceof Element ancestor; n = n.getParentNode())
      for (int i = 0; i < ancestor.getAttributes().getLength(); i++) {
        var attr = ancestor.getAttributes().item(i);
        if (javax.xml.XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals(attr.getNamespaceURI())) {
          String prefix = attr.getNodeName().equals("xmlns") ? null : attr.getLocalName();
          if (!Objects.equals(host.lookupNamespaceURI(prefix), source.lookupNamespaceURI(prefix)))
            throw new IllegalArgumentException(
                "Destination namespace differs; move this control in Source.");
        }
      }
    return edit(
        List.of(new Replacement(removed.start(), removed.end(), ""), insert(slot, at, body)),
        item.id());
  }

  /**
   * Lists editable fields for the specified component type.
   *
   * @param item item selected in the current hierarchy
   * @return field declarations included in the current operation
   */
  List<Field> fields(Item item) {
    var e = element(item);
    var fields = new LinkedHashMap<String, Field>();
    if (item.type().equals("ContextMenu")) return withSourceFields(e, fields);
    if (item.type().equals("MenuItem")) {
      field(fields, "text", "String", "");
      field(fields, "disable", "Boolean", "false");
      field(fields, "visible", "Boolean", "true");
      field(fields, "onAction", "Event handler", "");
      return withSourceFields(e, fields);
    }
    if (item.type().equals("Tab")) {
      field(fields, "text", "String", "");
      field(fields, "closable", "Boolean", "true");
      field(fields, "disable", "Boolean", "false");
      field(fields, "style", "CSS", "");
      field(fields, "styleClass", "CSS classes", "tab");
      return withSourceFields(e, fields);
    }
    field(fields, "accessibleText", "String", "");
    if (Set.of("TextField", "PasswordField", "AutoCompleteTextField").contains(item.type()))
      field(fields, "prefColumnCount", "Integer", "12");
    if (Set.of(
            "TextField", "PasswordField", "AutoCompleteTextField", "Button", "CheckBox", "ComboBox")
        .contains(item.type())) field(fields, "onAction", "Event handler", "");
    field(fields, "styleClass", "CSS classes", "control default");
    field(fields, "padding", "Insets", item.type().equals("StatusBar") ? "4 8 4 8" : "0");
    field(fields, "style", "CSS", "");
    for (String dimension :
        List.of("minWidth", "maxWidth", "minHeight", "maxHeight", "prefWidth", "prefHeight"))
      field(fields, dimension, "Number", "-1");
    field(fields, "disable", "Boolean", "false");
    field(fields, "visible", "Boolean", "true");
    if (Set.of(
            "Label",
            "Button",
            "CheckBox",
            "TagChip",
            "TextField",
            "TextArea",
            "PasswordField",
            "AutoCompleteTextField")
        .contains(item.type())) field(fields, "text", "String", "");
    if (Set.of("TextField", "TextArea", "PasswordField", "AutoCompleteTextField", "ComboBox")
        .contains(item.type())) field(fields, "promptText", "String", "");
    if (item.type().equals("NonNegativeIntegerSpinner")) {
      field(fields, "minimum", "Constructor integer", "0");
      field(fields, "maximum", "Constructor integer", Integer.toString(Integer.MAX_VALUE));
      field(fields, "initialValue", "Constructor integer", "0");
      field(fields, "number", "Integer", "initialValue");
    }
    if (item.type().equals("AutoCompleteTextField")) {
      field(fields, "suggestions", "String list", "");
      fields.put(
          "suggestionsSource",
          new Field("suggestionsSource", "ObservableList<String>", "fixed suggestions", false));
    }
    if (item.type().equals("TagChip")) {
      field(fields, "removable", "Boolean", "false");
      field(fields, "onRemove", "Event handler", "");
    }
    if (item.type().equals("ToolBarPane")) {
      field(fields, "dismissible", "Boolean", "false");
      field(fields, "dismissText", "String", "Close toolbar");
      field(fields, "onDismiss", "Event handler", "");
    }
    if (Set.of("TextField", "TextArea", "AutoCompleteTextField", "PasswordField")
        .contains(item.type())) field(fields, "editable", "Boolean", "true");
    if (Set.of("Label", "Button", "CheckBox", "TextArea").contains(item.type()))
      field(fields, "wrapText", "Boolean", "false");
    if (item.type().equals(MEDIA_BUTTON)) field(fields, "viewer", VIEWER_REFERENCE, "none");
    if (item.type().equals("HtmlViewer")) {
      field(fields, "html", "String", "");
      field(fields, "mediaButtonVisible", "Boolean", "true");
      field(fields, "mediaLoadText", "String", "Load external media");
      field(fields, "mediaReloadText", "String", "Reload external media");
      field(
          fields,
          "mediaTooltipText",
          "String",
          "Loads external images for this viewer only and contacts their servers.");
      field(
          fields, "noExternalMediaText", "String", "No resolvable external image addresses found.");
    }
    if (item.type().equals("GridPane")) {
      field(fields, "hgap", "Number", "0");
      field(fields, "vgap", "Number", "0");
    }
    if (item.type().equals("HBox") || item.type().equals("VBox"))
      field(fields, "spacing", "Number", "0");
    if (slots.stream().anyMatch(s -> s.owner.type.equals("GridPane") && members(s).contains(e))) {
      for (String name : List.of("rowIndex", "columnIndex", "rowSpan", "columnSpan"))
        field(fields, "GridPane." + name, "Layout integer", name.endsWith("Span") ? "1" : "0");
      for (String name : List.of("hgrow", "vgrow"))
        field(fields, "GridPane." + name, "Priority", "unset");
    }
    for (String name : List.of("width", "height"))
      fields.put(name, new Field(name, "Number", "layout", false));
    return withSourceFields(e, fields);
  }

  /**
   * Includes properties declared explicitly on the source element.
   *
   * @param e XML element whose declaration is being inspected
   * @param fields field declarations included in the current operation
   * @return matching field entries for form document
   */
  private static List<Field> withSourceFields(Element e, Map<String, Field> fields) {
    for (int i = 0; i < e.getAttributes().getLength(); i++) {
      var a = e.getAttributes().item(i);
      if (a.getNamespaceURI() == null)
        fields.putIfAbsent(a.getNodeName(), new Field(a.getNodeName(), "FXML", "source", false));
    }
    return List.copyOf(fields.values());
  }

  /**
   * Registers an editable property and its default value.
   *
   * @param fields field declarations included in the current operation
   * @param name name used for lookup or display
   * @param type declared type or category
   * @param fallback value used when no explicit declaration is present
   */
  private static void field(Map<String, Field> fields, String name, String type, String fallback) {
    fields.put(name, new Field(name, type, fallback, true));
  }

  /**
   * Reads the source value of the selected field.
   *
   * @param item item selected in the current hierarchy
   * @param field field addressed by the declaration
   * @return the source value of the selected field
   */
  String value(Item item, Field field) {
    var e = element(item);
    if (e.hasAttribute(field.name())) return e.getAttribute(field.name());
    var nested = property(e, field.name());
    if (nested == null) return "";
    var values = children(nested);
    if (field.name().equals("suggestions"))
      return String.join(
          "\n", values.stream().map(v -> v.getAttributeNS(BindingDocument.FX, "value")).toList());
    if (field.name().equals("padding") && values.size() == 1) {
      var insets = values.getFirst();
      return String.join(
          " ",
          List.of("top", "right", "bottom", "left").stream()
              .map(p -> insets.hasAttribute(p) ? insets.getAttribute(p) : "0")
              .toList());
    }
    return nested.getTextContent();
  }

  /**
   * Computes the source replacement for an edited form property.
   *
   * @param item item selected in the current hierarchy
   * @param field field addressed by the declaration
   * @param input data presented for parsing or validation
   * @param reset whether reset applies
   * @return the source replacement for an edited form property
   */
  Edit set(Item item, Field field, String input, boolean reset) {
    Element e = element(item);
    if (field == null || !fields(item).contains(field) || !field.editable())
      throw new IllegalArgumentException("Choose a writable property.");
    String name = field.name();
    var nested = property(e, name);
    if (nested != null && !Set.of("padding", "suggestions").contains(name))
      throw new IllegalArgumentException("This property contains nested FXML. Edit it in Source.");
    if (name.equals("padding") || name.equals("suggestions")) {
      if (nested != null) {
        for (var child : children(nested)) {
          String expected = name.equals("padding") ? "javafx.geometry.Insets" : "java.lang.String";
          if (!(resolves(child.getTagName(), expected)
                  || child.getTagName().equals("String")
                      && expected.equals("java.lang.String")
                      && !imports.containsKey("String"))
              || !children(child).isEmpty())
            throw new IllegalArgumentException("Complex property value; edit it in Source.");
          for (int i = 0; i < child.getAttributes().getLength(); i++) {
            Node a = child.getAttributes().item(i);
            if (!(name.equals("padding")
                    && Set.of("top", "left", "right", "bottom").contains(a.getNodeName())
                || name.equals("suggestions")
                    && BindingDocument.FX.equals(a.getNamespaceURI())
                    && "value".equals(a.getLocalName())))
              throw new IllegalArgumentException("Annotated property value; edit it in Source.");
          }
        }
        if (fragment(nested).contains("<!--"))
          throw new IllegalArgumentException("Property contains a comment; edit it in Source.");
      }
      var edits = new ArrayList<Replacement>();
      if (e.hasAttribute(name))
        edits.addAll(xml.source.attributes(item.index(), Collections.singletonMap(name, null)));
      String snippet = "";
      if (!reset) {
        if (name.equals("padding")) {
          var parts = input.strip().split("[,\\s]+");
          if (parts.length != 1 && parts.length != 4)
            throw new IllegalArgumentException("Enter one inset or top right bottom left.");
          var attrs = new StringBuilder();
          int i = 0;
          for (String side : List.of("top", "right", "bottom", "left")) {
            double v = Double.parseDouble(parts.length == 1 ? parts[0] : parts[i++]);
            if (!Double.isFinite(v)) throw new IllegalArgumentException("Insets must be finite.");
            attrs.append(" ").append(side).append("=\"").append(v).append("\"");
          }
          snippet = "<padding><javafx.geometry.Insets" + attrs + "/></padding>";
        } else {
          String prefix = fxPrefix(e);
          var values = new StringBuilder("<suggestions" + namespace(e, prefix) + ">");
          for (String suggestion : input.lines().toList())
            values
                .append("<java.lang.String ")
                .append(prefix)
                .append(":value=\"")
                .append(XmlSource.escape(suggestion, '"'))
                .append("\"/>");
          snippet = values.append("</suggestions>").toString();
        }
      }
      if (nested != null)
        edits.add(new Replacement(tag(nested).start(), tag(nested).end(), snippet));
      else if (!reset) edits.add(xml.append(e, snippet, ""));
      return edit(edits, item.id());
    }
    if (!reset) {
      switch (field.type()) {
        case VIEWER_REFERENCE -> {
          if (!viewerTargets(item).contains(input))
            throw new IllegalArgumentException(viewerReferenceError(input));
        }
        case "Boolean" -> {
          if (!Set.of("true", "false").contains(input))
            throw new IllegalArgumentException("Choose true or false.");
        }
        case "Number" -> {
          if (!Double.isFinite(Double.parseDouble(input)))
            throw new IllegalArgumentException("Enter a finite number.");
        }
        case "Integer", "Constructor integer", "Layout integer" -> {
          if (Integer.parseInt(input) < (name.endsWith("Span") ? 1 : 0))
            throw new IllegalArgumentException("Value outside the supported range.");
        }
        case "Priority" -> Priority.valueOf(input);
        case "Event handler" -> {
          if (!input.matches("#[\\p{javaJavaIdentifierStart}][\\p{javaJavaIdentifierPart}]*"))
            throw new IllegalArgumentException("Use #controllerMethod.");
        }
        default -> {}
      }
    }
    if (item.type().equals("NonNegativeIntegerSpinner")
        && Set.of("minimum", "maximum", "initialValue", "number").contains(name)) {
      var limits = new HashMap<String, Integer>();
      for (var f : fields(item))
        if (f.type().equals("Constructor integer")) {
          String current = value(item, f);
          if (name.equals(f.name())) current = reset ? "" : input;
          limits.put(f.name(), Integer.parseInt(current.isEmpty() ? f.fallback() : current));
        }
      int min = limits.get("minimum"),
          max = limits.get("maximum"),
          initial = limits.get("initialValue");
      if (min < 0 || initial < min || initial > max)
        throw new IllegalArgumentException("Require 0 ≤ minimum ≤ initialValue ≤ maximum.");
      String number = name.equals("number") ? (reset ? "" : input) : e.getAttribute("number");
      if (!number.isEmpty() && (Integer.parseInt(number) < min || Integer.parseInt(number) > max))
        throw new IllegalArgumentException("Number outside spinner bounds.");
    }
    return edit(
        xml.source.attributes(item.index(), Collections.singletonMap(name, reset ? null : input)),
        item.id());
  }
}
