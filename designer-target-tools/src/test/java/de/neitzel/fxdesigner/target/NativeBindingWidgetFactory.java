package de.neitzel.fxdesigner.target;

/** Declares an intentionally erased ordinary fixture FXML factory. */
public final class NativeBindingWidgetFactory {
  /** Utility type with no instances. */
  private NativeBindingWidgetFactory() {}

  /** Advertises a factory that discovery must never invoke.
   * @return widget supplied by the actual application at runtime
   */
  public static Object create() {
    throw new AssertionError("Native discovery must inspect the factory signature only");
  }
}
