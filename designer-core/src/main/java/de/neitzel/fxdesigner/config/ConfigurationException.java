package de.neitzel.fxdesigner.config;

/** A tooling setup failure; never a reason to close or disable a source document. */
public final class ConfigurationException extends RuntimeException {
  /** Code used by configuration exception. */
  private final String code;

  /**
   * Describes the failure and retains the diagnostic information supplied by the caller.
   *
   * @param code code
   * @param message message delivered to the caller
   */
  public ConfigurationException(String code, String message) {
    super(message);
    this.code = code;
  }

  /**
   * Returns code.
   *
   * @return code
   */
  public String code() {
    return code;
  }
}
