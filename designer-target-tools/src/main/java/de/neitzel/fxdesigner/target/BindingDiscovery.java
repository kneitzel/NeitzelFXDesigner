package de.neitzel.fxdesigner.target;

import de.neitzel.fxdesigner.protocol.BindingMetadata;
import de.neitzel.fxdesigner.protocol.BindingMetadata.*;
import java.beans.*;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import javafx.beans.property.Property;
import javafx.beans.value.ObservableValue;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.w3c.dom.*;

/** Generated-first, non-initializing discovery with shared compiled-signature fallback. */
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class BindingDiscovery {
  private static final String FX = "http://javafx.com/fxml/1";
  private final ClassLoader loader;
  private final List<String> diagnostics = new ArrayList<>();
  private boolean incompleteModel;
  private final Map<Class<?>, List<PropertyDescriptor>> beanCache = new HashMap<>();
  private final Map<String, String> generatedElements = new HashMap<>();
  private ControllerMetadata owner;
  private final List<Problem> selectionProblems = new ArrayList<>();
  private final Set<String> readOnlySources = new HashSet<>();
  private final Map<String, Class<?>> paths = new TreeMap<>();
  private final List<Attribute> attributes = new ArrayList<>();

  private final Map<String, Class<?>> listElements = new HashMap<>();

  private record TargetType(Class<?> type, boolean writable, Class<?> listElement) {}

  // Invariant element signatures for explicit JavaFX list properties. Keep raw, wildcard
  // and unresolvable generic declarations in the existing unverified collection path.
  private static Class<?> listElement(Method method) {
    if (!(method.getGenericReturnType() instanceof ParameterizedType p)
        || p.getActualTypeArguments().length != 1) return null;
    Type value = p.getActualTypeArguments()[0];
    if (p.getRawType() == javafx.beans.property.ListProperty.class
        || p.getRawType() == javafx.beans.property.ReadOnlyListProperty.class)
      return value instanceof Class<?> element ? element : null;
    if ((p.getRawType() == javafx.beans.property.ObjectProperty.class
            || p.getRawType() == javafx.beans.property.ReadOnlyObjectProperty.class)
        && value instanceof ParameterizedType list
        && list.getRawType() == javafx.collections.ObservableList.class
        && list.getActualTypeArguments()[0] instanceof Class<?> element) return element;
    return null;
  }

  private boolean knownListPair(String path, TargetType target, String direction) {
    return direction.equals("view")
        && listElements.containsKey(path)
        && target.listElement() != null;
  }

  private final Set<String> actionHandlers = new HashSet<>();
  private final Map<String, Class<?>> controlTypes = new HashMap<>();
  private RepeatDiscovery repeats;
  private final Map<String, TargetType> targetTypes = new HashMap<>();

  public static BindingMetadata inspect(
      String fxml, String path, String direction, ClassLoader loader) throws Exception {
    if (!Set.of("view", "model", "both").contains(direction))
      throw new IllegalArgumentException("Invalid direction");
    return inspect(fxml, path, direction, "", "", loader);
  }

  public static BindingMetadata inspect(
      String fxml,
      String path,
      String direction,
      String control,
      String property,
      ClassLoader loader)
      throws Exception {
    if (!Set.of("view", "model", "both").contains(direction))
      throw new IllegalArgumentException("Invalid direction");
    return inspect(fxml, path, direction, control, property, "", loader);
  }

  public static BindingMetadata inspect(
      String fxml,
      String path,
      String direction,
      String control,
      String property,
      String resource,
      ClassLoader loader)
      throws Exception {
    if (!Set.of("view", "model", "both").contains(direction))
      throw new IllegalArgumentException("Invalid direction");
    return new BindingDiscovery(loader).inspect(fxml, path, direction, control, property, resource);
  }

  static Document parse(String xml) throws Exception {
    if (xml.length() > 512 * 1024) throw new IOException("FXML metadata input exceeds limit");
    var f = javax.xml.parsers.DocumentBuilderFactory.newInstance();
    f.setNamespaceAware(true);
    f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
    f.setFeature("http://xml.org/sax/features/external-general-entities", false);
    f.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
    f.setXIncludeAware(false);
    f.setExpandEntityReferences(false);
    return f.newDocumentBuilder().parse(new org.xml.sax.InputSource(new StringReader(xml)));
  }

  static String model(Document doc) {
    String model = "";
    for (Node n = doc.getFirstChild(); n != null; n = n.getNextSibling())
      if (n instanceof ProcessingInstruction pi && pi.getTarget().equals("neitzel-model")) {
        if (!model.isEmpty()) throw new IllegalArgumentException("Duplicate Model declaration");
        model = pi.getData().trim();
        if (!model.matches("[\\w$]+(\\.[\\w$]+)+"))
          throw new IllegalArgumentException("Invalid Model declaration");
      }
    return model;
  }

  private Class<?> load(String name) throws ClassNotFoundException {
    return Class.forName(name, false, loader);
  }

  private List<PropertyDescriptor> beans(Class<?> type) throws Exception {
    if (beanCache.containsKey(type)) return beanCache.get(type);
    var result = modelBeans(type);
    beanCache.put(type, result);
    return result;
  }

  private List<PropertyDescriptor> modelBeans(Class<?> type) throws Exception {
    if (type == Object.class || type.isInterface()) return List.of();
    // Custom BeanInfo is executable and may change runtime semantics. Never override it silently.
    for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
      try {
        load(c.getName() + "BeanInfo");
        incompleteModel = true;
        diagnostics.add(
            "Custom BeanInfo requires explicit runtime metadata support: " + c.getName());
        return List.of();
      } catch (ClassNotFoundException absent) {
      }
    }
    var compiled =
        Arrays.stream(
                Introspector.getBeanInfo(type, Object.class, Introspector.IGNORE_ALL_BEANINFO)
                    .getPropertyDescriptors())
            .sorted(Comparator.comparing(PropertyDescriptor::getName))
            .toList();
    String resource = de.neitzel.fxdesigner.protocol.ModelMetadata.resource(type.getName());
    var resources =
        new LinkedHashSet<java.net.URL>(Collections.list(loader.getResources(resource)));
    var own = type.getResource("/" + resource);
    if (own != null) resources.add(own);
    if (resources.isEmpty()) {
      diagnostics.add("Compiled Model signatures: " + type.getName());
      return compiled;
    }
    try {
      if (resources.size() != 1) throw new IOException("Duplicate Model metadata resources");
      de.neitzel.fxdesigner.protocol.ModelMetadata metadata;
      try (var in = resources.iterator().next().openStream()) {
        metadata = de.neitzel.fxdesigner.protocol.ModelMetadata.read(in);
      }
      if (!metadata.model().equals(type.getName())) throw new IOException("Wrong Model identity");
      var eligible = new TreeMap<String, PropertyDescriptor>();
      for (var p : compiled)
        if (!p.getName().equals("latestMessage")
            && p.getReadMethod() != null
            && p.getWriteMethod() != null
            && p.getPropertyType() != null) eligible.put(p.getName(), p);
      if (!eligible
          .keySet()
          .equals(
              metadata.properties().stream()
                  .map(de.neitzel.fxdesigner.protocol.ModelMetadata.Property::name)
                  .collect(java.util.stream.Collectors.toSet())))
        throw new IOException("Stale Model property inventory");
      var result = new ArrayList<PropertyDescriptor>();
      for (var p : metadata.properties()) {
        var actual = eligible.get(p.name());
        String element =
            Collection.class.isAssignableFrom(actual.getPropertyType())
                ? element(actual.getReadMethod().getGenericReturnType())
                : "";
        if (!actual.getPropertyType().getName().equals(p.type())
            || !actual.getReadMethod().getName().equals(p.reader())
            || !actual.getWriteMethod().getName().equals(p.writer())
            || !element.equals(p.elementType()))
          throw new IOException("Stale Model signature: " + p.name());
        generatedElements.put(type.getName() + "." + p.name(), p.elementType());
        result.add(actual);
      }
      diagnostics.add(
          "Generated Model metadata "
              + de.neitzel.fxdesigner.protocol.ModelMetadata.VERSION
              + ": "
              + type.getName());
      return List.copyOf(result);
    } catch (Exception error) {
      incompleteModel = true;
      String message =
          "Generated Model metadata rejected for " + type.getName() + ": " + error.getMessage();
      diagnostics.add(message);
      selectionProblems.add(new Problem("", "", "ERROR", message));
      return List.of();
    }
  }

  private static boolean simple(Class<?> c) {
    return c.isPrimitive()
        || c.isEnum()
        || c.isArray()
        || c == String.class
        || c == Boolean.class
        || Number.class.isAssignableFrom(c)
        || Collection.class.isAssignableFrom(c)
        || Map.class.isAssignableFrom(c)
        || Date.class.isAssignableFrom(c)
        || Calendar.class.isAssignableFrom(c)
        || c.getPackageName().startsWith("java.time");
  }

  private static String element(Type t) {
    if (t instanceof ParameterizedType p && p.getActualTypeArguments().length == 1) {
      Type a = p.getActualTypeArguments()[0];
      if (a instanceof Class<?> c) return c.getName();
      if (a instanceof WildcardType w
          && w.getLowerBounds().length == 0
          && w.getUpperBounds().length == 1
          && w.getUpperBounds()[0] instanceof Class<?> c) return c.getName();
    }
    return "";
  }

  private void attributes(Class<?> type, String prefix, Set<Class<?>> ancestors, int depth)
      throws Exception {
    if (depth > 4 || ancestors.contains(type)) {
      incompleteModel = true;
      diagnostics.add("Nested path expansion stopped at " + prefix);
      return;
    }
    var next = new HashSet<>(ancestors);
    next.add(type);
    for (var p : beans(type)) {
      if (attributes.size() >= 256) throw new IOException("Too many Model paths");
      if (p.getName().equals("latestMessage")) continue;
      if (p.getReadMethod() == null || p.getWriteMethod() == null || p.getPropertyType() == null)
        continue;
      Class<?> c = p.getPropertyType();
      String path = prefix + p.getName();
      String kind =
          Collection.class.isAssignableFrom(c)
              ? "COLLECTION"
              : c == Object.class
                  ? "UNRESOLVED"
                  : !simple(c)
                          && beans(c).stream()
                              .anyMatch(
                                  b -> b.getReadMethod() != null && b.getWriteMethod() != null)
                      ? "COMPLEX"
                      : "VALUE";
      paths.put(path, c);
      attributes.add(
          new Attribute(
              path,
              c.getName(),
              kind,
              kind.equals("COLLECTION")
                  ? generatedElements.getOrDefault(
                      type.getName() + "." + p.getName(),
                      element(p.getReadMethod().getGenericReturnType()))
                  : ""));
      if (kind.equals("COMPLEX")) attributes(c, path + ".", next, depth + 1);
    }
    paths.put(prefix + "latestMessage", String.class);
    attributes.add(new Attribute(prefix + "latestMessage", String.class.getName(), "BUILTIN", ""));
  }

  private BindingMetadata inspect(
      String xml,
      String selected,
      String direction,
      String selectedControl,
      String selectedProperty,
      String resource)
      throws Exception {
    Document doc = parse(xml);
    String model = model(doc);
    var imports = new ArrayList<String>();
    for (Node n = doc.getFirstChild(); n != null; n = n.getNextSibling())
      if (n instanceof ProcessingInstruction pi && pi.getTarget().equals("import"))
        imports.add(pi.getData().trim());
    Class<?> modelType = null;
    if (model.isEmpty()) {
      incompleteModel = true;
      diagnostics.add(
          "Declare this View's Model with <?neitzel-model package.Model?> before discovering Model"
              + " Attributes.");
      selectionProblems.add(
          new Problem(
              "", "", "WARNING", "No Model declaration; Model Attribute validation unavailable"));
    } else modelType = load(model);
    selectOwner(doc, imports, resource, modelType);
    Class<?> vm = owner.viewModel;
    if (vm == null) incompleteModel = true;
    else if (de.neitzel.fx.view.ViewModel.class.isAssignableFrom(vm)) {
      if (modelType != null) attributes(modelType, "", Set.of(), 0);
      else {
        paths.put("latestMessage", String.class);
        attributes.add(new Attribute("latestMessage", String.class.getName(), "BUILTIN", ""));
      }
      additionalProperties(vm);
    } else additionalProperties(vm);
    if (owner.dynamicProperties) {
      incompleteModel = true;
      diagnostics.add("Custom ViewModel.property resolver is unverified");
    }
    if (owner.unknownController) incompleteModel = true;
    if (selected.isEmpty())
      selected =
          paths.containsKey("name") ? "name" : paths.keySet().stream().findFirst().orElse("");
    Class<?> source =
        owner.dynamicProperties || owner.unknownController ? Object.class : paths.get(selected);
    if (source == null && !selected.isEmpty()) diagnostics.add("Unknown Model path: " + selected);
    var targets = new ArrayList<Target>();
    var ids = new HashSet<String>();
    var nodes = doc.getElementsByTagName("*");
    if (nodes.getLength() > 4096) throw new IOException("Too many FXML elements");
    for (int i = 0; i < nodes.getLength(); i++) {
      var e = (Element) nodes.item(i);
      String id = e.getAttributeNS(FX, "id");
      if (id.isEmpty() || defined(e)) continue;
      if (!ids.add(id)) throw new IllegalArgumentException("Duplicate fx:id: " + id);
      try {
        Class<?> control =
            e == doc.getDocumentElement()
                    && FX.equals(e.getNamespaceURI())
                    && owner.controller != null
                ? owner.controller
                : resolve(e, imports);
        controlTypes.put(id, control);
        if (e.hasAttribute("onAction")) actionHandlers.add(id);
        for (Node child = e.getFirstChild(); child != null; child = child.getNextSibling())
          if (child instanceof Element property && property.getTagName().equals("onAction"))
            actionHandlers.add(id);
        String componentModel = "";
        var componentResource = control.getResource(control.getSimpleName() + ".fxml");
        if (componentResource != null)
          try (var in = componentResource.openStream()) {
            byte[] b = in.readNBytes(512 * 1024 + 1);
            if (b.length > 512 * 1024) throw new IOException("Component FXML exceeds limit");
            componentModel = model(parse(new String(b, java.nio.charset.StandardCharsets.UTF_8)));
          }
        for (Method m : control.getMethods()) {
          if (Modifier.isStatic(m.getModifiers())
              || m.getParameterCount() != 0
              || !m.getName().endsWith("Property")
              || !ObservableValue.class.isAssignableFrom(m.getReturnType())) continue;
          String property = m.getName().substring(0, m.getName().length() - 8);
          if (property.isEmpty()) continue;
          Class<?> getter = valueType(control, property);
          Class<?> value = propertyType(m.getGenericReturnType(), Map.of());
          if (value == Number.class && getter != null && Number.class.isAssignableFrom(box(getter)))
            value = getter;
          else if (value != null && getter != null && box(value) != box(getter)) value = null;
          boolean constrained = false;
          if (property.equals("model") && !componentModel.isEmpty()) {
            value = load(componentModel);
            constrained = true;
          }
          var target =
              new TargetType(
                  value, Property.class.isAssignableFrom(m.getReturnType()), listElement(m));
          targetTypes.put(id + "." + property, target);
          String status, reason;
          if (!Property.class.isAssignableFrom(m.getReturnType())) {
            status = "INCOMPATIBLE";
            reason = "Runtime bindings require a writable JavaFX Property accessor.";
          } else if (readOnlySources.contains(selected) && !direction.equals("view")) {
            status = "INCOMPATIBLE";
            reason = "Read-only source requires direction=view.";
          } else if (source == null
              || source == Object.class
              || value == null
              || value == Object.class) {
            status = "UNRESOLVED";
            reason =
                "Declared types are insufficient; rebuild with specific signatures/Model metadata.";
          } else if (knownListPair(selected, target, direction)) {
            boolean matches = listElements.get(selected) == target.listElement();
            status = matches ? "COMPATIBLE" : "INCOMPATIBLE";
            reason =
                matches
                    ? "Matching observable list element type: " + target.listElement().getName()
                    : "Observable list element types differ.";
          } else if (Collection.class.isAssignableFrom(source)
              || Collection.class.isAssignableFrom(value)
              || Map.class.isAssignableFrom(source)
              || Map.class.isAssignableFrom(value)) {
            status = "UNRESOLVED";
            reason =
                "Collection variance requires further metadata; use Repeat/Table for Model"
                    + " collections.";
          } else {
            Class<?> a = box(source), b = box(value);
            boolean view = b.isAssignableFrom(a), back = a.isAssignableFrom(b);
            boolean ok =
                direction.equals("view") ? view : direction.equals("model") ? back : view && back;
            status = ok ? "COMPATIBLE" : "CONVERTER_REQUIRED";
            reason =
                ok
                    ? (constrained
                        ? "Compatible with the Component's declared Model."
                        : "Declared types support " + direction + " binding.")
                    : "Declared types do not support "
                        + direction
                        + " binding; a compatible Converter is required.";
          }
          targets.add(
              new Target(id, property, value == null ? "?" : value.getName(), status, reason));
        }
      } catch (ClassNotFoundException | LinkageError ex) {
        diagnostics.add(id + ": unavailable target type: " + ex.getMessage());
      }
    }
    targets.sort(
        Comparator.comparingInt(
                (Target t) ->
                    List.of("COMPATIBLE", "UNRESOLVED", "CONVERTER_REQUIRED", "INCOMPATIBLE")
                        .indexOf(t.status()))
            .thenComparing(Target::control)
            .thenComparing(Target::property));
    // Validate every declaration. Bound only the suggestions sent to the editor.
    if (targets.size() > 2048) {
      targets.sort(Comparator.comparing(t -> !t.control().equals(selectedControl)));
      diagnostics.add(
          "Showing 2048 of "
              + targets.size()
              + " target properties. Select a control in the form inspector to edit its bindings.");
      targets.subList(2048, targets.size()).clear();
    }
    var converters = new ConverterDiscovery(loader);
    var chosen = targetTypes.get(selectedControl + "." + selectedProperty);
    var candidates =
        bypassesConverter(selected)
            ? List.<BindingMetadata.Converter>of()
            : converters.candidates(source, chosen == null ? null : chosen.type(), direction);
    repeats = new RepeatDiscovery(loader, attributes, owner, incompleteModel, controlTypes, ids);
    var tables = new TableDiscovery(loader, repeats, modelType, owner);
    var commands = commandPaths();
    var problems = new ArrayList<>(validate(doc, imports, ids, converters, commands));
    problems.addAll(tables.validate(doc));
    var componentOptions = repeats.candidates(selected);
    for (var a : attributes)
      if (a.path().equals(selected) && a.kind().equals("COMPLEX"))
        componentOptions = repeats.modelCandidates(a.type());
    return new BindingMetadata(
        model,
        selected,
        direction,
        attributes,
        targets,
        diagnostics,
        candidates,
        problems,
        owner.controller == null ? "" : owner.controller.getName(),
        owner.viewModel == null ? "" : owner.viewModel.getName(),
        owner.methods(chosen == null ? null : chosen.type()),
        repeats.collections(),
        componentOptions,
        repeats.panes(),
        tables.collections(),
        tables.rows(selected),
        tables.columns(selected),
        commands,
        controlTypes.entrySet().stream()
            .filter(e -> commandTarget(e.getValue()))
            .map(Map.Entry::getKey)
            .sorted()
            .toList());
  }

  private List<String> commandPaths() {
    if (owner.viewModel == null) return List.of();
    return Arrays.stream(owner.viewModel.getMethods())
        .filter(
            m ->
                !Modifier.isStatic(m.getModifiers())
                    && m.getParameterCount() == 0
                    && m.getName().startsWith("get")
                    && m.getName().length() > 3
                    && de.neitzel.fx.view.Command.class.isAssignableFrom(m.getReturnType()))
        .map(m -> java.beans.Introspector.decapitalize(m.getName().substring(3)))
        .distinct()
        .sorted()
        .toList();
  }

  private static boolean commandTarget(Class<?> type) {
    return type != null
        && (javafx.scene.control.ButtonBase.class.isAssignableFrom(type)
            || javafx.scene.control.MenuItem.class.isAssignableFrom(type));
  }

  private void selectOwner(Document doc, List<String> imports, String resource, Class<?> model)
      throws Exception {
    Element root = doc.getDocumentElement();
    boolean component = FX.equals(root.getNamespaceURI()) && "root".equals(root.getLocalName());
    String controllerName = root.getAttributeNS(FX, "controller");
    Class<?> controller = null;
    boolean unresolved = false;
    try {
      if (component) {
        if (!controllerName.isEmpty())
          selectionProblems.add(
              new Problem(
                  "",
                  "",
                  "ERROR",
                  "Component FXML cannot declare fx:controller; the Component is its Controller"));
        if (resource.matches("[a-zA-Z0-9_$/]+[.]fxml") && !resource.contains("..")) {
          controller = load(resource.substring(0, resource.length() - 5).replace('/', '.'));
          if (!resolve(root, imports).isAssignableFrom(controller)) {
            selectionProblems.add(
                new Problem("", "", "ERROR", "Component class is incompatible with fx:root type"));
          }
        } else unresolved = true;
      } else if (!controllerName.isEmpty()) controller = load(controllerName);
    } catch (ClassNotFoundException | LinkageError ex) {
      unresolved = true;
      selectionProblems.add(
          new Problem(
              "",
              "",
              component ? "WARNING" : "ERROR",
              "Controller type unavailable: " + ex.getMessage()));
    }
    if (component && controller == null)
      diagnostics.add("Component Controller requires its captured FXML resource identity");
    owner = new ControllerMetadata(controller, unresolved, model);
  }

  private void additionalProperties(Class<?> vm) throws Exception {
    for (Method m : vm.getMethods()) {
      if (m.getParameterCount() != 0
          || !m.getName().endsWith("Property")
          || !ObservableValue.class.isAssignableFrom(m.getReturnType())
          || Modifier.isStatic(m.getModifiers())
          || m.isBridge()
          || m.isSynthetic()) continue;
      String name = m.getName().substring(0, m.getName().length() - 8);
      if (name.isEmpty() || paths.containsKey(name)) continue;
      Class<?> element = listElement(m);
      if (element != null) listElements.put(name, element);
      Class<?> value = propertyType(m.getGenericReturnType(), Map.of());
      Class<?> getter = valueType(vm, name);
      if (value == Number.class && getter != null && Number.class.isAssignableFrom(box(getter)))
        value = getter;
      else if (value != null && getter != null && box(value) != box(getter)) value = null;
      boolean readOnly = !Property.class.isAssignableFrom(m.getReturnType());
      if (readOnly) readOnlySources.add(name);
      paths.put(name, value == null ? Object.class : value);
      attributes.add(
          new Attribute(
              name,
              value == null ? "?" : value.getName(),
              readOnly
                  ? "READ_ONLY"
                  : value == null || value == Object.class ? "UNRESOLVED" : "VIEWMODEL",
              ""));
      if (attributes.size() > 256) throw new IOException("Too many ViewModel properties");
    }
  }

  private boolean bypassesConverter(String path) {
    return attributes.stream()
        .anyMatch(a -> a.path().equals(path) && Set.of("COMPLEX", "COLLECTION").contains(a.kind()));
  }

  private static String propertyValue(Element declaration, String name) {
    if (declaration.hasAttribute(name)) return declaration.getAttribute(name);
    for (Node n = declaration.getFirstChild(); n != null; n = n.getNextSibling())
      if (n instanceof Element child && child.getTagName().equals(name))
        return child.getTextContent().trim();
    return "";
  }

  private List<Problem> validate(
      Document doc,
      List<String> imports,
      Set<String> ids,
      ConverterDiscovery converters,
      List<String> commands)
      throws Exception {
    var problems = new ArrayList<Problem>(selectionProblems);
    problems.addAll(owner.problems);
    var occupied = new HashSet<String>();
    var commandControls = new TreeSet<String>();
    var nodes = doc.getElementsByTagName("*");
    for (int i = 0; i < nodes.getLength(); i++) {
      var e = (Element) nodes.item(i);
      if (!library(e, "DirectBinding", imports)
          && !library(e, "ComputedBinding", imports)
          && !library(e, "CommandBinding", imports)
          && !library(e, "Repeat", imports)) continue;
      Node parent = e.getParentNode();
      if (parent instanceof Element p && p.getTagName().equals("elements"))
        parent = p.getParentNode();
      if (!(parent instanceof Element list)
          || !library(list, "BindingList", imports)
          || !(list.getParentNode() instanceof Element define)
          || !FX.equals(define.getNamespaceURI())
          || !"define".equals(define.getLocalName())
          || define.getParentNode() != doc.getDocumentElement()) continue;
      if (library(e, "Repeat", imports)) {
        String pane = e.getAttribute("pane");
        boolean nested = false;
        for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling())
          if (n instanceof Element) nested = true;
        if (nested)
          problems.add(
              new Problem(pane, "children", "WARNING", "Nested Repeat requires Source review"));
        else {
          if (!occupied.add("Repeat:" + pane))
            problems.add(new Problem(pane, "children", "ERROR", "Duplicate Repeat pane"));
          problems.addAll(
              repeats.validate(pane, e.getAttribute("collection"), e.getAttribute("component")));
        }
        continue;
      }
      String control = propertyValue(e, "control"),
          property = propertyValue(e, "property"),
          key = control + "." + property;
      if (library(e, "CommandBinding", imports)) {
        String path = propertyValue(e, "path");
        if (!ids.contains(control))
          problems.add(
              new Problem(control, "command", "ERROR", "Unknown Command target fx:id: " + control));
        else if (!commandTarget(controlTypes.get(control)))
          problems.add(
              new Problem(
                  control,
                  "command",
                  "ERROR",
                  "Command target must be a ButtonBase or MenuItem: " + control));
        if (path.isBlank() || path.contains("."))
          problems.add(
              new Problem(control, "command", "ERROR", "Expected a simple Command path: " + path));
        else if (!commands.contains(path))
          problems.add(new Problem(control, "command", "ERROR", "Unknown Command path: " + path));
        if (!commandControls.add(control))
          problems.add(
              new Problem(
                  control,
                  "command",
                  "ERROR",
                  "Duplicate Command binding for disable and onAction"));
        if (actionHandlers.contains(control))
          problems.add(
              new Problem(
                  control, "command", "ERROR", "Command conflicts with existing onAction handler"));
        continue;
      }
      if (!occupied.add(key))
        problems.add(new Problem(control, property, "ERROR", "Duplicate binding target"));

      boolean nested = false;
      for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling())
        if (n instanceof Element) nested = true;
      if (nested) {
        problems.add(
            new Problem(control, property, "WARNING", "Nested declaration requires Source review"));
        continue;
      }
      if (library(e, "ComputedBinding", imports)) {
        var target = targetTypes.get(key);
        if (!ids.contains(control))
          problems.add(new Problem(control, property, "ERROR", "Unknown control: " + control));
        else if (target == null)
          problems.add(
              new Problem(control, property, "ERROR", "No discoverable JavaFX property: " + key));
        else if (!target.writable())
          problems.add(
              new Problem(
                  control,
                  property,
                  "ERROR",
                  "Computed target requires a writable JavaFX Property"));
        else {
          var problem = owner.validate(control, property, e.getAttribute("method"), target.type());
          if (problem != null) problems.add(problem);
        }
        continue;
      }
      String path = e.getAttribute("path"),
          direction = e.getAttribute("direction"),
          converter = e.getAttribute("converter");
      if (!converter.isEmpty() && bypassesConverter(path)) {
        problems.add(
            new Problem(
                control,
                property,
                "WARNING",
                "Runtime bypasses Converters for complex and collection Attributes"));
        converter = "";
      }
      String severity = "", message = "";
      Class<?> source = paths.get(path);
      TargetType target = targetTypes.get(key);
      if (!Set.of("view", "model", "both").contains(direction)) {
        severity = "ERROR";
        message = "Invalid direction";
      } else if (!ids.contains(control)) {
        severity = "ERROR";
        message = "Unknown control: " + control;
      } else if (target == null) {
        severity =
            diagnostics.stream().anyMatch(d -> d.startsWith(control + ":")) ? "WARNING" : "ERROR";
        message = "No discoverable JavaFX property: " + key;
      } else if (!target.writable()) {
        severity = "ERROR";
        message = "Runtime requires a writable JavaFX Property";
      } else if (readOnlySources.contains(path) && !direction.equals("view")) {
        severity = "ERROR";
        message = "Read-only source " + path + " requires direction=view";
      } else if (source == null) {
        severity = incompleteModel ? "WARNING" : "ERROR";
        message = "Unknown or unresolved Model path: " + path;
      } else if (owner.dynamicProperties || owner.unknownController) {
        severity = "WARNING";
        message =
            "Unresolved ViewModel selection or dynamic property resolver requires runtime"
                + " validation";
      } else if (!converter.isEmpty()) {
        var c = converters.check(converter, source, target.type(), direction);
        if (!c.status().equals("COMPATIBLE")) {
          severity = c.status().equals("UNVERIFIED") ? "WARNING" : "ERROR";
          message = converter + ": " + c.reason();
        }
      } else if (knownListPair(path, target, direction)) {
        if (listElements.get(path) != target.listElement()) {
          severity = "ERROR";
          message = "Observable list element types differ.";
        }
      } else if (target.type() == null
          || source == Object.class
          || target.type() == Object.class
          || Collection.class.isAssignableFrom(source)
          || Collection.class.isAssignableFrom(target.type())
          || Map.class.isAssignableFrom(source)
          || Map.class.isAssignableFrom(target.type())) {
        severity = "WARNING";
        message = "Value types require additional metadata";
      } else {
        Class<?> a = box(source), b = box(target.type());
        if ((!direction.equals("model") && !b.isAssignableFrom(a))
            || (!direction.equals("view") && !a.isAssignableFrom(b))) {
          severity = "ERROR";
          message = "Incompatible value types; select a compatible Converter";
        }
      }
      if (!severity.isEmpty()) problems.add(new Problem(control, property, severity, message));
    }
    for (String control : commandControls)
      for (String endpoint : List.of("disable", "onAction"))
        if (occupied.contains(control + "." + endpoint))
          problems.add(
              new Problem(
                  control,
                  "command",
                  "ERROR",
                  "Command conflicts with another binding for " + endpoint));
    return problems;
  }

  private boolean library(Element e, String simple, List<String> imports) {
    String name = "de.neitzel.fx.view." + simple;
    if (e.getTagName().equals(name)) return true;
    if (!e.getTagName().equals(simple)) return false;
    try {
      return resolve(e, imports).getName().equals(name);
    } catch (Exception | LinkageError ignored) {
      return false;
    }
  }

  private static boolean defined(Element e) {
    for (Node n = e; n instanceof Element a; n = n.getParentNode())
      if (FX.equals(a.getNamespaceURI()) && a.getLocalName().equals("define")) return true;
    return false;
  }

  private Class<?> resolve(Element e, List<String> imports) throws Exception {
    String tag = e.getTagName();
    if (FX.equals(e.getNamespaceURI()) && e.getLocalName().equals("root"))
      tag = e.getAttribute("type");
    if (tag.contains(".")) return load(tag);
    var candidates = new HashSet<Class<?>>();
    for (String imp : imports) {
      try {
        if (imp.endsWith(".*")) candidates.add(load(imp.substring(0, imp.length() - 1) + tag));
        else if (imp.endsWith("." + tag)) candidates.add(load(imp));
      } catch (ClassNotFoundException ignored) {
      }
    }
    if (candidates.size() != 1) throw new ClassNotFoundException("No unique import for " + tag);
    return candidates.iterator().next();
  }

  static Class<?> propertyType(Type type, Map<TypeVariable<?>, Type> inherited) {
    Class<?> raw;
    var bindings = new HashMap<>(inherited);
    if (type instanceof ParameterizedType p && p.getRawType() instanceof Class<?> c) {
      raw = c;
      for (int i = 0; i < c.getTypeParameters().length; i++) {
        Type argument = p.getActualTypeArguments()[i];
        if (argument instanceof TypeVariable<?> v) argument = bindings.getOrDefault(v, v);
        bindings.put(c.getTypeParameters()[i], argument);
      }
    } else if (type instanceof Class<?> c) raw = c;
    else return null;
    if (raw == ObservableValue.class) {
      Type value = bindings.get(raw.getTypeParameters()[0]);
      return value instanceof Class<?> c
          ? c
          : value instanceof ParameterizedType p && p.getRawType() instanceof Class<?> c ? c : null;
    }
    for (Type parent : raw.getGenericInterfaces()) {
      Class<?> value = propertyType(parent, bindings);
      if (value != null) return value;
    }
    return raw.getGenericSuperclass() == null
        ? null
        : propertyType(raw.getGenericSuperclass(), bindings);
  }

  private static Class<?> valueType(Class<?> control, String name) {
    String suffix = Character.toUpperCase(name.charAt(0)) + name.substring(1);
    for (String prefix : List.of("get", "is"))
      try {
        Method m = control.getMethod(prefix + suffix);
        if (!Modifier.isStatic(m.getModifiers()) && m.getReturnType() != void.class)
          return m.getReturnType();
      } catch (NoSuchMethodException ignored) {
      }
    return null;
  }

  static Class<?> box(Class<?> c) {
    if (!c.isPrimitive()) return c;
    return Map.<Class<?>, Class<?>>of(
            int.class,
            Integer.class,
            long.class,
            Long.class,
            double.class,
            Double.class,
            float.class,
            Float.class,
            boolean.class,
            Boolean.class,
            byte.class,
            Byte.class,
            short.class,
            Short.class,
            char.class,
            Character.class)
        .getOrDefault(c, c);
  }
}
