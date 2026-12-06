package de.neitzel.fxdesigner.target;

import static de.neitzel.fxdesigner.target.BindingDiscovery.FX;
import static de.neitzel.fxdesigner.target.BindingDiscovery.propertyValue;

import de.neitzel.fx.view.ViewModel;
import java.beans.PropertyDescriptor;
import java.io.IOException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.URL;
import java.util.Collections;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javafx.beans.value.ObservableValue;
import javafx.fxml.FXML;
import javafx.scene.Node;
import org.w3c.dom.Element;
import org.w3c.dom.ProcessingInstruction;

/** Resolves Neitzel declarations in a disposable JVM using compiled application types. */
public final class NativeBindingMetadata {
  /** Package owning the declarative binding and grid classes. */
  private static final String VIEW_PACKAGE = "de.neitzel.fx.view.";
  /** Neitzel declarations that require signatures beyond the generic FXML processor. */
  private static final Set<String> DECLARATIONS =
      Set.of("DirectBinding", "ComputedBinding", "CommandBinding", "Repeat", "Table", "DataGrid");

  /** Lookup and invocation operations identified in this run. */
  private final NativeReflection reflection = new NativeReflection();
  /** Application loader, including the module output and its packaged dependencies. */
  private final ClassLoader loader;
  /** Compiled application output, used to identify stale local resource copies. */
  private final Path classes;
  /** Current source-owned FXML inventory, before accessing processed output. */
  private final Set<String> moduleViews = new HashSet<>();
  /** Completed documents, including their observable nodes for enclosing includes. */
  private final Map<String, ViewShape> views = new HashMap<>();
  /** Documents currently being inspected. */
  private final Set<String> activeViews = new HashSet<>();
  /** Model types already traversed, including cyclic child graphs. */
  private final Set<Class<?>> visitedModels = new HashSet<>();
  /** Explicit selections by resource and role. */
  private final Map<String, String> mappings = new HashMap<>();

  /** Resolved object and observable classes of a processed document.
   * @param root concrete root object type assigned to an include's local identifier
   * @param nodes observable node classes present on initial View load
   */
  private record ViewShape(Class<?> root, Set<Class<?>> nodes) {}

  /** Constructs a new application scan.
   * @param loader effective compiled application classpath
   * @param classes application output directory
   */
  private NativeBindingMetadata(ClassLoader loader, Path classes) {
    this.loader = loader;
    this.classes = classes;
  }

  /**
   * Reads the goal's private invocation manifest and writes its native JSON.
   * Each row is an FXML resource or a mapping prefixed by `type=`.
   *
   * @param args output JSON path, invocation manifest and application output directory
   * @throws Exception if compilation signatures, resources or mappings cannot be verified
   */
  public static void main(String[] args) throws Exception {
    generate(Path.of(args[0]), Path.of(args[1]), NativeBindingMetadata.class.getClassLoader(), Path.of(args[2]));
  }

  /** Writes a fresh metadata snapshot for the supplied resource inventory.
   * @param output generated JSON path
   * @param manifest argument inventory from Maven
   * @param loader effective compiled application classpath
   * @param classes application output directory
   * @throws Exception if a declarative operation cannot be verified
   */
  static void generate(Path output, Path manifest, ClassLoader loader, Path classes) throws Exception {
    var scan = new NativeBindingMetadata(loader, classes.toRealPath());
    var resources = new ArrayList<String>();
    for (String line : Files.readAllLines(manifest)) {
      if (!line.startsWith("type=")) {
        resources.add(line);
        continue;
      }
      String mapping = line.substring(5);
      int separator = mapping.indexOf('=');
      if (separator <= 0 || !mapping.substring(0, separator).contains("#")
          || separator == mapping.length() - 1
          || scan.mappings.putIfAbsent(mapping.substring(0, separator),
              mapping.substring(separator + 1)) != null) {
        throw new IllegalArgumentException("Invalid or duplicate resourceTypes mapping: " + mapping);
      }
    }
    scan.moduleViews.addAll(resources);
    for (String resource : resources) scan.view(resource);
    if (!scan.mappings.isEmpty()) {
      throw new IllegalArgumentException("Unused resourceTypes mappings: " + scan.mappings.keySet());
    }
    Files.writeString(output, scan.reflection.json());
  }

