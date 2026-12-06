package de.neitzel.fxdesigner.processor;

import de.neitzel.fxdesigner.protocol.ModelMetadata;
import java.util.*;
import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.element.*;
import javax.lang.model.type.DeclaredType;
import javax.tools.StandardLocation;

/** Generates accessors from the same Model description packaged for discovery. */
final class ViewModelGenerator {
  /** Env used by view model generator. */
  private final ProcessingEnvironment env;
  /** Model declarations selected for compilation or discovery. */
  private final Map<String, ModelMetadata> models;
  /** Types retained for view model generator. */
  private final Map<String, TypeElement> types;
  /** Java package used to qualify the type name. */
  private final String pkg;
  /** Names admitted or referenced by the declaration. */
  private final Map<String, String> names = new TreeMap<>();

  /**
   * Initializes view model generator with env, models and types.
   *
   * @param env processing environment
   * @param models models
   * @param types types
   */
  ViewModelGenerator(
      ProcessingEnvironment env,
      Map<String, ModelMetadata> models,
      Map<String, TypeElement> types) {
    this.env = env;
    this.models = models;
    this.types = types;
    pkg = env.getOptions().getOrDefault("designer.generatedPackage", "generated.viewmodels");
    if (!javax.lang.model.SourceVersion.isName(pkg))
      throw new IllegalArgumentException("Invalid generated package: " + pkg);
  }

  /**
   * Tests whether the compiler considers the two types assignable.
   *
   * @param name name used for lookup or display
   * @param parent enclosing element or owner from which lookup begins
   * @return whether the assignable condition holds
   */
  private boolean assignable(String name, String parent) {
    var a = env.getElementUtils().getTypeElement(name.replace('$', '.'));
    var b = env.getElementUtils().getTypeElement(parent);
    return a != null
        && b != null
        && env.getTypeUtils()
            .isAssignable(
                env.getTypeUtils().erasure(a.asType()), env.getTypeUtils().erasure(b.asType()));
  }

  /**
   * Extracts the simple name used in the generated declaration.
   *
   * @param name name used for lookup or display
   * @return whether the simple condition holds
   */
  private boolean simple(String name) {
    var t = env.getElementUtils().getTypeElement(name.replace('$', '.'));
    return t == null
        || t.getKind() == ElementKind.ENUM
        || name.startsWith("java.")
        || assignable(name, "java.lang.Number")
        || assignable(name, "java.util.Date")
        || assignable(name, "java.util.Calendar")
        || assignable(name, "java.time.temporal.TemporalAccessor")
        || assignable(name, "java.time.temporal.TemporalAmount");
  }

  /**
   * Formats a compiler type for use in generated Java source.
   *
   * @param binary binary class name used for lookup
   * @return a compiler type for use in generated Java source
   */
  private String javaType(String binary) {
    if (!binary.startsWith("[")) return binary.replace('$', '.');
    String c = binary.substring(1);
    return (c.startsWith("L")
            ? c.substring(1, c.length() - 1).replace('$', '.')
            : switch (c) {
              case "I" -> "int";
              case "J" -> "long";
              case "Z" -> "boolean";
              case "B" -> "byte";
              case "S" -> "short";
              case "C" -> "char";
              case "F" -> "float";
              case "D" -> "double";
              default -> javaType(c);
            })
        + "[]";
  }

  /**
   * Builds an expression for the generated attribute's value.
   *
   * @param p instance of {@code ModelMetadata.Property} used for value
   * @return an expression for the generated attribute's value
   */
  private String value(ModelMetadata.Property p) {
    if (names.containsKey(p.type())) return names.get(p.type());
    if (assignable(p.type(), "java.util.Collection") && !p.elementType().isEmpty())
      return "javafx.collections.ObservableList<" + javaType(p.elementType()) + ">";
    return javaType(p.type());
  }

