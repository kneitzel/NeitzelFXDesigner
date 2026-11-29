package de.neitzel.fxdesigner.target;

import java.lang.reflect.*;
import java.util.*;
import javafx.beans.value.ObservableValue;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;

/**
 * Resolves JavaFX accessor signatures without constructing a controller or control.
 *
 * @param value value supplied to the operation
 * @param listElement declared item type of the collection property
 */
record GenericPropertyType(Class<?> value, Class<?> listElement) {
  /**
   * Collects the generic substitutions visible on a control type.
   *
   * @param controller controller associated with the view
   * @param id identifier used to locate the requested entry
   * @param control control referenced by the declaration
   * @return the generic substitutions visible on a control type
   */
  static Map<TypeVariable<?>, Type> controlBindings(
      Class<?> controller, String id, Class<?> control) {
    for (Class<?> declaring = controller;
        declaring != null;
        declaring = declaring.getSuperclass()) {
      try {
        Field field = declaring.getDeclaredField(id);
        int modifiers = field.getModifiers();
        if (Modifier.isStatic(modifiers)
            || Modifier.isFinal(modifiers)
            || !(Modifier.isPublic(modifiers) || field.isAnnotationPresent(FXML.class))
            || !field.getType().isAssignableFrom(control)) continue;
        var inherited = bindings(controller, declaring, Map.of());
        return bindArguments(field.getGenericType(), inherited);
      } catch (NoSuchFieldException ignored) {
        // FXMLLoader also looks for inherited controller fields.
      }
    }
    return Map.of();
  }

  /**
   * Resolves the value type of a JavaFX property accessor.
   *
   * @param receiver instance receiving the reflected method invocation
   * @param accessor method exposing the model or control property
   * @param fields field declarations included in the current operation
   * @return resulting generic property type
   */
  static GenericPropertyType of(
      Class<?> receiver, Method accessor, Map<TypeVariable<?>, Type> fields) {
    var scope = bindings(receiver, accessor.getDeclaringClass(), fields);
    var valueScope = bindings(accessor.getGenericReturnType(), ObservableValue.class, scope);
    Type type = resolve(ObservableValue.class.getTypeParameters()[0], valueScope);
    Class<?> raw = raw(type);
    Class<?> element = null;
    if (raw != null && ObservableList.class.isAssignableFrom(raw)) {
      var listScope = bindings(type, ObservableList.class, valueScope);
      var item = resolve(ObservableList.class.getTypeParameters()[0], listScope);
      if (item instanceof Class<?> exact) element = exact;
    }
    return new GenericPropertyType(raw, element);
  }

  /**
   * Extracts the raw class from a reflective type.
   *
   * @param type declared type or category
   * @return the raw class from a reflective type
   */
  private static Class<?> raw(Type type) {
    if (type instanceof ParameterizedType p) return (Class<?>) p.getRawType();
    return type instanceof Class<?> c ? c : null;
  }

  /**
   * Resolves type variables under the concrete controller and control type bindings.
   *
   * @param type declared type or category
   * @param scope scope in which declarations or resources are resolved
   * @return resolved type
   */
  private static Type resolve(Type type, Map<TypeVariable<?>, Type> scope) {
    while (type instanceof TypeVariable<?> v && scope.containsKey(v)) type = scope.get(v);
    return type;
  }

  /**
   * Maps declared type parameters to the actual type arguments.
   *
   * @param type declared type or category
   * @param scope scope in which declarations or resources are resolved
   * @return entries indexed for generic property type lookup
   */
  private static Map<TypeVariable<?>, Type> bindArguments(
      Type type, Map<TypeVariable<?>, Type> scope) {
    if (!(type instanceof ParameterizedType p)) return scope;
    var result = new HashMap<>(scope);
    var vars = raw(type).getTypeParameters();
    var args = p.getActualTypeArguments();
    for (int i = 0; i < vars.length; i++) {
      Type argument = resolve(args[i], scope);
      // A field can type an ancestor (ComboBoxBase<String>) while the FXML declares
      // a raw subclass (ComboBox). An unbound subclass variable adds no information.
      if (argument instanceof TypeVariable<?> && scope.containsKey(vars[i])) continue;
      if (!vars[i].equals(argument)) result.put(vars[i], argument);
    }
    return result;
  }

  /**
   * Collects type-variable substitutions from the concrete inheritance hierarchy.
   *
   * @param type declared type or category
   * @param target destination of the operation
   * @param scope scope in which declarations or resources are resolved
   * @return type-variable substitutions from the concrete inheritance hierarchy
   */
  private static Map<TypeVariable<?>, Type> bindings(
      Type type, Class<?> target, Map<TypeVariable<?>, Type> scope) {
    var raw = raw(type);
    if (raw == null || !target.isAssignableFrom(raw)) return scope;
    var local = bindArguments(type, scope);
    if (raw == target) return local;
    for (Type parent : raw.getGenericInterfaces()) {
      if (target.isAssignableFrom(raw(parent))) return bindings(parent, target, local);
    }
    return bindings(raw.getGenericSuperclass(), target, local);
  }
}
