package de.neitzel.fxdesigner.target;

import de.neitzel.fx.view.LoadedView;
import de.neitzel.fx.view.ViewLoader;
import de.neitzel.fx.view.ViewModelContext;
import java.lang.reflect.InvocationTargetException;
import java.net.URL;
import javafx.scene.Parent;

/**
 * Resolves the appropriate loader signature in the captured application's FX runtime.
 *
 * @param contract required application or target API
 * @param legacy whether legacy applies
 */
record PreviewViewLoader(Class<?> contract, boolean legacy) {
  /** Contract identifier {@code de.neitzel.fx.view.ViewDependencies}. */
  private static final String CONTRACT = "de.neitzel.fx.view.ViewDependencies";
  /** View object identifier {@code de.neitzel.fx.view.ViewObject}. */
  private static final String VIEW_OBJECT = "de.neitzel.fx.view.ViewObject";
  /** Legacy context identifier {@code de.neitzel.injection.ApplicationContext}. */
  private static final String LEGACY_CONTEXT = "de.neitzel.injection.ApplicationContext";

  /**
   * Selects a loader compatible with the application's FX runtime and context.
   *
   * @param context designer configuration context
   * @return a loader compatible with the application's FX runtime and context
   */
  static PreviewViewLoader forContext(Object context) {
    for (Class<?> type = context.getClass(); type != null; type = type.getSuperclass()) {
      if (LEGACY_CONTEXT.equals(type.getName())) return new PreviewViewLoader(type, true);
    }
    Class<?> contract;
    try {
      contract = Class.forName(CONTRACT, false, ViewLoader.class.getClassLoader());
    } catch (ClassNotFoundException unavailable) {
      throw new PreviewFailure(
          PreviewFailure.Code.CONTEXT_TYPE,
          "Preview context must be an ApplicationContext or use NeitzelLib FX with the ViewDependencies API",
          unavailable);
    }
    if (!contract.isInstance(context)) {
      throw new PreviewFailure(
          PreviewFailure.Code.CONTEXT_TYPE,
          "Preview context must be an ApplicationContext or ViewDependencies",
          null);
    }
    return new PreviewViewLoader(contract, false);
  }

  /**
   * Loads the requested view through the selected target runtime contract.
   *
   * @param resource resource name or location to resolve
   * @param component application component used in the view
   * @param model application model exposed to the view
   * @param context designer configuration context
   * @param models models
   * @return loaded loaded view
   * @throws Throwable if the target's loader rejects the view or an invoked application method throws
   */
  LoadedView load(
      URL resource, Class<? extends Parent> component, Object model, Object context,
      ViewModelContext models) throws Throwable {
    try {
      var method =
          component == null
              ? ViewLoader.class.getMethod(
                  legacy ? "load" : "loadWithDependencies", URL.class, Object.class, contract, ViewModelContext.class)
              : ViewLoader.class.getMethod(
                  legacy ? "loadComponent" : "loadComponentWithDependencies",
                  Class.class, Object.class, contract, ViewModelContext.class);
      return (LoadedView) method.invoke(
          null, component == null ? resource : component, model, context, models);
    } catch (NoSuchMethodException unavailable) {
      if (legacy) {
        throw new PreviewFailure(
            PreviewFailure.Code.CONTEXT_TYPE,
            "This FX runtime needs the preview provider to return ViewDependencies. "
                + "Use fx-injection for ApplicationContext or use the previous FX baseline.",
            unavailable);
      }
      throw missingCapability(unavailable);
    } catch (InvocationTargetException failed) {
      throw failed.getCause();
    }
  }

  /**
   * Describes a loader contract absent from the target runtime.
   *
   * @param failure failure reported by the operation
   * @return whether the missing contract condition holds
   */
  static boolean missingContract(Throwable failure) {
    if (!(failure instanceof ClassNotFoundException || failure instanceof NoClassDefFoundError)
        || failure.getMessage() == null) return false;
    var name = failure.getMessage().replace('/', '.');
    return name.equals(CONTRACT) || name.equals(VIEW_OBJECT);
  }

  /**
   * Describes a required target capability that is unavailable.
   *
   * @param cause original exception retained for diagnosis
   * @return preview failure produced by the preview view loader operation
   */
  static PreviewFailure missingCapability(Throwable cause) {
    return new PreviewFailure(
        PreviewFailure.Code.CONTEXT_TYPE,
        "ViewDependencies preview needs NeitzelLib FX with the DI adapter API (1.0.7 or its development snapshot)",
        cause);
  }
}
