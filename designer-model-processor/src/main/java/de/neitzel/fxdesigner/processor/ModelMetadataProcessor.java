package de.neitzel.fxdesigner.processor;

import de.neitzel.fxdesigner.protocol.ModelMetadata;
import java.beans.Introspector;
import java.util.*;
import javax.annotation.processing.*;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.*;
import javax.lang.model.type.*;
import javax.tools.*;

/** Explicitly selected Models only; no application classloading or code execution. */
@SupportedAnnotationTypes("*")
@SupportedOptions({
  "designer.models",
  "designer.viewModels",
  "designer.viewModelModels",
  "designer.generatedPackage",
  "designer.viewModelDefaults"
})
public final class ModelMetadataProcessor extends AbstractProcessor {

  /** Creates an instance of {@code ModelMetadataProcessor}. */
  public ModelMetadataProcessor() {}

  /** Emitted retained for model metadata processor. */
  private final Set<String> emitted = new HashSet<>();
  /** Metadata obtained without constructing application objects. */
  private final Map<String, ModelMetadata> metadata = new TreeMap<>();
  /** Model types retained for model metadata processor. */
  private final Map<String, TypeElement> modelTypes = new TreeMap<>();
  /** Compiler declarations for the bean properties used by generated adapters. */
  private final Map<String, List<ExecutableElement>> modelAccessors = new TreeMap<>();
  /** Whether delayed applies. */
  private boolean delayed;
  /** Whether generated applies. */
  private boolean generated;

  /**
   * Checks the declared type used for a candidate attribute.
   *
   * @return whether the typed condition holds
   */
  private boolean typed() {
    return "true".equals(processingEnv.getOptions().get("designer.viewModels"));
  }

  /** {@inheritDoc} */
  @Override
  public SourceVersion getSupportedSourceVersion() {
    return SourceVersion.latestSupported();
  }

