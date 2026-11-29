package de.neitzel.fxdesigner.target;

import de.neitzel.fxdesigner.protocol.BindingMetadata.*;
import java.io.*;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.jar.JarFile;
import javafx.beans.property.Property;
import javafx.beans.value.ObservableValue;
import javafx.collections.ObservableList;
import javafx.scene.Parent;
import javafx.scene.layout.Pane;
import org.w3c.dom.*;

/** Signature/resource-only Repeat checks. Never invokes an application accessor or constructor. */
final class RepeatDiscovery {
  /** Class loader for the relevant runtime. */
  private final ClassLoader loader;
  /** Collections retained for repeat discovery. */
  private final Map<String, RepeatOption> collections = new TreeMap<>();
  /** Control declarations visible during discovery. */
  private final Map<String, Class<?>> controls;
  /** Ids retained for repeat discovery. */
  private final Set<String> ids;
  /** Whether incomplete applies. */
  private final boolean incomplete;
  /** Non collections retained for repeat discovery. */
  private final Set<String> nonCollections = new HashSet<>();
  /** Application components selected for the view. */
  private final Map<String, ComponentInfo> components = new TreeMap<>();
  /** Names admitted or referenced by the declaration. */
  private final SortedSet<String> names = new TreeSet<>();

  /**
   * Component info for repeat discovery carrying model, property and declared.
   *
   * @param model application model exposed to the view
   * @param property property addressed on the selected object
   * @param declared type or signature taken from the application declaration
   * @param error cause or diagnostic describing the failure
   */
  private record ComponentInfo(Class<?> model, Class<?> property, String declared, String error) {}

  /**
   * Initializes repeat discovery with loader, incomplete and controls.
   *
   * @param loader class loader for the relevant runtime
   * @param attributes declared attributes available for inspection
   * @param owner object responsible for the associated state
   * @param incomplete whether incomplete applies
   * @param controls control declarations visible during discovery
   * @param ids distinct entries
   * @throws Exception if the supplied state cannot be initialized
   */
  RepeatDiscovery(
      ClassLoader loader,
      List<Attribute> attributes,
      ControllerMetadata owner,
      boolean incomplete,
      Map<String, Class<?>> controls,
      Set<String> ids)
      throws Exception {
    this.loader = loader;
    this.controls = controls;
    this.ids = ids;
    this.incomplete = incomplete;
    if (!owner.dynamicProperties && !owner.unknownController)
      for (var a : attributes)
        if (Set.of("VALUE", "BUILTIN", "COMPLEX").contains(a.kind())) nonCollections.add(a.path());
    for (var a : attributes) {
      if (!a.kind().equals("COLLECTION")
          && !a.kind().equals("VIEWMODEL")
          && !a.kind().equals("UNRESOLVED")) continue;
      Class<?> raw;
      try {
        raw = a.type().equals("?") ? Object.class : load(a.type());
      } catch (ClassNotFoundException primitive) {
        continue;
      }
      String element = a.elementType();
      boolean wrapped = a.kind().equals("COLLECTION");
      if (!wrapped && owner.viewModel != null) {
        try {
          Method m = owner.viewModel.getMethod(a.path() + "Property");
          Type value = argument(m.getGenericReturnType(), ObservableValue.class);
          element = element(argument(value, Collection.class));
        } catch (NoSuchMethodException ignored) {
        }
      }
      if (raw != Object.class && !Collection.class.isAssignableFrom(raw)) {
        if (!owner.dynamicProperties && !owner.unknownController) nonCollections.add(a.path());
        continue;
      }
      if (owner.dynamicProperties || owner.unknownController) element = "";
      boolean unknown =
          owner.dynamicProperties
              || owner.unknownController
              || element.isEmpty()
              || element.equals(Object.class.getName())
              || (!wrapped && !ObservableList.class.isAssignableFrom(raw));
      collections.put(
          a.path(),
          new RepeatOption(
              a.path(),
              element.isEmpty() ? "?" : element,
              unknown ? "UNVERIFIED" : "COMPATIBLE",
              unknown
                  ? "Element type or ObservableList backing is unresolved"
                  : "Declared collection element type; runtime values may be null"));
    }
    indexResources();
  }

  /**
   * Resolves a class through the target runtime for signature inspection.
   *
   * @param name name used for lookup or display
   * @return loaded declared Java type
   * @throws ClassNotFoundException if the target type cannot be resolved
   */
  private Class<?> load(String name) throws ClassNotFoundException {
    return Class.forName(name, false, loader);
  }