  /** Inspects one document and any linked FXML components.
   * @param resource classpath resource path
   * @return concrete root type and observable node classes
   * @throws Exception if declarative runtime types cannot be determined
   */
  private ViewShape view(String resource) throws Exception {
    var previous = views.get(resource);
    if (previous != null) return previous;
    if (!activeViews.add(resource)) throw new IOException("Cyclic FXML include: " + resource);
    try {
      var shape = scanView(resource);
      views.put(resource, shape);
      return shape;
    } catch (Exception | LinkageError error) {
      throw new IOException(resource + ": " + error.getMessage(), error);
    } finally {
      activeViews.remove(resource);
    }
  }

  /** Resolves the owners, controls, bindings and rows of one document.
   * @param resource classpath path of the FXML resource
   * @return concrete root type and observable node classes
   * @throws Exception if the document or one of its declared operations cannot be resolved
   */
  private ViewShape scanView(String resource) throws Exception {
    var url = locate(resource);
    if (url == null) throw new IOException("FXML resource unavailable");
    String xml;
    try (var in = url.openStream()) {
      xml = new String(in.readNBytes(512 * 1024 + 1), StandardCharsets.UTF_8);
    }
    var document = BindingDiscovery.parse(xml);
    Element root = document.getDocumentElement();
    var imports = new ArrayList<String>();
    for (var node = document.getFirstChild(); node != null; node = node.getNextSibling()) {
      if (node instanceof ProcessingInstruction pi && pi.getTarget().equals("import")) {
        imports.add(pi.getData().trim());
      }
    }
    String controllerName = root.getAttributeNS(FX, "controller");
    if (controllerName.isEmpty() && FX.equals(root.getNamespaceURI()) && root.getLocalName().equals("root")) {
      controllerName = resource.substring(0, resource.length() - 5).replace('/', '.');
    }
    Class<?> controller = selected(resource, "controller", controllerName);
    Class<?> model = selected(resource, "model", BindingDiscovery.model(document));
    Class<?> vm = selected(resource, "viewModel", "");
    if (controller != null || model != null || vm != null) {
      var owner = new ControllerMetadata(controller, false, model, vm);
      if (owner.viewModel == null || owner.problems.stream().anyMatch(problem -> problem.severity().equals("ERROR"))) {
        throw new IllegalArgumentException("Cannot resolve ViewModel; " + owner.problems);
      }
      vm = owner.viewModel;
    }
    if (controller != null) controller(controller);
    reflection.resource(resource);
    // FxmlControllers uses JAXP service lookup before FXMLLoader sees the document.
    reflection.resource("META-INF/services/javax.xml.parsers.DocumentBuilderFactory");

    Class<?> rootType = null;
    var controls = new HashMap<String, Class<?>>();
    var observableNodes = new HashSet<Class<?>>();
    var bindings = new ArrayList<Element>();
    var elements = document.getElementsByTagName("*");
    if (elements.getLength() > 4096) throw new IOException("Too many FXML elements");
    for (int i = 0; i < elements.getLength(); i++) {
      var element = (Element) elements.item(i);
      if (FX.equals(element.getNamespaceURI()) && "include".equals(element.getLocalName())) {
        String source = element.getAttribute("source");
        int slash = resource.lastIndexOf('/');
        String linked = source.startsWith("/") ? source.substring(1) : resource.substring(0, slash + 1) + source;
        String path = Path.of(linked).normalize().toString().replace('\\', '/');
        if (path.isBlank() || path.startsWith("../")) throw new IOException("Invalid include: " + source);
        ViewShape included = view(path);
        if (included.root() == null) throw new IOException("Cannot resolve include root: " + path);
        if (element == root) rootType = included.root();
        indexControl(controls, element, included.root());
        observableNodes.addAll(included.nodes());
        continue;
      }
      String tag = element.getTagName();
      String local = tag.substring(tag.lastIndexOf('.') + 1);
      boolean fxmlRoot = element == root && FX.equals(element.getNamespaceURI());
      if (!fxmlRoot && (FX.equals(element.getNamespaceURI()) || local.isEmpty()
          || !Character.isUpperCase(local.charAt(0)))) continue;
      Class<?> declared = fxmlRoot && controller != null ? controller
          : BindingDiscovery.resolve(element, imports, loader);
      Class<?> type = controlType(resource, element, declared);
      if (element == root) rootType = type;
      indexControl(controls, element, type);
      if (Node.class.isAssignableFrom(type)) observableNodes.add(type);
      if (type.getName().startsWith(VIEW_PACKAGE) && DECLARATIONS.contains(local)) bindings.add(element);
      var component = componentIfPresent(type, resource);
      if (component != null) observableNodes.addAll(component.nodes());
      if (controller != null) handlers(controller, element);
    }
    if (model != null && !bindings.isEmpty()) model(model);
    if (vm != null && !vm.getName().equals(VIEW_PACKAGE + "ViewModel")) {
      reflection.type(vm.getName());
      for (var constructor : vm.getDeclaredConstructors()) {
        if (constructor.getParameterCount() == 1 && !constructor.getParameterTypes()[0].isPrimitive()) {
          reflection.callable(vm, constructor);
        }
      }
    }
    for (Element binding : bindings) {
      try {
        bind(binding, resource, controls, observableNodes, controller, model, vm);
      } catch (Exception | LinkageError error) {
        String declaration = binding.getTagName();
        String id = binding.getAttributeNS(FX, "id");
        throw new IOException(declaration + (id.isEmpty() ? "" : "#" + id) + ": " + error.getMessage(), error);
      }
    }
    return new ViewShape(rootType, Set.copyOf(observableNodes));
  }

