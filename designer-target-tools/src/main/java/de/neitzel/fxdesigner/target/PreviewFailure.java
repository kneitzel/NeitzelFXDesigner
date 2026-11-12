package de.neitzel.fxdesigner.target;

/** Structured target diagnostic; a host can display it without transporting application objects. */
public final class PreviewFailure extends RuntimeException {
  public enum Code {
    SESSION_REUSE,
    MODULE_ACCESS,
    PROVIDER,
    MODEL_TYPE,
    CONTEXT_TYPE,
    RESOURCE,
    LOAD,
    READINESS,
    TIMEOUT,
    CANCELLED,
    CLEANUP
  }

  private final Code code;

  public PreviewFailure(Code code, String message, Throwable cause) {
    super(message, cause);
    this.code = code;
  }

  public Code code() {
    return code;
  }
}