  /**
   * Collects list-valued attributes available to repeat bindings.
   *
   * @return list-valued attributes available to repeat bindings
   */
  List<RepeatOption> collections() {
    return List.copyOf(collections.values());
  }

  /**
   * Collects target containers eligible to receive repeated children.
   *
   * @return target containers eligible to receive repeated children
   */
  List<RepeatOption> panes() {
    return ids.stream()
        .sorted()
        .map(
            id -> {
              Class<?> type = controls.get(id);
              return new RepeatOption(
                  id,
                  type == null ? "?" : type.getName(),
                  type == null
                      ? "UNVERIFIED"
                      : Pane.class.isAssignableFrom(type) ? "COMPATIBLE" : "INCOMPATIBLE",
                  type == null
                      ? "Pane type unavailable"
                      : Pane.class.isAssignableFrom(type)
                          ? "JavaFX Pane"
                          : "Repeat requires a JavaFX Pane");
            })
        .toList();
  }

  /**
   * Collects model types available to a repeated component.
   *
   * @param type declared type or category
   * @return model types available to a repeated component
   */
  List<RepeatOption> modelCandidates(String type) {
    var source = new RepeatOption("", type, "COMPATIBLE", "Nested Model type");
    return names.stream().map(n -> component(n, source)).toList();
  }

  /**
   * Collects candidates compatible with a repeat declaration.
   *
   * @param path location or property path to resolve
   * @return eligible alternatives in the current selection
   */
  List<RepeatOption> candidates(String path) {
    return names.stream().map(n -> component(n, path)).toList();
  }

  /**
   * Checks a declared property for repeatable collection content.
   *
   * @param path location or property path to resolve
   * @return collection bound to the repeated content
   */
  RepeatOption collection(String path) {
    if (nonCollections.contains(path))
      return new RepeatOption(path, "?", "INCOMPATIBLE", "Repeat requires a collection: " + path);
    var c = collections.get(path);
    return c != null
        ? c
        : new RepeatOption(
            path,
            "?",
            incomplete ? "UNVERIFIED" : "INCOMPATIBLE",
            incomplete ? "Collection path unresolved" : "No discoverable collection: " + path);
  }

  /**
   * Checks the component model type against a repeated element.
   *
   * @param name name used for lookup or display
   * @param path location or property path to resolve
   * @return application component used in the view
   */
  RepeatOption component(String name, String path) {
    return component(name, collection(path));
  }

  /**
   * Checks the component model type against a repeated element.
   *
   * @param name name used for lookup or display
   * @param source input source for the operation
   * @return application component used in the view
   */
  RepeatOption component(String name, RepeatOption source) {
    ComponentInfo info = components.computeIfAbsent(name, this::readComponent);
    if (info.error() != null)
      return new RepeatOption(name, info.declared(), "INCOMPATIBLE", info.error());
    if (source.status().equals("INCOMPATIBLE"))
      return new RepeatOption(
          name, info.declared(), "UNVERIFIED", "Choose a collection to compare element types");
    Class<?> element;
    try {
      element = source.type().equals("?") ? null : load(source.type());
    } catch (ClassNotFoundException e) {
      element = null;
    }
    if (element != null && element != Object.class) {
      for (var constraint : Arrays.asList(info.model(), info.property()))
        if (constraint != null
            && constraint != Object.class
            && !constraint.isAssignableFrom(element))
          return new RepeatOption(
              name,
              info.declared(),
              "INCOMPATIBLE",
              "Collection element "
                  + element.getName()
                  + " is incompatible with Component Model "
                  + constraint.getName());
    }
    boolean verified =
        source.status().equals("COMPATIBLE")
            && element != null
            && element != Object.class
            && (info.model() != null || info.property() != null && info.property() != Object.class);
    return new RepeatOption(
        name,
        info.declared(),
        verified ? "COMPATIBLE" : "UNVERIFIED",
        verified
            ? "Declared element fits Component Model; construction remains a runtime check"
            : "Collection or Component Model type is unresolved");
  }