  /**
   * Identifies a property type with a specialized JavaFX representation.
   *
   * @param type declared type or category
   * @return a property type with a specialized JavaFX representation
   */
  private String specialized(String type) {
    return switch (type) {
      case "java.lang.String" -> "String";
      case "int", "java.lang.Integer" -> "Integer";
      case "long", "java.lang.Long" -> "Long";
      case "float", "java.lang.Float" -> "Float";
      case "double", "java.lang.Double" -> "Double";
      case "boolean", "java.lang.Boolean" -> "Boolean";
      default -> "";
    };
  }

  /**
   * Resolves a primitive type to its boxed representation.
   *
   * @param type declared type or category
   * @return a primitive type to its boxed representation
   */
  private String boxed(String type) {
    return switch (type) {
      case "byte" -> "java.lang.Byte";
      case "short" -> "java.lang.Short";
      case "char" -> "java.lang.Character";
      default -> type;
    };
  }

  /**
   * Selects a JavaFX property representation for the model attribute.
   *
   * @param p instance of {@code ModelMetadata.Property} used for property
   * @return property addressed on the selected object
   */
  private String property(ModelMetadata.Property p) {
    String scalar = specialized(p.type());
    return scalar.isEmpty()
        ? "javafx.beans.property.Property<" + boxed(value(p)) + ">"
        : "javafx.beans.property." + scalar + "Property";
  }

  /**
   * Determines which model declaration the processor should generate for.
   *
   * @param name name used for lookup or display
   * @return which model declaration the processor should generate for
   */
  private String selectedModel(String name) {
    var type = env.getElementUtils().getTypeElement(name.replace('$', '.'));
    if (type == null)
      throw new IllegalArgumentException("Selected ViewModel Model not found: " + name);
    return env.getElementUtils().getBinaryName(type).toString();
  }

