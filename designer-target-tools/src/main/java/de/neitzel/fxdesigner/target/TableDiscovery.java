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
  /** FX identifier {@code http://javafx.com/fxml/1}. */
  /** P identifier {@code de.neitzel.fx.view.}. */
  private static final String FX = "http://javafx.com/fxml/1", P = "de.neitzel.fx.view.";
  /** Class loader for the relevant runtime. */
  private final ClassLoader loader;
  /** Repeat declarations collected from the view. */
  private final RepeatDiscovery repeats;
  /** Application model exposed to the view. */
  private final Class<?> model;
  /** Whether unknown owner applies. */
  private final boolean unknownOwner;

  /**
   * Initializes table discovery with loader, repeats and model.
   *
   * @param loader class loader for the relevant runtime
   * @param repeats repeat declarations collected from the view
   * @param model application model exposed to the view
   * @param owner object responsible for the associated state
   */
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

  /**
   * Resolves a row or model class through the target class loader.
   *
   * @param name name used for lookup or display
   * @return loaded declared Java type
   * @throws ClassNotFoundException if the target type cannot be resolved
   */
  private Class<?> load(String name) throws ClassNotFoundException {
    return Class.forName(name, false, loader);
  }

  // Custom BeanInfo is executable. Absence of safe evidence must not be reported as
  // incompatibility.
  /**
   * Collects bean descriptors for the table model.
   *
   * @param type Java class whose declared signatures are inspected
   * @return bean declarations available for type or dependency discovery
   * @throws Exception if the row model's JavaBeans property descriptors cannot be inspected
   */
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

  /**
   * Determines whether the property supports write-back.
   *
   * @param p instance of {@code PropertyDescriptor} used for writable
   * @return whether the writable condition holds
   */
  private static boolean writable(PropertyDescriptor p) {
    return p.getReadMethod() != null && p.getWriteMethod() != null;
  }

  /**
   * Resolves the generic argument of the declared collection type.
   *
   * @param t declared Java type to resolve
   * @return the generic argument of the declared collection type
   */
  private static Class<?> argument(Type t) {
    if (!(t instanceof ParameterizedType p) || p.getActualTypeArguments().length != 1) return null;
    Type a = p.getActualTypeArguments()[0];
    if (a instanceof Class<?> c) return c;
    if (a instanceof WildcardType w
        && w.getUpperBounds().length == 1
        && w.getUpperBounds()[0] instanceof Class<?> c) return c;
    return null;
  }

  /**
   * Resolves a collection attribute that may supply table rows.
   *
   * @param path location or property path to resolve
   * @return collection bound to the repeated content
   */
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

  /**
   * Lists candidate row collections on the selected model.
   *
   * @return candidate row collections on the selected model
   */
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

  /**
   * Discovers row types compatible with the selected collection.
   *
   * @param path location or property path to resolve
   * @return rows in presentation order
   */
  List<RepeatOption> rows(String path) {
    var source = collection(path);
    return repeats.candidates(path).stream().map(c -> repeats.component(c.name(), source)).toList();
  }

  /**
   * Classifies a type for table attribute discovery.
   *
   * @param type Java class whose declared signatures are inspected
   * @return whether the simple condition holds
   */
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

  /**
   * Collects the column declarations of the selected table.
   *
   * @param path location or property path to resolve
   * @return ordered column declarations
   */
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

  /**
   * Inspects the declared attribute and settings of one column.
   *
   * @param path location or property path to resolve
   * @param attribute model attribute or XML attribute addressed by the operation
   * @return column to inspect or edit
   */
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

  /**
   * Checks the table, row and column declarations against target metadata.
   *
   * @param document IDE document or parsed source used by this operation
   * @return matching problem entries for table discovery
   */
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

  /**
   * Checks the declared alignment against supported column settings.
   *
   * @param id identifier used to locate the requested entry
   * @param row row to inspect or edit
   * @param columns ordered column declarations
   * @return problem produced by the table discovery operation
   */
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

  /**
   * Adds a compatible table choice to the discovery output.
   *
   * @param out destination for encoded data
   * @param id identifier used to locate the requested entry
   * @param property property addressed on the selected object
   * @param v instance of {@code RepeatOption} used for add
   */
  private static void add(List<Problem> out, String id, String property, RepeatOption v) {
    if (!v.status().equals("COMPATIBLE"))
      out.add(
          new Problem(
              id, property, v.status().equals("INCOMPATIBLE") ? "ERROR" : "WARNING", v.reason()));
  }

  /**
   * Builds a metadata choice for a table declaration.
   *
   * @param name name used for lookup or display
   * @param type declared type or category
   * @param status current outcome or availability classification
   * @param reason human-readable explanation of the outcome
   * @return a metadata choice for a table declaration
   */
  private static RepeatOption option(String name, String type, String status, String reason) {
    return new RepeatOption(name, type, status, reason == null ? "Unavailable metadata" : reason);
  }

  /**
   * Selects child declarations from the table's FXML.
   *
   * @param e XML element whose declaration is being inspected
   * @return child declarations from the table's FXML
   */
  private static List<Element> children(Element e) {
    var out = new ArrayList<Element>();
    for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling())
      if (n instanceof Element c) out.add(c);
    return out;
  }

  /**
   * Resolves type imports used by the table declaration.
   *
   * @param d parsed XML document containing the declaration
   * @return type imports used by the table declaration
   */
  private static List<String> imports(Document d) {
    var out = new ArrayList<String>();
    for (Node n = d.getFirstChild(); n != null; n = n.getNextSibling())
      if (n instanceof ProcessingInstruction p && p.getTarget().equals("import"))
        out.add(p.getData().trim());
    return out;
  }

  /**
   * Tests the FXML element's declaration name.
   *
   * @param e XML element whose declaration is being inspected
   * @param name name used for lookup or display
   * @return whether the named condition holds
   */
  private static boolean named(Element e, String name) {
    if (e.getTagName().equals(P + name)) return true;
    var imports = imports(e.getOwnerDocument());
    return e.getTagName().equals(name)
        && (imports.contains(P + name) || imports.contains(P + "*"))
        && imports.stream().noneMatch(s -> s.endsWith("." + name) && !s.equals(P + name));
  }
}