  /** Resolves a concrete control from the declared type, static FXML factory or explicit mapping.
   * @param resource owning FXML path
   * @param element FXML control declaration
   * @param declared type selected by FXMLLoader before invoking a factory
   * @return the control type used for reflective property resolution
   * @throws Exception if a factory or mapped result cannot fulfill the declaration
   */
  private Class<?> controlType(String resource, Element element, Class<?> declared) throws Exception {
    String id = element.getAttributeNS(FX, "id");
    Class<?> mapped = id.isEmpty() ? null : selected(resource, "control." + id, "");
    String factoryName = element.getAttributeNS(FX, "factory");
    Class<?> effective = declared;
    if (!factoryName.isEmpty()) {
      Method factory = declared.getMethod(factoryName);
      if (!Modifier.isStatic(factory.getModifiers())) {
        throw new IllegalArgumentException("FXML factory is not static: " + factory);
      }
      reflection.callable(declared, factory);
      effective = factory.getReturnType();
      if (mapped == null && effective == Object.class && !id.isEmpty()) {
        throw unresolved("control." + id, "FXML factory " + factoryName);
      }
    }
    if (mapped != null && !effective.isAssignableFrom(mapped)) {
      throw new IllegalArgumentException("Mapped control for fx:id=" + id
          + " cannot be assigned to " + effective.getName());
    }
    return mapped == null ? effective : mapped;
  }

  /** Indexes an actual control type at the ID exposed to the surrounding document.
   * @param controls the surrounding document's resolved control types
   * @param element FXML element exposing the ID
   * @param type type exposed by the object or included root
   */
  private static void indexControl(Map<String, Class<?>> controls, Element element, Class<?> type) {
    String id = element.getAttributeNS(FX, "id");
    if (!id.isEmpty() && controls.putIfAbsent(id, type) != null) {
      throw new IllegalArgumentException("Duplicate fx:id: " + id);
    }
  }

  /** Adds the precisely named methods, child types or resources used by one declaration.
   * @param declaration FXML binding, table or grid
   * @param resource owning FXML path
   * @param controls concrete controls by id
   * @param nodes concrete node classes present when Computed bindings attach
   * @param controller FXML callback owner
   * @param model application Model class
   * @param vm effective ViewModel class
   * @throws Exception if the declaration's operation cannot be statically resolved
   */
  private void bind(Element declaration, String resource, Map<String, Class<?>> controls,
      Set<Class<?>> nodes, Class<?> controller, Class<?> model, Class<?> vm) throws Exception {
    String tag = declaration.getTagName();
    String path = propertyValue(declaration, "path");
    switch (tag.substring(tag.lastIndexOf('.') + 1)) {
      case "DirectBinding" -> {
        if (model == null && (vm == null || ViewModel.class.isAssignableFrom(vm))) {
          throw unresolved("model", path);
        }
        property(controls.get(propertyValue(declaration, "control")), propertyValue(declaration, "property"));
        source(model, vm, path);
        String converter = propertyValue(declaration, "converter");
        if (!converter.isEmpty()) reflection.type(load(converter).getName());
      }
      case "ComputedBinding" -> {
        if (model == null) throw unresolved("model", "ComputedBinding");
        property(controls.get(propertyValue(declaration, "control")), propertyValue(declaration, "property"));
        String method = propertyValue(declaration, "method");
        method(controller, method.startsWith("#") ? method.substring(1) : method);
        if (vm != null) observableProperties(vm);
        for (Class<?> node : nodes) observableProperties(node);
      }
      case "CommandBinding" -> {
        if (vm == null) throw unresolved("viewModel", path);
        method(vm, "get" + capitalize(path));
      }
      case "Repeat", "Table" -> {
        if (model == null) throw unresolved("model", propertyValue(declaration, "collection"));
        boolean repeat = tag.endsWith("Repeat");
        Class<?> component = load(propertyValue(declaration, repeat ? "component" : "row"));
        method(component, "modelProperty");
        String componentResource = componentResource(component);
        if (locate(componentResource) == null) {
          throw new IOException("Missing component FXML " + componentResource);
        }
        if (!activeViews.contains(componentResource)) view(componentResource);
        Class<?> row = rowType(declaration, resource, model);
        if (row == null) throw unresolved("row." + declaration.getAttributeNS(FX, "id"),
            propertyValue(declaration, "collection"));
        model(row);
        if (!repeat) {
          var columns = declaration.getElementsByTagName("*");
          for (int i = 0; i < columns.getLength(); i++) {
            var column = (Element) columns.item(i);
            String member = propertyValue(column, "attribute");
            if (!member.isEmpty()) accessor(row, member);
          }
        }
      }
      case "DataGrid" -> grid(declaration, rowType(declaration, resource, model));
      default -> throw new IllegalArgumentException("Unknown binding declaration " + tag);
    }
  }

