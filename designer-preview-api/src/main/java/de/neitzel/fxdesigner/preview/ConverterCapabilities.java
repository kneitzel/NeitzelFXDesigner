package de.neitzel.fxdesigner.preview;

import java.lang.annotation.*;

/** Optional design-time contract. Declare on the concrete Converter; never inherited. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface ConverterCapabilities {
  /**
   * Identifies the model type accepted by this preview contract.
   *
   * @return declared model type
   */
  Class<?> modelType();

  /**
   * Identifies the control type supported by this converter.
   *
   * @return declared JavaFX control type
   */
  Class<?> controlType();

  /** Whether toAttributeValue is implemented. Forward conversion is always required.
   * @return whether the reverse condition holds
   */
  boolean reverse() default false;
}