  /**
   * Checks repeat source, pane and component compatibility.
   *
   * @param pane designer surface used by the operation
   * @param path location or property path to resolve
   * @param component application component used in the view
   * @return matching problem entries for repeat discovery
   */
  List<Problem> validate(String pane, String path, String component) {
    var problems = new ArrayList<Problem>();
    if (!ids.contains(pane))
      problems.add(new Problem(pane, "children", "ERROR", "Unknown Repeat pane: " + pane));
    else if (!controls.containsKey(pane))
      problems.add(new Problem(pane, "children", "WARNING", "Repeat pane type unavailable"));
    else if (!Pane.class.isAssignableFrom(controls.get(pane)))
      problems.add(new Problem(pane, "children", "ERROR", "Repeat requires a JavaFX Pane"));
    var c = collection(path);
    if (!c.status().equals("COMPATIBLE"))
      problems.add(
          new Problem(
              pane,
              "children",
              c.status().equals("INCOMPATIBLE") ? "ERROR" : "WARNING",
              c.reason()));
    var target = component(component, path);
    if (!target.status().equals("COMPATIBLE"))
      problems.add(
          new Problem(
              pane,
              "children",
              target.status().equals("INCOMPATIBLE") ? "ERROR" : "WARNING",
              target.reason()));
    return problems;
  }

  /**
   * Reads the FXML declaration that describes a component.
   *
   * @param name name used for lookup or display
   * @return the FXML declaration that describes a component
   */
  private ComponentInfo readComponent(String name) {
    String declared = "?";
    try {
      Class<?> type = load(name);
      if (!Parent.class.isAssignableFrom(type)
          || !Modifier.isPublic(type.getModifiers())
          || Modifier.isAbstract(type.getModifiers()))
        throw new IllegalArgumentException(
            "Repeat Component must be a public concrete JavaFX Parent");
      Method accessor = type.getMethod("modelProperty");
      if (!Property.class.isAssignableFrom(accessor.getReturnType())
          || !ControllerMetadata.accessible(accessor.getDeclaringClass(), true))
        throw new IllegalArgumentException("Component needs an accessible writable modelProperty");
      Class<?> property = GenericPropertyType.of(type, accessor, Map.of()).value();
      Document doc = resource(type);
      Element root = doc.getDocumentElement();
      if (!"http://javafx.com/fxml/1".equals(root.getNamespaceURI())
          || !"root".equals(root.getLocalName()))
        throw new IllegalArgumentException("Component FXML requires fx:root");
      if (root.hasAttributeNS("http://javafx.com/fxml/1", "controller"))
        throw new IllegalArgumentException("Component FXML must not override its Controller");
      String base = root.getAttribute("type");
      var roots = new HashSet<Class<?>>();
      if (base.contains(".")) roots.add(load(base));
      else
        for (Node n = doc.getFirstChild(); n != null; n = n.getNextSibling())
          if (n instanceof ProcessingInstruction pi && pi.getTarget().equals("import")) {
            String imp = pi.getData().trim();
            try {
              if (imp.endsWith(".*")) roots.add(load(imp.substring(0, imp.length() - 1) + base));
              else if (imp.endsWith("." + base)) roots.add(load(imp));
            } catch (ClassNotFoundException ignored) {
            }
          }
      if (roots.size() != 1 || !roots.iterator().next().isAssignableFrom(type))
        throw new IllegalArgumentException("Component fx:root type is incompatible or unresolved");
      declared = BindingDiscovery.model(doc);
      Class<?> model = declared.isEmpty() ? null : load(declared);
      if (declared.isEmpty()) declared = property == null ? "?" : property.getName();
      return new ComponentInfo(model, property, declared, null);
    } catch (Exception | LinkageError e) {
      return new ComponentInfo(
          null, null, declared, "Component unavailable: " + name + ": " + e.getMessage());
    }
  }

  /**
   * Resolves a component resource through the target class loader.
   *
   * @param type Java class whose declared signatures are inspected
   * @return resource name or location to resolve
   * @throws Exception if the component's classpath resource cannot be located or read
   */
  static Document resource(Class<?> type) throws Exception {
    var resource = type.getResource(type.getSimpleName() + ".fxml");
    if (resource == null)
      throw new IllegalArgumentException("Component FXML unavailable: " + type.getName());
    try (var in = resource.openStream()) {
      byte[] bytes = in.readNBytes(512 * 1024 + 1);
      if (bytes.length > 512 * 1024) throw new IOException("Component FXML exceeds limit");
      return BindingDiscovery.parse(new String(bytes, StandardCharsets.UTF_8));
    }
  }

