package de.neitzel.fxdesigner.target;

import de.neitzel.fx.view.*;
import de.neitzel.fxdesigner.protocol.BindingMetadata.*;
import java.lang.reflect.*;
import java.util.*;

/**
 * Controller/ViewModel signatures only; no constructor, accessor or application method is invoked.
 */
final class ControllerMetadata {
  /** Controller associated with the view. */
  final Class<?> controller;
  /** View model supplying observable attributes and commands. */
  final Class<?> viewModel;
  /** Whether unknown controller applies. */
  final boolean unknownController;
  /** Validation problems found during discovery. */
  final List<Problem> problems = new ArrayList<>();
  /** Whether dynamic properties applies. */
  boolean dynamicProperties;

  /**
   * Initializes controller metadata with controller and unknown controller.
   *
   * @param controller controller associated with the view
   * @param unknownController whether unknown controller applies
   * @param model application model exposed to the view
   */
  ControllerMetadata(Class<?> controller, boolean unknownController, Class<?> model) {
    this(controller, unknownController, model, null);
  }

  /**
   * Validates owner and Model signatures with an optional build-time ViewModel selection.
   *
   * @param controller controller associated with the view
   * @param unknownController whether the controller could not be resolved
   * @param model application model exposed to the view
   * @param explicit selected ViewModel, or null to honor the controller declaration
   */
  ControllerMetadata(Class<?> controller, boolean unknownController, Class<?> model, Class<?> explicit) {
    this.controller = controller;
    this.unknownController = unknownController;
    Class<?> selected = explicit == null ? ViewModel.class : explicit;
    if (controller != null && explicit == null) {
      try {
        var annotation = controller.getAnnotation(ViewModelClass.class);
        if (annotation != null) selected = annotation.value();
      } catch (RuntimeException | LinkageError e) {
        problems.add(problem("ERROR", "ViewModel selection unavailable: " + e.getMessage()));
        selected = null;
      }
    }
    if (model != null) {
      try {
        selected = ViewModelDefaults.select(model, selected, model.getClassLoader());
      } catch (RuntimeException | java.util.ServiceConfigurationError e) {
        problems.add(problem("ERROR", "ViewModel registry selection failed: " + e.getMessage()));
        selected = null;
      }
    }
    viewModel = selected;
    if (selected == null || selected == ViewModel.class) return;
    if (selected.isInterface() || Modifier.isAbstract(selected.getModifiers())) {
      problems.add(problem("ERROR", "Selected ViewModel must be concrete"));
      return;
    }
    if (model == null)
      problems.add(problem("WARNING", "Declare the Model to check the ViewModel constructor"));
    else {
      var candidates =
          Arrays.stream(selected.getDeclaredConstructors())
              .filter(
                  c ->
                      c.getParameterCount() == 1
                          && c.getParameterTypes()[0].isAssignableFrom(model))
              .toList();
      if (candidates.isEmpty())
        problems.add(
            problem("ERROR", "No constructor taking the declared Model on " + selected.getName()));
      else {
        var mostSpecific =
            candidates.stream()
                .filter(
                    c ->
                        candidates.stream()
                            .noneMatch(
                                other ->
                                    other != c
                                        && c.getParameterTypes()[0].isAssignableFrom(
                                            other.getParameterTypes()[0])))
                .toList();
        if (mostSpecific.size() != 1)
          problems.add(
              problem("WARNING", "Ambiguous ViewModel constructor selection for declared Model"));
        else {
          var constructor = mostSpecific.getFirst();
          if (!accessible(
              constructor.getDeclaringClass(), Modifier.isPublic(constructor.getModifiers())))
            problems.add(
                problem(
                    "ERROR",
                    "ViewModel constructor is not accessible to NeitzelLib; open its package"));
        }
      }
    }
    if (ViewModel.class.isAssignableFrom(selected))
      try {
        dynamicProperties =
            selected.getMethod("property", String.class).getDeclaringClass() != ViewModel.class;
        if (dynamicProperties)
          problems.add(
              problem(
                  "WARNING",
                  "Overridden ViewModel.property requires generated metadata or runtime"
                      + " validation"));
      } catch (NoSuchMethodException impossible) {
        throw new IllegalStateException(impossible);
      }
  }

  /**
   * Builds a structured discovery problem for the affected declaration.
   *
   * @param severity diagnostic importance shown by the host
   * @param message message delivered to the caller
   * @return diagnostic describing why the operation is unavailable
   */
  private static Problem problem(String severity, String message) {
    return new Problem("", "", severity, message);
  }

  /**
   * Determines whether a controller member is accessible for invocation.
   *
   * @param type Java class whose declared signatures are inspected
   * @param publicMember whether public member applies
   * @return whether the accessible condition holds
   */
  static boolean accessible(Class<?> type, boolean publicMember) {
    Module source = type.getModule(), runtime = ViewModel.class.getModule();
    return source.isOpen(type.getPackageName(), runtime)
        || (publicMember
            && Modifier.isPublic(type.getModifiers())
            && source.isExported(type.getPackageName(), runtime));
  }

  /**
   * Identifies base Object methods to exclude from controller action candidates.
   *
   * @param name name used for lookup or display
   * @return whether the object method condition holds
   */
  static boolean objectMethod(String name) {
    try {
      Object.class.getMethod(name);
      return true;
    } catch (NoSuchMethodException absent) {
      return false;
    }
  }

