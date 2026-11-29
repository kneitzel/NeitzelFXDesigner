package de.neitzel.fxdesigner.target;

import de.neitzel.fx.view.Converter;
import de.neitzel.fxdesigner.preview.ConverterCapabilities;
import de.neitzel.fxdesigner.protocol.BindingMetadata;
import java.io.*;
import java.lang.reflect.Modifier;
import java.nio.file.*;
import java.util.*;
import java.util.jar.JarFile;

/** Reads class headers before loading only Converter descendants, always without initialization. */
final class ConverterDiscovery {
  /** Class loader for the relevant runtime. */
  private final ClassLoader loader;
  /** Indexed used by converter discovery. */
  private int indexed;
  /** Names admitted or referenced by the declaration. */
  private final SortedSet<String> names = new TreeSet<>();
  /** Hierarchy retained for converter discovery. */
  private final Map<String, List<String>> hierarchy = new HashMap<>();

  /**
   * Initializes converter discovery with loader.
   *
   * @param loader class loader for the relevant runtime
   * @throws IOException if reading or writing the required data fails
   */
  ConverterDiscovery(ClassLoader loader) throws IOException {
    this.loader = loader;
    var entries = new LinkedHashSet<String>();
    for (String key : List.of("java.class.path", "jdk.module.path"))
      entries.addAll(Arrays.asList(System.getProperty(key, "").split(File.pathSeparator)));
    for (String entry : entries) {
      if (entry.isEmpty()) continue;
      Path path = Path.of(entry);
      if (Files.isDirectory(path)) {
        try (var files = Files.walk(path)) {
          var it = files.filter(p -> p.toString().endsWith(".class")).iterator();
          while (it.hasNext())
            try (var in = Files.newInputStream(it.next())) {
              header(in);
            }
        }
      } else if (Files.isRegularFile(path) && entry.endsWith(".jar")) {
        try (var jar = new JarFile(path.toFile(), false, JarFile.OPEN_READ, Runtime.version())) {
          var it = jar.versionedStream().filter(e -> e.getName().endsWith(".class")).iterator();
          while (it.hasNext())
            try (var in = jar.getInputStream(it.next())) {
              header(in);
            }
        }
      }
    }
    for (String name : hierarchy.keySet())
      if (descendant(name, new HashSet<>()) && !name.equals(Converter.class.getName()))
        names.add(name);
    if (names.size() > 256) throw new IOException("Too many Converter candidates");
  }

  /**
   * Checks whether a class header denotes a descendant of the converter contract.
   *
   * @param name name used for lookup or display
   * @param visiting visiting in the selected set
   * @return whether the descendant condition holds
   */
  private boolean descendant(String name, Set<String> visiting) {
    if (name.equals(Converter.class.getName())) return true;
    if (!visiting.add(name)) return false;
    return hierarchy.getOrDefault(name, List.of()).stream().anyMatch(p -> descendant(p, visiting));
  }

  /**
   * Reads class metadata without initializing the application type.
   *
   * @param stream stream used to transfer the encoded content
   * @throws IOException if reading or writing the required data fails
   */
  private void header(InputStream stream) throws IOException {
    if (++indexed > 100000) throw new IOException("Converter class index exceeds limit");
    var in = new DataInputStream(new BufferedInputStream(stream));
    if (in.readInt() != 0xcafebabe) throw new IOException("Invalid class header");
    in.readUnsignedShort();
    in.readUnsignedShort();
    Object[] cp = new Object[in.readUnsignedShort()];
    for (int i = 1; i < cp.length; i++)
      switch (in.readUnsignedByte()) {
        case 1 -> cp[i] = in.readUTF();
        case 7 -> cp[i] = in.readUnsignedShort();
        case 3, 4, 9, 10, 11, 12, 17, 18 -> in.skipNBytes(4);
        case 5, 6 -> {
          in.skipNBytes(8);
          i++;
        }
        case 8, 16, 19, 20 -> in.skipNBytes(2);
        case 15 -> in.skipNBytes(3);
        default -> throw new IOException("Unsupported constant pool entry");
      }
    in.readUnsignedShort();
    String name = name(cp, in.readUnsignedShort());
    int parent = in.readUnsignedShort();
    var parents = new ArrayList<String>();
    if (parent != 0) parents.add(name(cp, parent));
    int n = in.readUnsignedShort();
    for (int i = 0; i < n; i++) parents.add(name(cp, in.readUnsignedShort()));
    hierarchy.putIfAbsent(name, parents);
  }