  /** Registers declared DataGrid attributes using the column IDs only to select grouping columns.
   * @param declaration DataGrid FXML element
   * @param row resolved row type, if declared
   * @throws Exception if a reflected row operation or grouping column cannot be resolved
   */
  private void grid(Element declaration, Class<?> row) throws Exception {
    String key = propertyValue(declaration, "keyAttribute");
    if (!key.isEmpty()) accessor(requireRow(declaration, row), key);
    var groups = new HashSet<String>();
    for (String group : propertyValue(declaration, "groupBy").split(",")) {
      if (!group.isBlank()) groups.add(group.strip());
    }
    var columns = declaration.getElementsByTagName("*");
    for (int i = 0; i < columns.getLength(); i++) {
      var column = (Element) columns.item(i);
      if (!column.getTagName().endsWith("DataGridColumn")) continue;
      String id = propertyValue(column, "id");
      String value = propertyValue(column, "attribute");
      if (value.isEmpty()) value = id;
      if (!value.isEmpty()) accessor(requireRow(declaration, row), value);
      String group = propertyValue(column, "groupAttribute");
      groups.remove(id);
      if (!group.isEmpty()) accessor(requireRow(declaration, row), group);
    }
    if (!groups.isEmpty()) throw new IllegalArgumentException("Unknown DataGrid grouping columns: " + groups);
  }

  /** Requires a concrete DataGrid row when a reflective attribute was declared.
   * @param declaration grid element
   * @param row resolved row class, if any
   * @return concrete row
   */
  private Class<?> requireRow(Element declaration, Class<?> row) {
    if (row == null) throw unresolved("row." + declaration.getAttributeNS(FX, "id"), "DataGrid attribute");
    return row;
  }

  /** Resolves the configured row type or an ordinary Model collection's compiled element signature.
   * @param declaration table, repeat or grid
   * @param resource owning FXML
   * @param model application Model
   * @return row class or null when the type is not statically declared
   * @throws Exception if a type or declared collection cannot be inspected
   */
  private Class<?> rowType(Element declaration, String resource, Class<?> model) throws Exception {
    Class<?> mapped = selected(resource, "row." + declaration.getAttributeNS(FX, "id"), "");
    if (mapped != null) return mapped;
    String collection = propertyValue(declaration, "collection");
    if (model == null || collection.isEmpty()) return null;
    Method getter = bean(model, collection).getReadMethod();
    if (getter == null) return null;
    String item = BindingDiscovery.element(getter.getGenericReturnType());
    return item.isEmpty() || item.equals("java.lang.Object") ? null : load(item);
  }

