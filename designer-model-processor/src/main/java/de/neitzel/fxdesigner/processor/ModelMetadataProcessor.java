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
@SupportedOptions("designer.models")
public final class ModelMetadataProcessor extends AbstractProcessor {
  private final Set<String> emitted = new HashSet<>();
  private final Set<Element> sources = new HashSet<>();

  @Override
  public SourceVersion getSupportedSourceVersion() {
    return SourceVersion.latestSupported();
  }

  @Override
  public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment round) {
    if (round.processingOver()) return false;
    sources.addAll(round.getRootElements());
    String selection = processingEnv.getOptions().getOrDefault("designer.models", "");
    if (selection == null || selection.isBlank()) return false;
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
    return false;
  }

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

  private ExecutableType signature(TypeElement owner, ExecutableElement method) {
    return (ExecutableType)
        processingEnv.getTypeUtils().asMemberOf((DeclaredType) owner.asType(), method);
  }

  private boolean collection(TypeMirror type) {
    var types = processingEnv.getTypeUtils();
    return types.isAssignable(
        types.erasure(type),
        types.erasure(
            processingEnv.getElementUtils().getTypeElement("java.util.Collection").asType()));
  }

  private String element(TypeMirror type) {
    if (!(type instanceof DeclaredType d) || d.getTypeArguments().size() != 1) return "";
    TypeMirror value = d.getTypeArguments().getFirst();
    if (value instanceof WildcardType w)
      value = w.getSuperBound() == null ? w.getExtendsBound() : null;
    return value instanceof DeclaredType declared && declared.getTypeArguments().isEmpty()
        ? binary(value)
        : "";
  }

  private void emit(TypeElement owner, int depth) throws Exception {
    String name = processingEnv.getElementUtils().getBinaryName(owner).toString();
    Element source = owner;
    while (source.getEnclosingElement() instanceof TypeElement)
      source = source.getEnclosingElement();
    // Test compilation and dependent modules must not duplicate metadata for classpath Models.
    if (!sources.contains(source) || depth > 4 || name.startsWith("java.") || !emitted.add(name))
      return;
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
    var resource =
        processingEnv
            .getFiler()
            .createResource(StandardLocation.CLASS_OUTPUT, "", ModelMetadata.resource(name), owner);
    try (var out = resource.openOutputStream()) {
      out.write(new ModelMetadata(name, properties).encode());
    }
    for (var n : nested) emit(n, depth + 1);
  }
}