  /**
   * Writes the typed view-model source for the selected model.
   *
   * @param reachability writer for the companion reflection metadata
   * @throws Exception if the model's signatures cannot be resolved or the compiler cannot create its generated source
   */
  void generate(ViewModelReachability reachability) throws Exception {
    var required = new HashSet<String>();
    var queue = new ArrayDeque<String>();
    String selected =
        env.getOptions()
            .getOrDefault("designer.viewModelModels", env.getOptions().get("designer.models"));
    for (String name : selected.split(",", -1)) {
      String binary = selectedModel(name.trim());
      if (!models.containsKey(binary))
        throw new IllegalArgumentException(
            "Selected ViewModel Model has no source metadata: " + name);
      queue.add(binary);
    }
    while (!queue.isEmpty()) {
      String name = queue.remove();
      if (!models.containsKey(name) || simple(name) || !required.add(name)) continue;
      for (var p : models.get(name).properties())
        if (models.containsKey(p.type())
            && !simple(p.type())
            && !models.get(p.type()).properties().isEmpty()) queue.add(p.type());
      var type = types.get(name);
      if (type.getSuperclass() instanceof DeclaredType d)
        queue.add(env.getElementUtils().getBinaryName((TypeElement) d.asElement()).toString());
    }
    for (var m : models.values())
      if (required.contains(m.model())) {
        var type = types.get(m.model());
        var methods =
            env.getElementUtils().getAllMembers(type).stream()
                .filter(
                    e ->
                        e instanceof ExecutableElement
                            && e.getModifiers().contains(Modifier.PUBLIC))
                .map(e -> e.getSimpleName().toString())
                .collect(java.util.stream.Collectors.toSet());
        if (methods.contains("getLatestMessage") && methods.contains("setLatestMessage"))
          throw new IllegalArgumentException(
              m.model() + ".latestMessage conflicts with ViewModel.getLatestMessage");
        if (!type.getModifiers().contains(Modifier.PUBLIC))
          throw new IllegalArgumentException("Generated Model must be public: " + m.model());
        if (!type.getTypeParameters().isEmpty())
          throw new IllegalArgumentException(
              "Generic Model needs a concrete declaration: " + m.model());
        for (TypeElement c = type; c != null; ) {
          if (env.getElementUtils().getTypeElement(c.getQualifiedName() + "BeanInfo") != null)
            throw new IllegalArgumentException(
                "Custom BeanInfo requires explicit mapping: " + m.model());
          c = c.getSuperclass() instanceof DeclaredType d ? (TypeElement) d.asElement() : null;
        }
        String name = pkg + "." + type.getSimpleName() + "ViewModel";
        if (names.containsValue(name))
          throw new IllegalArgumentException("Generated class name collision: " + name);
        names.put(m.model(), name);
      }
    var defaults = new TreeMap<String, String>();
    String settings = env.getOptions().getOrDefault("designer.viewModelDefaults", "");
    if (settings != null && !settings.isBlank())
      for (String item : settings.split(",")) {
        var pair = item.split("=", -1);
        if (pair.length != 2)
          throw new IllegalArgumentException("Invalid ViewModel default: " + item);
        pair[0] = selectedModel(pair[0].trim());
        pair[1] = pair[1].trim();
        if (!names.containsKey(pair[0])
            || !javax.lang.model.SourceVersion.isName(pair[1])
            || defaults.put(pair[0], pair[1]) != null)
          throw new IllegalArgumentException("Invalid/conflicting ViewModel default: " + item);
      }
    var runtime = env.getElementUtils().getTypeElement("de.neitzel.fx.view.ViewModel");
    if (runtime == null)
      throw new IllegalArgumentException(
          "NeitzelLib FX with generated ViewModel support is required");
    var reserved = new HashSet<String>();
    for (var member : env.getElementUtils().getAllMembers(runtime))
      if (member instanceof ExecutableElement m) reserved.add(m.getSimpleName().toString());
    for (var entry : names.entrySet()) {
      var model = models.get(entry.getKey());
      var type = types.get(entry.getKey());
      String parentModel =
          type.getSuperclass() instanceof DeclaredType d
              ? env.getElementUtils().getBinaryName((TypeElement) d.asElement()).toString()
              : "";
      String parent = names.getOrDefault(parentModel, "de.neitzel.fx.view.ViewModel");
      var inherited = new HashMap<String, ModelMetadata.Property>();
      if (names.containsKey(parentModel))
        for (var p : models.get(parentModel).properties()) inherited.put(p.name(), p);
      var source =
          new StringBuilder(
              "package "
                  + pkg
                  + ";\n\n/** JavaFX binding adapter for {@code "
                  + javaType(model.model())
                  + "}. */\n@SuppressWarnings({\"unchecked\",\"rawtypes\"})\npublic class "
                  + entry.getValue().substring(pkg.length() + 1)
                  + " extends "
                  + parent
                  + " {\n");
      source
          .append(" /**\n  * Adapts the supplied model for JavaFX bindings.\n  *\n")
          .append("  * @param model application model exposed to the view\n  */\n public ")
          .append(entry.getValue().substring(pkg.length() + 1))
          .append('(')
          .append(javaType(model.model()))
          .append(" model) { super(model); }\n");
      for (var p : model.properties()) {
        if (!simple(p.type()) && !names.containsKey(p.type())) {
          var child = env.getElementUtils().getTypeElement(p.type().replace('$', '.'));
          var members =
              env.getElementUtils().getAllMembers(child).stream()
                  .filter(
                      e ->
                          e instanceof ExecutableElement
                              && e.getModifiers().contains(Modifier.PUBLIC))
                  .map(e -> e.getSimpleName().toString())
                  .collect(java.util.stream.Collectors.toSet());
          if (members.stream()
              .anyMatch(n -> n.startsWith("get") && members.contains("set" + n.substring(3))))
            throw new IllegalArgumentException(
                "Nested Model requires an available generated mapping: "
                    + model.model()
                    + "."
                    + p.name());
        }
        String cap = Character.toUpperCase(p.name().charAt(0)) + p.name().substring(1);
        for (String n : List.of(p.name() + "Property", "get" + cap, "set" + cap))
          if (reserved.contains(n))
            throw new IllegalArgumentException(
                model.model() + "." + p.name() + " conflicts with ViewModel." + n);
        if (inherited.containsKey(p.name())) {
          var old = inherited.get(p.name());
          if (!property(old).equals(property(p)) || !value(old).equals(value(p)))
            throw new IllegalArgumentException(
                "Incompatible writable Attribute narrowing: " + model.model() + "." + p.name());
          continue;
        }
        source
            .append(" /**\n  * Exposes the observable {@code ")
            .append(p.name())
            .append("} attribute.\n  *\n  * @return the JavaFX property for that attribute\n")
            .append("  */\n public ")
            .append(property(p))
            .append(' ')
            .append(p.name())
            .append("Property() { return (")
            .append(property(p))
            .append(") (javafx.beans.property.Property<?>) storedProperty(\"")
            .append(p.name())
            .append("\"); }\n");
        source
            .append(" /**\n  * Reads the current {@code ")
            .append(p.name())
            .append("} value.\n  *\n  * @return the current value of that attribute\n  */\n public ")
            .append(value(p))
            .append(" get")
            .append(cap)
            .append("() { return ")
            .append(p.name())
            .append("Property().")
            .append(specialized(p.type()).isEmpty() ? "getValue()" : "get()")
            .append("; }\n");
        source
            .append(" /**\n  * Updates the {@code ")
            .append(p.name())
            .append("} attribute.\n  *\n  * @param value new value for that attribute\n")
            .append("  */\n public void set")
            .append(cap)
            .append('(')
            .append(value(p))
            .append(" value) { ")
            .append(p.name())
            .append("Property().setValue(value); }\n");
      }
      source.append("}\n");
      try (var out = env.getFiler().createSourceFile(entry.getValue(), type).openWriter()) {
        out.write(source.toString());
      }
    }
    if (names.isEmpty()) return;
    String registry = pkg + ".GeneratedViewModelRegistry";
    var source =
        new StringBuilder("package " + pkg + ";\n\n")
            .append("/** Registers generated adapters and configured defaults for application models. */\n");
    for (var entry : names.entrySet())
      source
          .append("@de.neitzel.fx.view.ViewModelRegistration(model=")
          .append(javaType(entry.getKey()))
          .append(".class,generated=")
          .append(entry.getValue())
          .append(".class,defaultType=")
          .append(defaults.getOrDefault(entry.getKey(), entry.getValue()))
          .append(".class)\n");
    source.append(
        "public final class GeneratedViewModelRegistry implements"
            + " de.neitzel.fx.view.ViewModelRegistry {\n");
    source.append(
        " /** Creates the registry used by Java service discovery. */\n"
            + " public GeneratedViewModelRegistry() {}\n");
    int index = 0;
    for (var e : defaults.entrySet())
      source
          .append(" /**\n  * Checks that the configured default extends its generated adapter.\n")
          .append("  *\n  * @return the configured default adapter class\n  */\n")
          .append(" private Class<? extends ")
          .append(names.get(e.getKey()))
          .append("> check")
          .append(index++)
          .append("() { return ")
          .append(e.getValue())
          .append(".class; }\n");
    source.append("}\n");
    try (var out = env.getFiler().createSourceFile(registry).openWriter()) {
      out.write(source.toString());
    }
    try (var out =
        env.getFiler()
            .createResource(
                StandardLocation.CLASS_OUTPUT,
                "",
                "META-INF/services/de.neitzel.fx.view.ViewModelRegistry")
            .openWriter()) {
      out.write(registry + "\n");
    }
    reachability.write(pkg, names, defaults, types);
  }
}