  /** FXMLLoader gives an event-taking overload precedence over a parameterless handler.
   * @return controller methods eligible to handle actions in the target view
   */
  Optional<List<String>> actionEventHandlers() {
    if (unknownController && controller == null) return Optional.empty();
    var names = new TreeSet<String>();
    var effectiveEvents = new HashMap<String, Boolean>();
    for (Class<?> type = controller;
        type != null
            && !type.getPackageName().startsWith("java.")
            && !type.getPackageName().startsWith("javafx.");
        type = type.getSuperclass()) {
      var declaredEvents = new HashMap<String, Boolean>();
      for (var method : type.getDeclaredMethods()) {
        int modifiers = method.getModifiers();
        boolean publicAccess =
            Modifier.isPublic(modifiers) && Modifier.isPublic(type.getModifiers());
        if (Modifier.isStatic(modifiers)
            || Modifier.isNative(modifiers)
            || method.isSynthetic()
            || method.isBridge()
            || (!publicAccess && !method.isAnnotationPresent(javafx.fxml.FXML.class))
            || method.getName().equals("initialize")) continue;
        Module module = type.getModule(), fxml = javafx.fxml.FXMLLoader.class.getModule();
        if (!module.isOpen(type.getPackageName(), fxml)
            && !(publicAccess && module.isExported(type.getPackageName(), fxml))) continue;
        var parameters = method.getParameterTypes();
        if (parameters.length == 0) names.add("#" + method.getName());
        if (parameters.length == 1 && javafx.event.Event.class.isAssignableFrom(parameters[0])) {
          declaredEvents.merge(
              "#" + method.getName(),
              parameters[0].isAssignableFrom(javafx.event.ActionEvent.class),
              Boolean::logicalAnd);
        }
      }
      // FXMLLoader indexes EVENT methods by name, with the subclass taking precedence.
      declaredEvents.forEach(effectiveEvents::putIfAbsent);
    }
    effectiveEvents.forEach(
        (name, acceptsAction) -> {
          if (acceptsAction) names.add(name);
          else names.remove(name);
        });
    return Optional.of(List.copyOf(names));
  }

  /**
   * Collects the relevant controller methods without invoking them.
   *
   * @param target destination of the operation
   * @return the relevant controller methods without invoking them
   */
  List<Computed> methods(Class<?> target) {
    if (controller == null) return List.of();
    var result = new TreeMap<String, Computed>();
    for (Method m : controller.getMethods()) {
      String pkg = m.getDeclaringClass().getPackageName();
      if (m.getParameterCount() != 0
          || m.getReturnType() == void.class
          || m.isBridge()
          || m.isSynthetic()
          || objectMethod(m.getName())
          || pkg.startsWith("java.")
          || pkg.startsWith("javafx.")
          || pkg.startsWith("de.neitzel.fx.view")) continue;
      String error = methodError(m);
      String status =
          error == null
              ? (m.getReturnType() == Object.class || target == null || target == Object.class
                  ? "UNRESOLVED"
                  : BindingDiscovery.box(target)
                          .isAssignableFrom(BindingDiscovery.box(m.getReturnType()))
                      ? "COMPATIBLE"
                      : "INCOMPATIBLE")
              : "UNAVAILABLE";
      result.put(
          m.getName(),
          new Computed(
              "#" + m.getName(),
              m.getReturnType().getTypeName(),
              status,
              error == null
                  ? (target == null
                      ? "Select a target to compare declared types"
                      : "Declared return type comparison")
                  : error));
      if (result.size() > 256) throw new IllegalArgumentException("Too many Computed methods");
    }
    return List.copyOf(result.values());
  }

  /**
   * Explains why a controller method cannot serve as an action handler.
   *
   * @param m instance of {@code Method} used for method error
   * @return text produced for controller metadata
   */
  private String methodError(Method m) {
    if (!Modifier.isPublic(m.getDeclaringClass().getModifiers())
        || !accessible(m.getDeclaringClass(), true))
      return "Computed method is inaccessible to NeitzelLib";
    if (m.getReturnType() == void.class) return "Computed method must return a value";
    if (objectMethod(m.getName())) return "Object methods are not Computed sources";
    return null;
  }

  /**
   * Checks controller and view-model declarations against callable signatures.
   *
   * @param control control referenced by the declaration
   * @param property property addressed on the selected object
   * @param value value supplied to the operation
   * @param target destination of the operation
   * @return problem produced by the controller metadata operation
   */
  Problem validate(String control, String property, String value, Class<?> target) {
    String severity = "ERROR", message;
    if (controller == null) {
      severity = unknownController ? "WARNING" : "ERROR";
      message =
          unknownController
              ? "Component Controller unresolved; open its captured resource"
              : "No Controller for Computed binding";
    } else {
      String name = value.startsWith("#") ? value.substring(1) : value;
      try {
        Method m = controller.getMethod(name);
        message = methodError(m);
        if (message == null) {
          if (target == null || target == Object.class || m.getReturnType() == Object.class) {
            severity = "WARNING";
            message = "Computed return/target type unresolved";
          } else if (!BindingDiscovery.box(target)
              .isAssignableFrom(BindingDiscovery.box(m.getReturnType())))
            message =
                "Computed return type "
                    + m.getReturnType().getTypeName()
                    + " is incompatible with "
                    + target.getTypeName();
          else return null;
        }
      } catch (NoSuchMethodException e) {
        message = "No public zero-argument Computed method: " + value;
      } catch (LinkageError e) {
        message = "Computed signature unavailable: " + e.getMessage();
      }
    }
    return new Problem(control, property, severity, message);
  }
}
