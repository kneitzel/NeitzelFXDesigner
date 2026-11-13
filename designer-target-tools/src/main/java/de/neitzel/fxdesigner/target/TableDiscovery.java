package de.neitzel.fxdesigner.target;

import de.neitzel.fx.view.ViewModel;
import de.neitzel.fxdesigner.protocol.BindingMetadata.*;
import java.beans.*;
import java.lang.reflect.*;
import java.time.temporal.*;
import java.util.*;
import org.w3c.dom.*;

/** Table's bean-Attribute rules and declared Row positions; never executes application code. */
final class TableDiscovery {
  private static final String FX = "http://javafx.com/fxml/1", P = "de.neitzel.fx.view.";
  private final ClassLoader loader;
  private final RepeatDiscovery repeats;
  private final Class<?> model;
  private final boolean unknownOwner;

  TableDiscovery(
      ClassLoader loader, RepeatDiscovery repeats, Class<?> model, ControllerMetadata owner) {
    this.loader = loader;
    this.repeats = repeats;
    this.model =
        owner.viewModel != null && !ViewModel.class.isAssignableFrom(owner.viewModel)
            ? owner.viewModel
            : model;
    unknownOwner = owner.unknownController || owner.viewModel == null;
  }

  private Class<?> load(String name) throws ClassNotFoundException {
    return Class.forName(name, false, loader);
  }

