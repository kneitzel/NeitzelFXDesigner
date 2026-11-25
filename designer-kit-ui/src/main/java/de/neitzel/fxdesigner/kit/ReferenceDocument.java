package de.neitzel.fxdesigner.kit;

import de.neitzel.fxdesigner.contracts.EditBatch.Replacement;
import java.util.*;
import java.util.regex.*;
import org.w3c.dom.*;

/** Lossless structural transactions in one FXML identifier scope. */
final class ReferenceDocument {
  static final String FX = BindingDocument.FX;

  record Entry(int index, String id, String type) {
    public String toString() {
      return (id.isEmpty() ? "(anonymous #" + index + ")" : id) + " : " + type;
    }
  }

  record Clip(String source, int index, String origin) {}

  record Change(List<Replacement> edits, List<String> notes, Set<String> importedCommandTargets) {
    Change(List<Replacement> edits, List<String> notes) {
      this(edits, notes, Set.of());
    }
  }

  private record Target(Element binding, Element element, String attribute, String value) {}

  final BindingDocument xml;
  final List<Entry> entries = new ArrayList<>();
  private final Map<String, Element> ids = new LinkedHashMap<>();
  private final List<Target> targets = new ArrayList<>();

  ReferenceDocument(String text) throws Exception {
    xml = new BindingDocument(text);
    for (int i = 0; i < xml.elements.size(); i++) {
      var e = xml.elements.get(i);
      String id = e.getAttributeNS(FX, "id");
      if (!id.isEmpty() && ids.putIfAbsent(id, e) != null)
        throw new IllegalArgumentException("Ambiguous fx:id: " + id);
      if (!defined(e) && (object(e) || e == xml.document.getDocumentElement()))
        entries.add(new Entry(i, id, e.getTagName()));
      if (binding(e)) {
        String name = xml.named(e, "Repeat") ? "pane" : "control";
        var nested = children(e).stream().filter(c -> c.getTagName().equals(name)).toList();
        if (e.hasAttribute(name) && nested.isEmpty())
          targets.add(new Target(e, e, name, e.getAttribute(name)));
        else if (!e.hasAttribute(name)
            && nested.size() == 1
            && children(nested.getFirst()).isEmpty())
          targets.add(
              new Target(e, nested.getFirst(), null, nested.getFirst().getTextContent().trim()));
        else
          throw new IllegalArgumentException(
              "Ambiguous or unsupported binding target; edit in Source");
      }
    }
  }

  private boolean binding(Element e) {
    if (!(xml.named(e, "DirectBinding")
        || xml.named(e, "CommandBinding")
        || xml.named(e, "ComputedBinding")
        || xml.named(e, "Repeat"))) return false;
    Node parent = e.getParentNode();
    if (parent instanceof Element p && p.getTagName().equals("elements"))
      parent = p.getParentNode();
    return parent instanceof Element list
        && xml.named(list, "BindingList")
        && list.getParentNode() instanceof Element define
        && FX.equals(define.getNamespaceURI())
        && "define".equals(define.getLocalName())
        && define.getParentNode() == xml.document.getDocumentElement();
  }

  private static boolean object(Element e) {
    String n = e.getTagName();
    return !FX.equals(e.getNamespaceURI())
        && Character.isUpperCase(n.charAt(n.lastIndexOf('.') + 1));
  }

  private static boolean defined(Element e) {
    for (Node n = e; n instanceof Element p; n = n.getParentNode())
      if (FX.equals(p.getNamespaceURI()) && "define".equals(p.getLocalName())) return true;
    return false;
  }