  /**
   * Builds the index of component declarations on the target runtime.
   *
   * @throws IOException if reading or writing the required data fails
   */
  private void indexResources() throws IOException {
    var entries = new LinkedHashSet<String>();
    for (String key : List.of("java.class.path", "jdk.module.path"))
      entries.addAll(Arrays.asList(System.getProperty(key, "").split(File.pathSeparator)));
    int count = 0;
    for (String entry : entries) {
      if (entry.isEmpty()) continue;
      Path path = Path.of(entry);
      if (Files.isDirectory(path)) {
        try (var files = Files.walk(path)) {
          var it = files.filter(p -> p.toString().endsWith(".fxml")).iterator();
          while (it.hasNext()) {
            if (++count > 4096) throw new IOException("Too many Component resources");
            index(path.relativize(it.next()).toString().replace(File.separatorChar, '/'));
          }
        }
      } else if (Files.isRegularFile(path) && entry.endsWith(".jar")) {
        try (var jar = new JarFile(path.toFile(), false, JarFile.OPEN_READ, Runtime.version())) {
          var it = jar.versionedStream().filter(e -> e.getName().endsWith(".fxml")).iterator();
          while (it.hasNext()) {
            if (++count > 4096) throw new IOException("Too many Component resources");
            index(it.next().getName());
          }
        }
      }
    }
  }

  /**
   * Indexes a component resource without instantiating its controller.
   *
   * @param resource resource name or location to resolve
   * @throws IOException if reading or writing the required data fails
   */
  private void index(String resource) throws IOException {
    if (resource.startsWith("META-INF/")) return;
    String name = resource.substring(0, resource.length() - 5).replace('/', '.');
    try {
      Class<?> type = load(name);
      if (Parent.class.isAssignableFrom(type)) names.add(name);
      if (names.size() > 256) throw new IOException("Too many Repeat Components");
    } catch (ClassNotFoundException | LinkageError ignored) {
    }
  }

  /**
   * Parameterized for repeat discovery carrying raw and arguments.
   *
   * @param raw type
   * @param arguments actual type or invocation arguments
   */
  private record Parameterized(Type raw, Type[] arguments) implements ParameterizedType {
    /**
     * Returns the raw type represented by the parameterized signature.
     *
     * @return raw class used for the parameterized signature
     */
    public Type getRawType() {
      return raw;
    }

    /**
     * Returns the substituted generic type arguments.
     *
     * @return copy of the resolved type arguments
     */
    public Type[] getActualTypeArguments() {
      return arguments.clone();
    }

    /**
     * Returns the enclosing type for this signature.
     *
     * @return enclosing type, or null for a top-level type
     */
    public Type getOwnerType() {
      return null;
    }
  }

  /**
   * Applies the accumulated type-variable substitutions.
   *
   * @param t declared Java type to resolve
   * @param vars substitutions for type variables in the signature
   * @return type produced by the repeat discovery operation
   */
  private static Type substitute(Type t, Map<TypeVariable<?>, Type> vars) {
    if (t instanceof TypeVariable<?> v) return vars.getOrDefault(v, v);
    if (t instanceof ParameterizedType p)
      return new Parameterized(
          p.getRawType(),
          Arrays.stream(p.getActualTypeArguments())
              .map(a -> substitute(a, vars))
              .toArray(Type[]::new));
    return t;
  }

  /**
   * Resolves the generic argument needed for a repeated collection.
   *
   * @param type declared type or category
   * @param target destination of the operation
   * @return the generic argument needed for a repeated collection
   */
  private static Type argument(Type type, Class<?> target) {
    if (type == null) return null;
    Class<?> raw;
    var vars = new HashMap<TypeVariable<?>, Type>();
    if (type instanceof ParameterizedType p && p.getRawType() instanceof Class<?> c) {
      raw = c;
      for (int i = 0; i < c.getTypeParameters().length; i++)
        vars.put(c.getTypeParameters()[i], p.getActualTypeArguments()[i]);
    } else if (type instanceof Class<?> c) raw = c;
    else return null;
    if (raw == target) return vars.get(raw.getTypeParameters()[0]);
    for (Type parent : raw.getGenericInterfaces()) {
      Type value = argument(substitute(parent, vars), target);
      if (value != null) return value;
    }
    return raw.getGenericSuperclass() == null
        ? null
        : argument(substitute(raw.getGenericSuperclass(), vars), target);
  }

  /**
   * Resolves the element type of a declared collection signature.
   *
   * @param t declared Java type to resolve
   * @return element being inspected
   */
  private static String element(Type t) {
    if (t instanceof Class<?> c) return c.getName();
    if (t instanceof WildcardType w
        && w.getLowerBounds().length == 0
        && w.getUpperBounds().length == 1
        && w.getUpperBounds()[0] instanceof Class<?> c) return c.getName();
    return "";
  }
}
