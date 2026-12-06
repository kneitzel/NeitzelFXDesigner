package de.neitzel.fxdesigner.target;

import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

/** Collects and serializes the explicitly selected native reflection and resource operations. */
final class NativeReflection {
  /** Reflection registration for one exact binary type name. */
  private static final class Type {
    /** Ordered invocation signatures. */
    final TreeSet<String> methods = new TreeSet<>();
    /** Ordered field access registrations. */
    final TreeSet<String> fields = new TreeSet<>();
  }

  /** Registrations in binary-name order. */
  private final TreeMap<String, Type> types = new TreeMap<>();
  /** Resource names in output order. */
  private final TreeSet<String> resources = new TreeSet<>();

  /** Creates an empty contribution for one application module. */
  NativeReflection() {}

  /** Registers a type lookup, including expected lookups of optional absent types.
   * @param name exact binary name
   */
  void type(String name) {
    types.computeIfAbsent(name, ignored -> new Type());
  }

  /** Registers an invocation against both the queried receiver and the declaring type.
   * @param receiver class on which runtime performs lookup
   * @param method compiled declaration to invoke
   */
  void callable(Class<?> receiver, Executable method) {
    String name = method instanceof java.lang.reflect.Constructor<?> ? "<init>" : method.getName();
    String parameters = Arrays.stream(method.getParameterTypes())
        .map(Class::getTypeName).map(NativeReflection::quote).collect(Collectors.joining(","));
    String signature = "{\"name\":" + quote(name) + ",\"parameterTypes\":[" + parameters + "]}";
    for (Class<?> type : java.util.List.of(receiver, method.getDeclaringClass())) {
      type(type.getName());
      types.get(type.getName()).methods.add(signature);
    }
  }

  /** Registers a field used by the FXML controller.
   * @param field field to inject
   */
  void field(Field field) {
    String name = field.getDeclaringClass().getName();
    type(name);
    types.get(name).fields.add("{\"name\":" + quote(field.getName()) + "}");
  }

  /** Registers the exact filesystem-style name used for a classpath resource lookup.
   * @param resource classpath resource without leading slash
   */
  void resource(String resource) {
    resources.add(resource);
  }

  /** Formats a deterministic GraalVM reachability document.
   * @return generated JSON
   */
  String json() {
    var reflection = types.entrySet().stream().map(entry -> {
      Type type = entry.getValue();
      return "    {\"type\":" + quote(entry.getKey())
          + members("methods", type.methods) + members("fields", type.fields) + "}";
    }).collect(Collectors.joining(",\n"));
    var files = resources.stream().map(path -> "    {\"glob\":" + quote(path) + "}")
        .collect(Collectors.joining(",\n"));
    return "{\n  \"reflection\": [\n" + reflection + "\n  ],\n  \"resources\": [\n" + files + "\n  ]\n}\n";
  }

  /** Formats an optional array of already encoded objects.
   * @param name field name
   * @param values member objects in order
   * @return JSON field including separator, or an empty string
   */
  private static String members(String name, TreeSet<String> values) {
    return values.isEmpty() ? "" : "," + quote(name) + ":[" + String.join(",", values) + "]";
  }

  /** Encodes a string, including resource names with whitespace or control characters.
   * @param value text to escape
   * @return JSON string literal
   */
  private static String quote(String value) {
    var out = new StringBuilder("\"");
    for (int i = 0; i < value.length(); i++) {
      char character = value.charAt(i);
      if (character < 0x20) out.append("\\u%04x".formatted((int) character));
      else if (character == '"' || character == '\\') out.append('\\').append(character);
      else out.append(character);
    }
    return out.append('"').toString();
  }
}