  private static List<Element> children(Element e) {
    var result = new ArrayList<Element>();
    for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling())
      if (n instanceof Element c) result.add(c);
    return result;
  }

  private static boolean within(Element e, Element ancestor) {
    for (Node n = e; n != null; n = n.getParentNode()) if (n == ancestor) return true;
    return false;
  }

  private Element entry(int index) {
    if (entries.stream().noneMatch(e -> e.index() == index))
      throw new IllegalArgumentException("Select a source object again");
    return xml.elements.get(index);
  }

  private XmlSource.Tag tag(Element e) {
    return xml.source.tags.get(xml.elements.indexOf(e));
  }

  private List<Replacement> attributes(Element e, Map<String, String> values) {
    return xml.source.attributes(xml.elements.indexOf(e), values);
  }

  private Replacement text(Target t, String value) {
    var tag = tag(t.element());
    String body = xml.text.substring(tag.openEnd(), tag.closeStart());
    var matcher = Pattern.compile("<!--.*?-->|[^<]+", Pattern.DOTALL).matcher(body);
    int start = -1, end = -1, consumed = 0;
    while (matcher.find()) {
      if (matcher.start() != consumed)
        throw new IllegalArgumentException("Unsupported nested target syntax; edit in Source");
      consumed = matcher.end();
      if (matcher.group().startsWith("<!--") || matcher.group().isBlank()) continue;
      if (start >= 0)
        throw new IllegalArgumentException("Split nested target text; edit in Source");
      start = matcher.start();
      end = matcher.end();
      while (start < end && Character.isWhitespace(body.charAt(start))) start++;
      while (end > start && Character.isWhitespace(body.charAt(end - 1))) end--;
    }
    if (consumed != body.length() || start < 0)
      throw new IllegalArgumentException("Unsupported nested target syntax; edit in Source");
    return new Replacement(
        tag.openEnd() + start, tag.openEnd() + end, XmlSource.escape(value, '"'));
  }

  private List<String> notes() {
    return new ArrayList<>(
        List.of(
            "Java Controller fields and unfamiliar declarations are not refactored; review external"
                + " references."));
  }

  Change rename(int index, String name) {
    Element e = entry(index);
    String old = e.getAttributeNS(FX, "id");
    if (!name.matches("[\\p{javaJavaIdentifierStart}][\\p{javaJavaIdentifierPart}]*"))
      throw new IllegalArgumentException("Enter a valid fx:id");
    if (old.equals(name)) return new Change(List.of(), List.of());
    if (ids.containsKey(name)) throw new IllegalArgumentException("fx:id already exists: " + name);
    var edits = new ArrayList<Replacement>();
    String attr =
        e.hasAttributeNS(FX, "id") ? e.getAttributeNodeNS(FX, "id").getName() : fxPrefix(e) + ":id";
    var attrs = new LinkedHashMap<String, String>();
    attrs.put(attr, name);
    String prefix = attr.substring(0, attr.indexOf(':'));
    if (!FX.equals(e.lookupNamespaceURI(prefix))) attrs.put("xmlns:" + prefix, FX);
    edits.addAll(attributes(e, attrs));
    if (!old.isEmpty()) {
      var unknown = unknownReferences(Set.of(old));
      if (!unknown.isEmpty()) throw new IllegalArgumentException(String.join("; ", unknown));
      edits.addAll(references(Map.of(old, name), null));
    }
    return new Change(List.copyOf(edits), notes());
  }

  Change delete(int index) {
    Element selected = entry(index);
    if (selected == xml.document.getDocumentElement())
      throw new IllegalArgumentException("Cannot delete the View root");
    var removedIds = new HashSet<String>();
    ids.forEach(
        (id, e) -> {
          if (within(e, selected)) removedIds.add(id);
        });
    var remove = new LinkedHashSet<Element>();
    remove.add(selected);
    for (var t : targets)
      if (removedIds.contains(t.value()) && !within(t.binding(), selected)) remove.add(t.binding());
    var edits = new ArrayList<Replacement>();
    for (var e : remove) {
      var t = tag(e);
      edits.add(new Replacement(t.start(), t.end(), ""));
    }
    var notes = notes();
    notes.addAll(unknownReferences(removedIds));
    notes.add(
        "Removed "
            + (remove.size() - 1)
            + " associated binding declaration(s). Other dependencies remain visible for"
            + " validation.");
    return new Change(List.copyOf(edits), notes);
  }

  Clip copy(int index, String origin) {
    if (entry(index) == xml.document.getDocumentElement())
      throw new IllegalArgumentException("Copy a subtree rather than the View root");
    var root = entry(index);
    var copiedIds = new HashSet<String>();
    ids.forEach(
        (id, e) -> {
          if (within(e, root)) copiedIds.add(id);
        });
    var unknown = unknownReferences(copiedIds);
    if (!unknown.isEmpty()) throw new IllegalArgumentException(String.join("; ", unknown));
    if (xml.elements.stream()
        .anyMatch(
            e ->
                within(e, root)
                    && FX.equals(e.getNamespaceURI())
                    && Set.of("include", "script").contains(e.getLocalName())))
      throw new IllegalArgumentException(
          "Subtrees with includes or scripts require Source editing");
    return new Clip(xml.text, index, origin);
  }

  Change paste(Clip clip, int destination, String origin) throws Exception {
    if (clip == null) throw new IllegalArgumentException("Copy a subtree first");
    Element parent = entry(destination);
    var from = new ReferenceDocument(clip.source());
    Element selected = from.entry(clip.index());
    String childProperty = childProperty(parent, selected);
    if (!clip.origin().equals(origin))
      for (var e : from.xml.elements)
        if (within(e, selected))
          for (int a = 0; a < e.getAttributes().getLength(); a++)
            if (e.getAttributes().item(a).getNodeValue().startsWith("@"))
              throw new IllegalArgumentException(
                  "Relative resource references require Source review for cross-View paste");
    var mapping = new LinkedHashMap<String, String>();
    var reserved = new HashSet<>(ids.keySet());
    for (var item : from.ids.entrySet())
      if (within(item.getValue(), selected)) {
        String base = item.getKey() + "Copy", next = base;
        int n = 2;
        while (reserved.contains(next)) next = base + (n++);
        reserved.add(next);
        mapping.put(item.getKey(), next);
      }
    var edits = new ArrayList<Replacement>();
    for (var id : mapping.entrySet()) {
      var e = from.ids.get(id.getKey());
      edits.addAll(
          from.attributes(e, Map.of(e.getAttributeNodeNS(FX, "id").getName(), id.getValue())));
    }
    // Only references carried by the copied subtree/declarations are rewritten.
    var associated =
        from.targets.stream()
            .filter(t -> mapping.containsKey(t.value()) && !within(t.binding(), selected))
            .map(Target::binding)
            .distinct()
            .toList();
    var carried = new ArrayList<Element>(associated);
    carried.add(selected);
    edits.addAll(from.references(mapping, carried));
    for (var e : carried) {
      var ns = new LinkedHashMap<String, String>();
      for (Node n = e; n instanceof Element a; n = n.getParentNode())
        for (int i = 0; i < a.getAttributes().getLength(); i++) {
          var attr = a.getAttributes().item(i);
          String key = attr.getNodeName();
          if (key.equals("xmlns") || key.startsWith("xmlns:"))
            ns.putIfAbsent(key, attr.getNodeValue());
        }
      ns.entrySet()
          .removeIf(
              v ->
                  Objects.equals(
                          v.getValue(),
                          parent.lookupNamespaceURI(
                              v.getKey().equals("xmlns") ? null : v.getKey().substring(6)))
                      || e.hasAttribute(v.getKey()));
      edits.addAll(from.attributes(e, ns));
    }
    String fragment = from.fragment(selected, edits);
    String declarations =
        associated.stream()
            .map(e -> from.fragment(e, edits))
            .collect(java.util.stream.Collectors.joining("\n"));
    Element container =
        children(parent).stream()
            .filter(c -> c.getTagName().equals(childProperty))
            .findFirst()
            .orElse(parent);
    String result = xml.source.apply(List.of(xml.append(container, fragment, "")));
    var out = new ReferenceDocument(result);
    if (!declarations.isEmpty()) result = out.appendBindings(declarations);
    result = imports(from, result);
    var notes = notes();
    if (!clip.origin().equals(origin)) {
      notes.add(
          "Cross-View paste: validate copied bindings against the destination Model and"
              + " Controller.");
      if (!model(from.xml.document).equals(model(xml.document)))
        notes.add(
            "Source and destination Model declarations differ; copied Model paths are unresolved"
                + " until destination validation.");
      if (!from.xml
          .document
          .getDocumentElement()
          .getAttributeNS(FX, "controller")
          .equals(xml.document.getDocumentElement().getAttributeNS(FX, "controller")))
        notes.add(
            "Source and destination Controllers differ; copied methods require destination"
                + " validation.");
    }
    notes.add("Assigned identifiers: " + mapping);
    var importedCommands = new HashSet<String>();
    if (!clip.origin().equals(origin)) {
      for (var target : from.targets) {
        if (from.xml.named(target.binding(), "CommandBinding")
            && mapping.containsKey(target.value()))
          importedCommands.add(mapping.get(target.value()));
      }
    }
    return new Change(
        difference(xml.text, result), List.copyOf(notes), Set.copyOf(importedCommands));
  }

  private String fragment(Element e, List<Replacement> edits) {
    var t = tag(e);
    var local =
        edits.stream()
            .filter(r -> r.start() >= t.start() && r.end() <= t.end())
            .map(r -> new Replacement(r.start() - t.start(), r.end() - t.start(), r.text()))
            .toList();
    var sorted = new ArrayList<>(local);
    sorted.sort(Comparator.comparingInt(Replacement::start).reversed());
    var result = new StringBuilder(xml.text.substring(t.start(), t.end()));
    for (var r : sorted) result.replace(r.start(), r.end(), r.text());
    return result.toString();
  }

  private List<Replacement> references(Map<String, String> mapping, List<Element> carried) {
    var edits = new ArrayList<Replacement>();
    for (var t : targets)
      if (mapping.containsKey(t.value())
          && (carried == null || carried.stream().anyMatch(e -> within(t.binding(), e)))) {
        String next = mapping.get(t.value());
        if (t.attribute() == null) edits.add(text(t, next));
        else edits.addAll(attributes(t.element(), Map.of(t.attribute(), next)));
      }
    for (var e : xml.elements) {
      if (carried != null && carried.stream().noneMatch(a -> within(e, a))) continue;
      if (FX.equals(e.getNamespaceURI()) && "script".equals(e.getLocalName()))
        throw new IllegalArgumentException(
            "Script references require Source review before refactoring");
      var attrs = new LinkedHashMap<String, String>();
      for (int i = 0; i < e.getAttributes().getLength(); i++) {
        var a = e.getAttributes().item(i);
        String name = a.getNodeName(), value = a.getNodeValue();
        if ((FX.equals(e.getNamespaceURI())
            && Set.of("reference", "copy").contains(e.getLocalName())
            && name.equals("source"))) {
          if (mapping.containsKey(value)) attrs.put(name, mapping.get(value));
        } else if (value.startsWith("$") && !FX.equals(a.getNamespaceURI())) {
          String key = variable(value);
          if (key != null && mapping.containsKey(key))
            attrs.put(
                name,
                value.startsWith("${")
                    ? "${" + mapping.get(key) + value.substring(2 + key.length())
                    : "$" + mapping.get(key));
          else if (key == null
              && mapping.keySet().stream()
                  .anyMatch(
                      k ->
                          Pattern.compile("(?<![\\w$])" + Pattern.quote(k) + "(?![\\w$])")
                              .matcher(value)
                              .find()))
            throw new IllegalArgumentException(
                "Complex expression references require Source review: " + name);
        }
      }
      if (!attrs.isEmpty()) edits.addAll(attributes(e, attrs));
    }
    return edits;
  }

  private List<String> unknownReferences(Set<String> names) {
    var notes = new ArrayList<String>();
    for (var e : xml.elements)
      if (targets.stream().noneMatch(t -> t.binding() == e))
        for (String attr : List.of("control", "pane", "target"))
          if (names.contains(e.getAttribute(attr)))
            notes.add(
                "Unsupported reference on " + e.getTagName() + "." + attr + "; review in Source");
    return notes;
  }

  List<String> referenceErrors() {
    var result = new ArrayList<String>();
    var available = new HashSet<>(ids.keySet());
    available.addAll(Set.of("controller", "resources", "location"));
    for (var e : xml.elements)
      for (int i = 0; i < e.getAttributes().getLength(); i++) {
        var a = e.getAttributes().item(i);
        if (FX.equals(a.getNamespaceURI()) || a.getNodeName().startsWith("xmlns")) continue;
        String id = variable(a.getNodeValue());
        if (FX.equals(e.getNamespaceURI())
            && Set.of("reference", "copy").contains(e.getLocalName())
            && a.getNodeName().equals("source")) id = a.getNodeValue();
        if (id != null && !available.contains(id)) result.add("Unresolved FXML reference: " + id);
      }
    result.addAll(new FormDocument(xml).viewerReferenceErrors());
    return List.copyOf(result);
  }

  private static String variable(String value) {
    if (value.matches("\\$[\\p{javaJavaIdentifierStart}][\\p{javaJavaIdentifierPart}]*"))
      return value.substring(1);
    if (value.matches(
        "\\$\\{[\\p{javaJavaIdentifierStart}][\\p{javaJavaIdentifierPart}]*(\\.[\\p{javaJavaIdentifierStart}][\\p{javaJavaIdentifierPart}]*)*}"))
      return value.substring(2, value.indexOf('.') > 0 ? value.indexOf('.') : value.length() - 1);
    return null;
  }

  private static String fxPrefix(Element root) {
    String p = root.lookupPrefix(FX);
    if (p != null) return p;
    p = "fx";
    for (int n = 2; root.lookupNamespaceURI(p) != null; n++) p = "fx" + n;
    return p;
  }

  private String childProperty(Element e, Element child) {
    String childName = child.getTagName();
    String type = childName.substring(childName.lastIndexOf('.') + 1);
    boolean menuItem =
        Set.of(
                "MenuItem",
                "Menu",
                "RadioMenuItem",
                "CheckMenuItem",
                "CustomMenuItem",
                "SeparatorMenuItem")
            .contains(type);
    if (e.getTagName().equals("Menu") || e.getTagName().equals("javafx.scene.control.Menu")) {
      if (!menuItem) throw new IllegalArgumentException("A Menu accepts MenuItem children");
      return "items";
    }
    if (menuItem) throw new IllegalArgumentException("Paste a MenuItem into a Menu");
    String name = e.getTagName();
    if (FX.equals(e.getNamespaceURI()) && "root".equals(e.getLocalName()))
      name = e.getAttribute("type");
    String simple = name.substring(name.lastIndexOf('.') + 1);
    if (!Set.of(
                "VBox",
                "HBox",
                "Pane",
                "AnchorPane",
                "StackPane",
                "FlowPane",
                "TilePane",
                "GridPane")
            .contains(simple)
        || name.contains(".") && !name.startsWith("javafx.scene.layout."))
      throw new IllegalArgumentException(
          "Paste into a standard Pane; other child properties require Source editing");
    if (children(e).stream().filter(c -> c.getTagName().equals("children")).count() > 1)
      throw new IllegalArgumentException("Ambiguous children containers");
    return "children";
  }

  private String appendBindings(String body) throws Exception {
    Element root = xml.document.getDocumentElement();
    Element define =
        children(root).stream()
            .filter(e -> FX.equals(e.getNamespaceURI()) && "define".equals(e.getLocalName()))
            .findFirst()
            .orElse(null);
    if (define != null) {
      var list =
          children(define).stream()
              .filter(e -> xml.named(e, "BindingList"))
              .findFirst()
              .orElse(null);
      if (list != null) {
        var container =
            children(list).stream()
                .filter(e -> e.getTagName().equals("elements"))
                .findFirst()
                .orElse(list);
        return xml.source.apply(List.of(xml.append(container, body, "")));
      }
      return xml.source.apply(
          List.of(
              xml.append(
                  define,
                  "<de.neitzel.fx.view.BindingList>" + body + "</de.neitzel.fx.view.BindingList>",
                  "")));
    }
    String p = fxPrefix(root);
    String wrapped =
        "<"
            + p
            + ":define xmlns:"
            + p
            + "=\""
            + FX
            + "\"><de.neitzel.fx.view.BindingList>"
            + body
            + "</de.neitzel.fx.view.BindingList></"
            + p
            + ":define>";
    // Definitions precede controls, as in a hand-authored View.
    var tag = tag(root);
    return xml.source.apply(
        List.of(new Replacement(tag.openEnd(), tag.openEnd(), "\n" + wrapped + "\n")));
  }

  private static List<String> imports(Document d) {
    var result = new ArrayList<String>();
    for (Node n = d.getFirstChild(); n != null; n = n.getNextSibling())
      if (n instanceof ProcessingInstruction p && p.getTarget().equals("import"))
        result.add(p.getData().trim());
    return result;
  }

  private String imports(ReferenceDocument from, String result) {
    var ours = imports(xml.document);
    var missing = imports(from.xml.document).stream().filter(i -> !ours.contains(i)).toList();
    for (String add : missing)
      for (String present : ours)
        if ((add.endsWith(".*") || present.endsWith(".*"))
            || add.substring(add.lastIndexOf('.') + 1)
                .equals(present.substring(present.lastIndexOf('.') + 1)))
          throw new IllegalArgumentException(
              "Conflicting or wildcard imports need explicit Source resolution before paste");
    int at = result.startsWith("<?xml") ? result.indexOf("?>") + 2 : 0;
    String newline = xml.text.contains("\r\n") ? "\r\n" : "\n";
    String additions =
        missing.stream()
            .map(i -> "<?import " + i + "?>" + newline)
            .collect(java.util.stream.Collectors.joining());
    return result.substring(0, at)
        + (at > 0 && !additions.isEmpty() ? newline : "")
        + additions
        + result.substring(at);
  }

  private static String model(Document d) {
    for (Node n = d.getFirstChild(); n != null; n = n.getNextSibling())
      if (n instanceof ProcessingInstruction p && p.getTarget().equals("neitzel-model"))
        return p.getData().trim();
    return "";
  }

  private static List<Replacement> difference(String a, String b) {
    int start = 0, end = a.length(), last = b.length();
    while (start < end && start < last && a.charAt(start) == b.charAt(start)) start++;
    while (end > start && last > start && a.charAt(end - 1) == b.charAt(last - 1)) {
      end--;
      last--;
    }
    return start == end && start == last
        ? List.of()
        : List.of(new Replacement(start, end, b.substring(start, last)));
  }
}