  /** Resolves a Model source path or an explicit observable on its ViewModel.
   * @param model starting Model
   * @param vm ViewModel used for computed attributes
   * @param path declared dotted attribute path
   * @throws Exception if the attribute is unavailable
   */
  private void source(Class<?> model, Class<?> vm, String path) throws Exception {
    if (vm != null && !ViewModel.class.isAssignableFrom(vm)) {
      if (path.contains(".")) {
        throw new IllegalArgumentException("Replacement ViewModel requires a single attribute: " + path);
      }
      method(vm, path + "Property");
      return;
    }
    if (path.equals("latestMessage")) return;
    Class<?> receiver = model;
    for (String name : path.split("\\.")) {
      PropertyDescriptor property = findBean(receiver, name);
      if (property == null || property.getReadMethod() == null || property.getWriteMethod() == null) {
        Class<?> owner = receiver == model ? vm
            : new ControllerMetadata(null, false, receiver).viewModel;
        method(owner, name + "Property");
        return;
      }
      receiver = property.getPropertyType();
    }
  }

  /** Registers all read-write Bean operations that the ViewModel constructor discovers.
   * @param type concrete Model being inspected
   * @throws Exception if the model signatures cannot be verified
   */
  private void model(Class<?> type) throws Exception {
    if (!visitedModels.add(type) || BindingDiscovery.simple(type) || type == Object.class) return;
    beanLookups(type);
    for (var property : BindingDiscovery.nativeBeans(type, loader)) {
      if (property.getReadMethod() == null || property.getWriteMethod() == null
          || property.getPropertyType() == null) continue;
      reflection.callable(type, property.getReadMethod());
      reflection.callable(type, property.getWriteMethod());
      model(property.getPropertyType());
    }
  }

  /** Adds actual Bean and optional introspection lookup names for a concrete class.
   * @param type receiver of JDK bean introspection
   */
  private void beanLookups(Class<?> type) {
    for (Class<?> current = type; current != null && current != Object.class; current = current.getSuperclass()) {
      reflection.type(current.getName());
      reflection.type(current.getName() + "BeanInfo");
      reflection.type(current.getName() + "Customizer");
    }
    reflection.type("java.beans.PropertyVetoException");
  }

  /** Registers a row accessor, including an ordinary Record component method.
   * @param row concrete row type
   * @param name column or key attribute
   * @throws Exception if the declared name has no readable access path
   */
  private void accessor(Class<?> row, String name) throws Exception {
    beanLookups(row);
    var property = findBean(row, name);
    if (property != null && property.getReadMethod() != null) {
      reflection.callable(row, property.getReadMethod());
    } else {
      method(row, name);
    }
  }

  /** Returns a compiled Bean descriptor or identifies the missing source.
   * @param type Model type
   * @param name exact property name
   * @return compiled property descriptor
   * @throws Exception if the descriptor cannot be found
   */
  private PropertyDescriptor bean(Class<?> type, String name) throws Exception {
    var descriptor = findBean(type, name);
    if (descriptor == null) throw new IllegalArgumentException("No Bean attribute " + type.getName() + "." + name);
    return descriptor;
  }

  /** Finds an optional compiled Bean descriptor from the existing Designer discovery.
   * @param type receiver type
   * @param name exact property name
   * @return descriptor or null when an observable/record accessor is used instead
   * @throws Exception if Model signatures cannot be examined
   */
  private PropertyDescriptor findBean(Class<?> type, String name) throws Exception {
    return BindingDiscovery.nativeBeans(type, loader).stream()
        .filter(p -> p.getName().equals(name)).findFirst().orElse(null);
  }

  /** Registers a target property's exact no-argument JavaFX accessor.
   * @param control concrete control from the FXML namespace
   * @param name property expressed by the declaration
   * @throws Exception if the target or its accessor cannot be found
   */
  private void property(Class<?> control, String name) throws Exception {
    method(control, name + "Property");
  }

  /** Registers the public observable accessors used by the Computed invalidation algorithm.
   * @param type concrete Model or node receiver
   */
  private void observableProperties(Class<?> type) {
    reflection.type(type.getName());
    for (Method method : type.getMethods()) {
      if (method.getParameterCount() == 0 && method.getName().endsWith("Property")
          && ObservableValue.class.isAssignableFrom(method.getReturnType())) {
        reflection.callable(type, method);
      }
    }
  }

  /** Registers an FXML owner's no-argument constructor, injected fields and annotated callbacks.
   * @param type FXML owner or Component
   */
  private void controller(Class<?> type) {
    reflection.type(type.getName());
    for (var constructor : type.getDeclaredConstructors()) {
      if (constructor.getParameterCount() == 0) reflection.callable(type, constructor);
    }
    for (Class<?> current = type; current != null && current != Object.class; current = current.getSuperclass()) {
      for (var field : current.getDeclaredFields()) {
        if (field.isAnnotationPresent(FXML.class)) reflection.field(field);
      }
      for (Method method : current.getDeclaredMethods()) {
        if (method.isAnnotationPresent(FXML.class)) reflection.callable(current, method);
      }
      if (current.getPackageName().startsWith("javafx.") || current.getPackageName().startsWith("java.")) break;
    }
  }

