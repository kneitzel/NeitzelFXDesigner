package de.neitzel.fxdesigner.config;

/** A tooling setup failure; never a reason to close or disable a source document. */
public final class ConfigurationException extends RuntimeException {
  /** Machine-readable diagnostic category. */
  private final String code;

  /**
   * Describes the failure and retains the diagnostic information supplied by the caller.
   *
   * @param code machine-readable diagnostic category
   * @param message message delivered to the caller
   */
  public ConfigurationException(String code, String message) {
    super(message);
    this.code = code;
  }

  /**
   * Returns machine-readable diagnostic category.
   *
   * @return machine-readable diagnostic category
   */
  public String code() {
    return code;
  }
}