  /**
   * Resolves the binary name used to identify a converter.
   *
   * @param cp object
   * @param index zero-based position in the selection
   * @return name used for lookup or display
   */
  private static String name(Object[] cp, int index) {
    return ((String) cp[(Integer) cp[index]]).replace('/', '.');
  }

  /**
   * Lists converter types discovered among the available class headers.
   *
   * @param model application model exposed to the view
   * @param control control referenced by the declaration
   * @param direction direction in which the binding propagates values
   * @return eligible alternatives in the current selection
   */
  List<BindingMetadata.Converter> candidates(Class<?> model, Class<?> control, String direction) {
    return names.stream().map(n -> check(n, model, control, direction)).toList();
  }

  /**
   * Fails the check when its condition is false.
   *
   * @param name name used for lookup or display
   * @param model application model exposed to the view
   * @param control control referenced by the declaration
   * @param direction direction in which the binding propagates values
   * @return converter produced by the converter discovery operation
   */
  BindingMetadata.Converter check(String name, Class<?> model, Class<?> control, String direction) {
    try {
      Class<?> type = Class.forName(name, false, loader);
      if (!Converter.class.isAssignableFrom(type)
          || type.isInterface()
          || Modifier.isAbstract(type.getModifiers())
          || !Modifier.isPublic(type.getModifiers()))
        return result(name, "ERROR", "Converter must be a public concrete implementation");
      var meta = type.getDeclaredAnnotation(ConverterCapabilities.class);
      if (meta == null)
        return result(name, "UNVERIFIED", "No capabilities declared on this concrete class");
      if (meta.reverse()
          && type.getMethod("toAttributeValue", Object.class).getDeclaringClass()
              == Converter.class)
        return result(
            name,
            "ERROR",
            "Reverse conversion declared but default throwing implementation inherited");
      if (meta.modelType() == void.class || meta.controlType() == void.class)
        return result(name, "ERROR", "Converter value types cannot be void");
      if (!direction.equals("view") && !meta.reverse())
        return result(name, "INCOMPATIBLE", "This direction requires reverse conversion");
      if (model == null || control == null || model == Object.class || control == Object.class)
        return result(name, "UNVERIFIED", "Binding value types are unresolved");
      Class<?> m = BindingDiscovery.box(model),
          c = BindingDiscovery.box(control),
          a = BindingDiscovery.box(meta.modelType()),
          b = BindingDiscovery.box(meta.controlType());
      // Forward conversion is also used for initial value in model-direction bindings.
      boolean ok = a.isAssignableFrom(m) && c.isAssignableFrom(b);
      if (!direction.equals("view")) ok &= b.isAssignableFrom(c) && m.isAssignableFrom(a);
      return result(
          name,
          ok ? "COMPATIBLE" : "INCOMPATIBLE",
          ok ? "Declared types and direction match" : "Declared types do not support this binding");
    } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
      return result(name, "ERROR", "Converter metadata unavailable: " + e.getMessage());
    }
  }

  /**
   * Builds the compatibility result for the candidate converter.
   *
   * @param n binary name identifying the converter
   * @param s compatibility status for the requested binding direction
   * @param r explanation for the reported compatibility status
   * @return converter metadata containing its binary name, compatibility status and explanation
   */
  private static BindingMetadata.Converter result(String n, String s, String r) {
    return new BindingMetadata.Converter(n, s, r);
  }
}