  /** Registers callbacks named directly by FXML event attributes.
   * @param owner concrete FXML controller
   * @param element FXML element defining attributes
   */
  private void handlers(Class<?> owner, Element element) {
    for (int i = 0; i < element.getAttributes().getLength(); i++) {
      var attribute = element.getAttributes().item(i);
      if (!attribute.getNodeName().startsWith("on") || !attribute.getNodeValue().startsWith("#")) continue;
      String name = attribute.getNodeValue().substring(1);
      for (Method method : owner.getMethods()) {
        if (method.getName().equals(name) && !Modifier.isStatic(method.getModifiers())) {
          reflection.callable(owner, method);
        }
      }
    }
  }

  /** Finds current module resources or dependency URLs, ignoring stale local output.
   * @param resource classpath resource path
   * @return the first live URL, or null
   * @throws Exception if a local resource URL cannot be identified
   */
  private URL locate(String resource) throws Exception {
    for (URL candidate : Collections.list(loader.getResources(resource))) {
      if (!candidate.getProtocol().equals("file") || moduleViews.contains(resource)
          || !Path.of(candidate.toURI()).toRealPath().startsWith(classes)) {
        return candidate;
      }
    }
    return null;
  }

  /** Follows the package-local resource convention for compiled Components and Rows.
   * @param type candidate Component type
   * @param current document already being inspected
   * @return resolved component, or null for an ordinary declaration
   * @throws Exception if a linked document is invalid
   */
  private ViewShape componentIfPresent(Class<?> type, String current) throws Exception {
    String resource = componentResource(type);
    if (resource.equals(current) || activeViews.contains(resource)
        || loader.getResource(resource) == null) return null;
    try {
      method(type, "modelProperty");
    } catch (NoSuchMethodException unrelatedResource) {
      return null;
    }
    return view(resource);
  }

  /** Determines the classpath location used by the Neitzel Component loader.
   * @param type compiled Component class
   * @return its package-local view path
   */
  private static String componentResource(Class<?> type) {
    return type.getPackageName().replace('.', '/') + "/" + type.getSimpleName() + ".fxml";
  }

  /** Resolves and registers a public no-argument method by the exact runtime receiver.
   * @param receiver class on which runtime performs lookup
   * @param name method name
   * @throws NoSuchMethodException if the declared callable is unavailable
   */
  private void method(Class<?> receiver, String name) throws NoSuchMethodException {
    if (receiver == null) throw new NoSuchMethodException("No compiled receiver for " + name);
    reflection.callable(receiver, receiver.getMethod(name));
  }

  /** Applies a resource-specific type mapping or a statically derived name.
   * @param resource owning FXML classpath path
   * @param role operation being resolved
   * @param fallback statically derived type name or empty string
   * @return selected class or null
   * @throws ClassNotFoundException if a declared type is absent from the effective classpath
   */
  private Class<?> selected(String resource, String role, String fallback) throws ClassNotFoundException {
    String name = mappings.remove(resource + "#" + role);
    if (name == null) name = fallback;
    return name.isEmpty() ? null : load(name);
  }

  /** Loads a compiled type without executing application initializers.
   * @param name JVM binary name
   * @return resolved type
   * @throws ClassNotFoundException if the type is missing from the effective classpath
   */
  private Class<?> load(String name) throws ClassNotFoundException {
    return Class.forName(name, false, loader);
  }

  /** Builds an actionable diagnostic for a dynamic or ambiguous location.
   * @param role resourceTypes role to configure
   * @param name binding source at issue
   * @return error reported beside its document and declaration
   */
  private static IllegalArgumentException unresolved(String role, String name) {
    return new IllegalArgumentException("Cannot infer type for " + name
        + ". Configure resourceTypes with <resource>#" + role + "=<binary-class-name>.");
  }

  /** Capitalizes the stem used by JavaBeans getter naming.
   * @param name declared attribute or command path
   * @return capitalized stem
   */
  private static String capitalize(String name) {
    return name.isEmpty() ? name : Character.toUpperCase(name.charAt(0)) + name.substring(1);
  }
}