  /** {@inheritDoc} */
  @Override
  public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment round) {
    if (round.processingOver()) return false;
    String selection = processingEnv.getOptions().getOrDefault("designer.models", "");
    if (selection == null || selection.isBlank()) return false;
    if (typed()) {
      var selectedTypes =
          Arrays.stream(selection.split(","))
              .map(String::trim)
              .map(processingEnv.getElementUtils()::getTypeElement)
              .toList();
      if (selectedTypes.stream().allMatch(java.util.Objects::nonNull)
          && selectedTypes.stream()
              .noneMatch(t -> com.sun.source.util.Trees.instance(processingEnv).getPath(t) != null))
        return false;
    }
    // Give accessor-generating processors (including Lombok) a completed source round.
    if (typed() && !delayed) {
      delayed = true;
      try (var out =
          processingEnv
              .getFiler()
              .createSourceFile(
                  processingEnv
                          .getOptions()
                          .getOrDefault("designer.generatedPackage", "generated.viewmodels")
                      + ".ProcessorRound")
              .openWriter()) {
        out.write(
            "package "
                + processingEnv
                    .getOptions()
                    .getOrDefault("designer.generatedPackage", "generated.viewmodels")
                + ";\n\n/** Starts another annotation-processing round before model discovery. */\n"
                + "final class ProcessorRound {\n"
                + " /** Creates the processing marker. */\n"
                + " ProcessorRound() {}\n"
                + "}\n");
      } catch (Exception e) {
        throw new IllegalStateException(e);
      }
      return false;
    }
    if (generated) return false;
    for (String name : selection.split(",")) {
      var type = processingEnv.getElementUtils().getTypeElement(name.trim());
      if (type == null) {
        processingEnv
            .getMessager()
            .printMessage(Diagnostic.Kind.ERROR, "Selected Model not found: " + name);
      } else
        try {
          emit(type, 0);
        } catch (Exception e) {
          processingEnv
              .getMessager()
              .printMessage(
                  Diagnostic.Kind.ERROR, "Cannot generate Model metadata: " + e.getMessage(), type);
        }
    }
    if (typed()) {
      generated = true;
      try {
        new ViewModelGenerator(processingEnv, metadata, modelTypes)
            .generate(new ViewModelReachability(processingEnv, modelAccessors, this::binary));
      } catch (Exception e) {
        processingEnv
            .getMessager()
            .printMessage(Diagnostic.Kind.ERROR, "Cannot generate ViewModels: " + e.getMessage());
      }
    }
    return false;
  }

  /**
   * Computes the JVM binary name of a discovered type.
   *
   * @param type declared type or category
   * @return the JVM binary name of a discovered type
   */
  private String binary(TypeMirror type) {
    var types = processingEnv.getTypeUtils();
    type = types.erasure(type);
    if (type instanceof ArrayType a) {
      String c = binary(a.getComponentType());
      return "["
          + switch (c) {
            case "boolean" -> "Z";
            case "byte" -> "B";
            case "short" -> "S";
            case "int" -> "I";
            case "long" -> "J";
            case "char" -> "C";
            case "float" -> "F";
            case "double" -> "D";
            default -> c.startsWith("[") ? c : "L" + c + ";";
          };
    }
    return type instanceof DeclaredType d
        ? processingEnv.getElementUtils().getBinaryName((TypeElement) d.asElement()).toString()
        : type.toString();
  }

  /**
   * Converts a compiler type mirror into a portable model signature.
   *
   * @param owner object responsible for the associated state
   * @param method method referenced by the declaration
   * @return signature used to compare the captured and current inputs
   */
  private ExecutableType signature(TypeElement owner, ExecutableElement method) {
    return (ExecutableType)
        processingEnv.getTypeUtils().asMemberOf((DeclaredType) owner.asType(), method);
  }

  /**
   * Detects collection-valued attribute signatures.
   *
   * @param type declared type or category
   * @return whether the collection condition holds
   */
  private boolean collection(TypeMirror type) {
    var types = processingEnv.getTypeUtils();
    return types.isAssignable(
        types.erasure(type),
        types.erasure(
            processingEnv.getElementUtils().getTypeElement("java.util.Collection").asType()));
  }

  /**
   * Determines the declared element type of the collection.
   *
   * @param type declared type or category
   * @return element being inspected
   */
  private String element(TypeMirror type) {
    if (!(type instanceof DeclaredType d) || d.getTypeArguments().size() != 1) return "";
    TypeMirror value = d.getTypeArguments().getFirst();
    if (value instanceof WildcardType w)
      value = w.getSuperBound() == null ? w.getExtendsBound() : null;
    return value instanceof DeclaredType declared && declared.getTypeArguments().isEmpty()
        ? binary(value)
        : "";
  }

  /**
   * Writes one model-signature resource into compiler output.
   *
   * @param owner object responsible for the associated state
   * @param depth nesting depth within the current traversal
   * @throws Exception if the metadata resource for the selected model cannot be produced by the compiler
   */
  private void emit(TypeElement owner, int depth) throws Exception {
    String name = processingEnv.getElementUtils().getBinaryName(owner).toString();
    Element source = owner;
    while (source.getEnclosingElement() instanceof TypeElement)
      source = source.getEnclosingElement();
    // Test compilation and dependent modules must not duplicate metadata for classpath Models.
    if (com.sun.source.util.Trees.instance(processingEnv).getPath(source) == null
        || depth > (typed() ? 256 : 4)
        || name.startsWith("java.")
        || !emitted.add(name)) return;
    var readers = new TreeMap<String, ExecutableElement>();
    var setters = new ArrayList<ExecutableElement>();
    for (var member : processingEnv.getElementUtils().getAllMembers(owner)) {
      if (!(member instanceof ExecutableElement m)
          || m.getKind() != ElementKind.METHOD
          || !m.getModifiers().contains(Modifier.PUBLIC)
          || m.getModifiers().contains(Modifier.STATIC)) continue;
      String n = m.getSimpleName().toString();
      var sig = signature(owner, m);
      if (n.startsWith("set")
          && n.length() > 3
          && sig.getParameterTypes().size() == 1
          && sig.getReturnType().getKind() == TypeKind.VOID) setters.add(m);
      if (!sig.getParameterTypes().isEmpty() || sig.getReturnType().getKind() == TypeKind.VOID)
        continue;
      boolean bool =
          n.startsWith("is") && n.length() > 2 && sig.getReturnType().getKind() == TypeKind.BOOLEAN;
      if (!bool && !(n.startsWith("get") && n.length() > 3)) continue;
      String property = Introspector.decapitalize(n.substring(bool ? 2 : 3));
      if (bool || !readers.containsKey(property)) readers.put(property, m);
    }
    var properties = new ArrayList<ModelMetadata.Property>();
    var accessors = new ArrayList<ExecutableElement>();
    var nested = new ArrayList<TypeElement>();
    for (var entry : readers.entrySet()) {
      String property = entry.getKey();
      if (property.equals("class") || property.equals("latestMessage")) continue;
      var reader = entry.getValue();
      TypeMirror value = signature(owner, reader).getReturnType();
      var matching =
          setters.stream()
              .filter(
                  m ->
                      Introspector.decapitalize(m.getSimpleName().toString().substring(3))
                              .equals(property)
                          && binary(signature(owner, m).getParameterTypes().getFirst())
                              .equals(binary(value)))
              .toList();
      if (matching.size() != 1) continue;
      accessors.add(reader);
      accessors.add(matching.getFirst());
      properties.add(
          new ModelMetadata.Property(
              property,
              binary(value),
              collection(value) ? element(value) : "",
              reader.getSimpleName().toString(),
              matching.getFirst().getSimpleName().toString()));
      if (value instanceof DeclaredType d && !collection(value))
        nested.add((TypeElement) d.asElement());
    }
    var description = new ModelMetadata(name, properties);
    metadata.put(name, description);
    modelTypes.put(name, owner);
    if (typed()) {
      modelAccessors.put(name, List.copyOf(accessors));
      TypeMirror parent = owner.getSuperclass();
      if (parent instanceof DeclaredType d) emit((TypeElement) d.asElement(), depth + 1);
    }
    var resource =
        processingEnv
            .getFiler()
            .createResource(StandardLocation.CLASS_OUTPUT, "", ModelMetadata.resource(name), owner);
    try (var out = resource.openOutputStream()) {
      out.write(description.encode());
    }
    for (var n : nested) emit(n, depth + 1);
  }
}