  // Custom BeanInfo is executable. Absence of safe evidence must not be reported as
  // incompatibility.
  private List<PropertyDescriptor> beans(Class<?> type) throws Exception {
    if (type == null || type == Object.class || type.isInterface())
      throw new IllegalArgumentException("Bean Attributes unavailable");
    for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass())
      try {
        load(c.getName() + "BeanInfo");
        throw new IllegalArgumentException("Custom BeanInfo requires generated metadata");
      } catch (ClassNotFoundException ignored) {
      }
    return Arrays.stream(
            Introspector.getBeanInfo(type, Object.class, Introspector.IGNORE_ALL_BEANINFO)
                .getPropertyDescriptors())
        .sorted(Comparator.comparing(PropertyDescriptor::getName))
        .toList();
  }

  private static boolean writable(PropertyDescriptor p) {
    return p.getReadMethod() != null && p.getWriteMethod() != null;
  }

  private static Class<?> argument(Type t) {
    if (!(t instanceof ParameterizedType p) || p.getActualTypeArguments().length != 1) return null;
    Type a = p.getActualTypeArguments()[0];
    if (a instanceof Class<?> c) return c;
    if (a instanceof WildcardType w
        && w.getUpperBounds().length == 1
        && w.getUpperBounds()[0] instanceof Class<?> c) return c;
    return null;
  }

  RepeatOption collection(String path) {
    if (unknownOwner)
      return option(path, "?", "UNVERIFIED", "Table Model behind ViewModel is unresolved");
    try {
      var p = beans(model).stream().filter(b -> b.getName().equals(path)).findFirst().orElse(null);
      if (p == null || !writable(p))
        return option(
            path,
            "?",
            "INCOMPATIBLE",
            "Table requires a direct read/write bean collection Attribute: " + path);
      if (!Collection.class.isAssignableFrom(p.getReadMethod().getReturnType()))
        return option(path, "?", "INCOMPATIBLE", "Table Attribute is not a collection: " + path);
      Class<?> element = argument(p.getReadMethod().getGenericReturnType());
      if (element == null)
        return option(
            path, "?", "INCOMPATIBLE", "Table cannot read the collection's declared element class");
      var backing = repeats.collection(path);
      return option(
          path,
          element.getName(),
          backing.status(),
          "Table bean element type; " + backing.reason());
    } catch (Exception | LinkageError e) {
      return option(path, "?", "UNVERIFIED", e.getMessage());
    }
  }

  List<RepeatOption> collections() {
    var names = new TreeSet<String>();
    repeats.collections().forEach(c -> names.add(c.name()));
    try {
      for (var b : beans(model))
        if (b.getReadMethod() != null
            && Collection.class.isAssignableFrom(b.getReadMethod().getReturnType()))
          names.add(b.getName());
    } catch (Exception | LinkageError ignored) {
    }
    return names.stream().map(this::collection).toList();
  }

  List<RepeatOption> rows(String path) {
    var source = collection(path);
    return repeats.candidates(path).stream().map(c -> repeats.component(c.name(), source)).toList();
  }

  private static boolean simple(Class<?> type) {
    return type == String.class
        || type == Boolean.class
        || type.isEnum()
        || type.isPrimitive() && type != char.class && type != void.class
        || Number.class.isAssignableFrom(type)
        || Date.class.isAssignableFrom(type)
        || Calendar.class.isAssignableFrom(type)
        || TemporalAccessor.class.isAssignableFrom(type)
        || TemporalAmount.class.isAssignableFrom(type);
  }

  List<RepeatOption> columns(String path) {
    var c = collection(path);
    if (c.type().equals("?")) return List.of();
    try {
      var result = new ArrayList<RepeatOption>();
      for (var b : beans(load(c.type()))) {
        Class<?> type = b.getPropertyType();
        boolean ok = writable(b) && type != null && simple(type);
        result.add(
            option(
                b.getName(),
                type == null ? "?" : type.getName(),
                ok ? "COMPATIBLE" : "INCOMPATIBLE",
                ok
                    ? "Simple read/write Table Attribute"
                    : "Table Columns require simple read/write bean Attributes"));
        if (result.size() > 256) throw new IllegalArgumentException("Too many Table Attributes");
      }
      return List.copyOf(result);
    } catch (Exception | LinkageError e) {
      return List.of();
    }
  }

  private RepeatOption column(String path, String attribute) {
    var c = collection(path);
    if (c.type().equals("?"))
      return option(
          attribute, "?", "UNVERIFIED", "Column type unavailable without collection element type");
    try {
      var b =
          beans(load(c.type())).stream()
              .filter(p -> p.getName().equals(attribute))
              .findFirst()
              .orElse(null);
      if (b == null || !writable(b) || b.getPropertyType() == null || !simple(b.getPropertyType()))
        return option(
            attribute,
            "?",
            "INCOMPATIBLE",
            "Column requires a simple read/write Attribute: " + attribute);
      return option(
          attribute, b.getPropertyType().getName(), "COMPATIBLE", "Simple Table Attribute");
    } catch (Exception | LinkageError e) {
      return option(attribute, "?", "UNVERIFIED", "Column type unverified: " + e.getMessage());
    }
  }

  List<Problem> validate(Document document) {
    var result = new ArrayList<Problem>();
    var all = document.getElementsByTagName("*");
    for (int i = 0; i < all.getLength(); i++) {
      var table = (Element) all.item(i);
      if (!named(table, "Table")) continue;
      String id = table.getAttributeNS(FX, "id");
      if (id.isEmpty()) id = "Table #" + i;
      String path = table.getAttribute("collection"), row = table.getAttribute("row");
      if (children(table).stream()
          .anyMatch(e -> Set.of("collection", "row").contains(e.getTagName()))) {
        result.add(
            new Problem(id, "Table", "WARNING", "Nested Table properties require Source review"));
        continue;
      }
      var c = collection(path);
      add(result, id, "collection", c);
      var r = repeats.component(row, c);
      add(result, id, "row", r);
      var wrappers =
          children(table).stream().filter(e -> e.getTagName().equals("columns")).toList();
      if (wrappers.size() > 1
          || !wrappers.isEmpty() && children(table).stream().anyMatch(e -> named(e, "Column"))) {
        result.add(new Problem(id, "columns", "ERROR", "Mixed Column containers"));
        continue;
      }
      var columns =
          children(wrappers.isEmpty() ? table : wrappers.getFirst()).stream()
              .filter(e -> named(e, "Column"))
              .toList();
      for (var col : columns) {
        if (!children(col).isEmpty())
          result.add(
              new Problem(
                  id, "columns", "WARNING", "Nested Column properties require Source review"));
        else add(result, id, "columns", column(path, col.getAttribute("attribute")));
      }
      if (!r.status().equals("INCOMPATIBLE")) result.add(alignment(id, row, columns));
    }
    return result;
  }

  private Problem alignment(String id, String row, List<Element> columns) {
    String prefix = "Declared Column/Row alignment: ";
    try {
      var type = load(row);
      var doc = RepeatDiscovery.resource(type);
      var root = doc.getDocumentElement();
      var owner = new ControllerMetadata(type, false, null);
      if (owner.viewModel != ViewModel.class)
        throw new IllegalArgumentException("custom Row ViewModel may change binding semantics");
      String base = root.getAttribute("type");
      if (!(base.equals("javafx.scene.layout.HBox")
          || base.equals("HBox")
              && imports(doc).stream()
                  .anyMatch(
                      v ->
                          v.equals("javafx.scene.layout.HBox")
                              || v.equals("javafx.scene.layout.*"))))
        throw new IllegalArgumentException("Row is not declared as an HBox");
      var fields = new ArrayList<Element>();
      for (var child : children(root)) {
        if (FX.equals(child.getNamespaceURI()) && "define".equals(child.getLocalName())) continue;
        if (child.getTagName().equals("children")) fields.addAll(children(child));
        else if (!child.getTagName().contains(":")
            && Character.isUpperCase(
                child.getTagName().charAt(child.getTagName().lastIndexOf('.') + 1)))
          fields.add(child);
        else throw new IllegalArgumentException("Row contains unresolved property/include content");
      }
      if (fields.size() < columns.size())
        return new Problem(
            id,
            "alignment",
            "WARNING",
            prefix + "mismatch — fewer declared Row fields than Columns. Open Row Component.");
      var bindings = new ArrayList<Element>();
      for (var define : children(root))
        if (FX.equals(define.getNamespaceURI()) && "define".equals(define.getLocalName()))
          for (var list : children(define))
            if (named(list, "BindingList")) {
              var content = children(list);
              if (content.size() == 1 && content.getFirst().getTagName().equals("elements"))
                content = children(content.getFirst());
              bindings.addAll(
                  content.stream()
                      .filter(e -> named(e, "DirectBinding") || named(e, "ComputedBinding"))
                      .toList());
            }
      for (int i = 0; i < columns.size(); i++) {
        var col = columns.get(i);
        var field = fields.get(i);
        String fieldId = field.getAttributeNS(FX, "id");
        int identities = 0;
        var rowNodes = doc.getElementsByTagName("*");
        for (int j = 0; j < rowNodes.getLength(); j++)
          if (!fieldId.isEmpty()
              && fieldId.equals(((Element) rowNodes.item(j)).getAttributeNS(FX, "id")))
            identities++;
        if (identities != 1) throw new IllegalArgumentException("field has no unique fx:id");
        var matches =
            bindings.stream()
                .filter(b -> !fieldId.isEmpty() && fieldId.equals(b.getAttribute("control")))
                .toList();
        if (!children(col).isEmpty()
            || matches.size() != 1
            || !named(matches.getFirst(), "DirectBinding")
            || !children(matches.getFirst()).isEmpty())
          throw new IllegalArgumentException(
              "field " + (i + 1) + " has no unique direct Attribute binding");
        var binding = matches.getFirst();
        String path = binding.getAttribute("path");
        if (path.isEmpty()
            || binding.getAttribute("property").isEmpty()
            || !Set.of("view", "model", "both").contains(binding.getAttribute("direction"))
            || !binding.getAttribute("converter").isEmpty())
          throw new IllegalArgumentException("field binding requires runtime interpretation");
        if (!path.equals(col.getAttribute("attribute")))
          return new Problem(
              id,
              "alignment",
              "WARNING",
              prefix
                  + "mismatch at Column "
                  + (i + 1)
                  + " ("
                  + col.getAttribute("attribute")
                  + " versus Row "
                  + path
                  + "). Open Row Component.");
      }
      return new Problem(
          id,
          "alignment",
          "INFO",
          prefix
              + "matches direct bindings; constructor/runtime layout changes remain unverified.");
    } catch (Exception | LinkageError e) {
      return new Problem(
          id,
          "alignment",
          "WARNING",
          prefix + "unverified — " + e.getMessage() + ". Open Row Component.");
    }
  }

  private static void add(List<Problem> out, String id, String property, RepeatOption v) {
    if (!v.status().equals("COMPATIBLE"))
      out.add(
          new Problem(
              id, property, v.status().equals("INCOMPATIBLE") ? "ERROR" : "WARNING", v.reason()));
  }

  private static RepeatOption option(String name, String type, String status, String reason) {
    return new RepeatOption(name, type, status, reason == null ? "Unavailable metadata" : reason);
  }

  private static List<Element> children(Element e) {
    var out = new ArrayList<Element>();
    for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling())
      if (n instanceof Element c) out.add(c);
    return out;
  }

  private static List<String> imports(Document d) {
    var out = new ArrayList<String>();
    for (Node n = d.getFirstChild(); n != null; n = n.getNextSibling())
      if (n instanceof ProcessingInstruction p && p.getTarget().equals("import"))
        out.add(p.getData().trim());
    return out;
  }

  private static boolean named(Element e, String name) {
    if (e.getTagName().equals(P + name)) return true;
    var imports = imports(e.getOwnerDocument());
    return e.getTagName().equals(name)
        && (imports.contains(P + name) || imports.contains(P + "*"))
        && imports.stream().noneMatch(s -> s.endsWith("." + name) && !s.equals(P + name));
  }
}
