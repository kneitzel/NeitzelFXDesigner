package de.neitzel.fxdesigner.target;

/** Structured target diagnostic; a host can display it without transporting application objects. */
public final class PreviewFailure extends RuntimeException {
  /** Allowed code values for preview failure. */
  public enum Code {
    /** The requested preview session cannot be reused. */
    SESSION_REUSE,
    /** A target module denies required reflective access. */
    MODULE_ACCESS,
    /** The preview provider could not supply the expected session. */
    PROVIDER,
    /** The supplied model does not match the expected model type. */
    MODEL_TYPE,
    /** The supplied context does not implement the expected contract. */
    CONTEXT_TYPE,
    /** The requested target resource could not be resolved. */
    RESOURCE,
    /** The target view could not be loaded. */
    LOAD,
    /** The preview did not reach its required ready state. */
    READINESS,
    /** The operation exceeded its deadline. */
    TIMEOUT,
    /** The operation was cancelled before completion. */
    CANCELLED,
    /** The target reported a failure while releasing resources. */
    CLEANUP
  }

  /** Machine-readable diagnostic category. */
  private final Code code;

  /**
   * Describes the failure and retains the diagnostic information supplied by the caller.
   *
   * @param code machine-readable diagnostic category
   * @param message message delivered to the caller
   * @param cause original exception retained for diagnosis
   */
  public PreviewFailure(Code code, String message, Throwable cause) {
    super(message, cause);
    this.code = code;
  }

  /**
   * Returns machine-readable diagnostic category.
   *
   * @return machine-readable diagnostic category
   */
  public Code code() {
    return code;
  }
}
