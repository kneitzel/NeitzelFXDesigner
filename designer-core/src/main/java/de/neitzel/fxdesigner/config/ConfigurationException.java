package de.neitzel.fxdesigner.config;

/** A tooling setup failure; never a reason to close or disable a source document. */
public final class ConfigurationException extends RuntimeException {
  private final String code;

  public ConfigurationException(String code, String message) {
    super(message);
    this.code = code;
  }

  public String code() {
    return code;
  }
}
