package de.neitzel.fxdesigner.processor;

import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;
import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.element.Element;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.ElementFilter;
import javax.tools.StandardLocation;

/** Publishes the reflective operations used to construct generated adapters and bind their Models. */
final class ViewModelReachability {
  /** Compiler service for type resolution and output files. */
  private final ProcessingEnvironment env;
  /** Bean accessor declarations grouped by the Models that expose them. */
  private final Map<String, List<ExecutableElement>> accessors;
  /** Converts erased compiler types to their JVM binary names. */
  private final Function<TypeMirror, String> binary;
  /** Encoded method signatures grouped by declaring class in output order. */
  private final Map<String, SortedSet<String>> reflection = new TreeMap<>();

  /**
   * Creates the writer from the generator's compiler inputs.
   *
   * @param env compiler services for type resolution and resource output
   * @param accessors accessor declarations grouped by Model binary name
   * @param binary binary name conversion shared with Model metadata
   */
  ViewModelReachability(
      ProcessingEnvironment env,
      Map<String, List<ExecutableElement>> accessors,
      Function<TypeMirror, String> binary) {
    this.env = env;
    this.accessors = accessors;
    this.binary = binary;
  }

  /**
   * Writes reachability metadata beside the consumer's generated registry and Models.
   *
   * @param generatedPackage namespace used by the generated adapters and registry
   * @param adapters generated adapter class names keyed by Model binary name
   * @param defaults configured handwritten defaults keyed by Model binary name
   * @param models Model elements keyed by binary name
   * @throws IOException if the compiler cannot create the metadata resource
   */
  void write(
      String generatedPackage,
      Map<String, String> adapters,
      Map<String, String> defaults,
      Map<String, TypeElement> models) throws IOException {
    // JavaBeans resolves this exception class when checking whether a setter is constrained.
    addType("java.beans.PropertyVetoException");
    addType(generatedPackage + ".GeneratedViewModelRegistry");
    Set<Element> origins = new LinkedHashSet<>();
    for (var entry : adapters.entrySet()) {
      String name = entry.getKey();
      addMember(entry.getValue(), "<init>", List.of(name));
      TypeElement model = models.get(name);
      addModel(model, origins);
      String configured = defaults.get(name);
      if (configured != null && !adapters.containsValue(configured)) {
        addDefault(configured, origins);
      }
    }
    String resource =
        "META-INF/native-image/neitzel-viewmodels/" + generatedPackage + "/reachability-metadata.json";
    try (var out = env.getFiler()
        .createResource(StandardLocation.CLASS_OUTPUT, "", resource,
            origins.toArray(Element[]::new)).openWriter()) {
      String entries = reflection.entrySet().stream()
          .map(entry -> "    {\"type\": " + quote(entry.getKey())
              + (entry.getValue().isEmpty() ? "" : ", \"methods\": ["
                  + String.join(", ", entry.getValue()) + "]") + "}")
          .collect(Collectors.joining(",\n"));
      out.write("{\n  \"reflection\": [\n" + entries + "\n  ]\n}\n");
    }
  }

  /**
   * Records Bean introspection and accessor invocation for a compiler Model.
   *
   * @param model Model declaration being introspected at runtime
   * @param origins source declarations contributing to the generated resource
   */
  private void addModel(TypeElement model, Set<Element> origins) {
    if (!origins.add(model)) return;
    String name = binary.apply(model.asType());
    // Introspector queries the runtime type even when every accessor is inherited.
    addType(name);
    var beanAccessors = accessors.get(name);
    if (beanAccessors != null) {
      // Reflection invokes the declaration, including accessors inherited from a superclass.
      beanAccessors.forEach(this::addExecutable);
    }
    for (TypeElement type = model; type != null; ) {
      String bean = binary.apply(type.asType());
      if (bean.equals("java.lang.Object")) break;
      // Introspector tries both names even when the optional classes do not exist.
      addType(bean + "BeanInfo");
      addType(bean + "Customizer");
      var parent = env.getTypeUtils().asElement(type.getSuperclass());
      type = parent instanceof TypeElement declaration ? declaration : null;
    }
  }

  /**
   * Records declared one-argument constructors that might accept a runtime Model subtype.
   *
   * @param name configured default class written in the compiler option
   * @param origins source declarations contributing to the generated resource
   */
  private void addDefault(String name, Set<Element> origins) {
    TypeElement adapter = env.getElementUtils().getTypeElement(name);
    if (adapter == null) {
      throw new IllegalArgumentException("Configured ViewModel default not found: " + name);
    }
    if (!origins.add(adapter)) return;
    for (var constructor : ElementFilter.constructorsIn(adapter.getEnclosedElements())) {
      var parameters = constructor.getParameters();
      if (parameters.size() != 1 || parameters.getFirst().asType().getKind().isPrimitive()) {
        continue;
      }
      addExecutable(constructor);
      TypeMirror parameter = parameters.getFirst().asType();
      if (accessors.containsKey(binary.apply(parameter))
          && env.getTypeUtils().asElement(parameter) instanceof TypeElement knownModel) {
        addModel(knownModel, origins);
      }
    }
  }

  /**
   * Records the original declaring type and erased parameter types of a compiler declaration.
   *
   * @param executable the constructor or Bean method invoked by the runtime
   */
  private void addExecutable(ExecutableElement executable) {
    addMember(binary.apply(executable.getEnclosingElement().asType()),
        executable.getSimpleName().toString(), executable.getParameters().stream()
            .map(parameter -> parameterName(parameter.asType())).toList());
  }

  /**
   * Formats an erased parameter in GraalVM's reflection signature syntax.
   *
   * @param type declared parameter type
   * @return the binary name with the source spelling for array dimensions
   */
  private String parameterName(TypeMirror type) {
    var erased = env.getTypeUtils().erasure(type);
    return erased instanceof ArrayType array
        ? parameterName(array.getComponentType()) + "[]" : binary.apply(erased);
  }

  /**
   * Adds explicit type lookup, including expected lookups of absent classes.
   *
   * @param type binary class name
   * @return the registered member signatures
   */
  private SortedSet<String> addType(String type) {
    return reflection.computeIfAbsent(type, ignored -> new TreeSet<>());
  }

  /**
   * Adds a specific member signature to the reachability contribution.
   *
   * @param type binary name of the declaring class
   * @param member method or constructor name
   * @param parameters erased parameter names in declaration order
   */
  private void addMember(String type, String member, List<String> parameters) {
    addType(type).add("{\"name\": " + quote(member) + ", \"parameterTypes\": ["
        + parameters.stream().map(ViewModelReachability::quote).collect(Collectors.joining(", "))
        + "]}");
  }

  /**
   * Quotes names used as JSON strings, including identifier-ignorable control characters.
   *
   * @param value value to quote
   * @return escaped JSON string literal
   */
  private static String quote(String value) {
    var quoted = new StringBuilder("\"");
    for (int i = 0; i < value.length(); i++) {
      char character = value.charAt(i);
      if (character < 0x20) quoted.append("\\u%04x".formatted((int) character));
      else if (character == '"' || character == '\\') quoted.append('\\').append(character);
      else quoted.append(character);
    }
    return quoted.append('"').toString();
  }
}
