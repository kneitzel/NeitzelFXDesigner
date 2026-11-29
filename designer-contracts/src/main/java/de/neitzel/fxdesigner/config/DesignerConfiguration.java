package de.neitzel.fxdesigner.config;

import java.util.*;

/**
 * Versioned shared configuration. Validated and resolved by core before use.
 *
 * @param schemaVersion version of the serialized metadata schema
 * @param contexts configured designer contexts
 */
public record DesignerConfiguration(String schemaVersion, Map<String, Context> contexts) {
  /**
   * Creates designer configuration from schema version and contexts.
   *
   * @param schemaVersion version of the serialized metadata schema
   * @param contexts configured designer contexts
   */
  public DesignerConfiguration {
    contexts = Map.copyOf(contexts);
  }

  /**
   * Preview for designer configuration carrying source set, module and provider.
   *
   * @param sourceSet production or test sources containing the preview provider
   * @param module Maven or Java module selected for the operation
   * @param provider preview provider selected for the application
   * @param defaultExample preview example selected when the user has made no explicit choice
   * @param examples available application preview examples
   * @param requestTimeoutSeconds maximum seconds to wait for a worker response
   * @param readinessTimeoutSeconds maximum seconds to wait for the target preview to become ready
   */
  public record Preview(
      String sourceSet,
      String module,
      String provider,
      String defaultExample,
      List<String> examples,
      int requestTimeoutSeconds,
      int readinessTimeoutSeconds) {
    /**
     * Creates preview from source set, module and provider.
     *
     * @param sourceSet production or test sources containing the preview provider
     * @param module Maven or Java module selected for the operation
     * @param provider preview provider selected for the application
     * @param defaultExample preview example selected when the user has made no explicit choice
     * @param examples available application preview examples
     */
    public Preview(
        String sourceSet,
        String module,
        String provider,
        String defaultExample,
        List<String> examples) {
      this(sourceSet, module, provider, defaultExample, examples, 30, 20);
    }

    /**
     * Creates preview from source set, module and provider.
     *
     * @param sourceSet production or test sources containing the preview provider
     * @param module Maven or Java module selected for the operation
     * @param provider preview provider selected for the application
     * @param defaultExample preview example selected when the user has made no explicit choice
     * @param examples available application preview examples
     * @param requestTimeoutSeconds maximum seconds to wait for a worker response
     * @param readinessTimeoutSeconds maximum seconds to wait for the target preview to become ready
     */
    public Preview {
      if (requestTimeoutSeconds == 0) requestTimeoutSeconds = 30;
      if (readinessTimeoutSeconds == 0) readinessTimeoutSeconds = 20;
      if (requestTimeoutSeconds < 1
          || requestTimeoutSeconds > 300
          || readinessTimeoutSeconds < 1
          || readinessTimeoutSeconds > requestTimeoutSeconds)
        throw new IllegalArgumentException("Invalid preview deadlines");
      examples = List.copyOf(examples);
    }
  }

  /**
   * Module path for designer configuration carrying entry module, add reads and add opens.
   *
   * @param entryModule named module used as the application entry point
   * @param addReads extra module readability edges for the target VM
   * @param addOpens package access granted to target-side reflection
   */
  public record ModulePath(String entryModule, List<String> addReads, List<String> addOpens) {
    /**
     * Creates module path from entry module, add reads and add opens.
     *
     * @param entryModule named module used as the application entry point
     * @param addReads extra module readability edges for the target VM
     * @param addOpens package access granted to target-side reflection
     */
    public ModulePath {
      addReads = List.copyOf(addReads);
      addOpens = List.copyOf(addOpens);
    }
  }

  /**
   * Context for designer configuration carrying application module, Maven profiles and launch mode.
   *
   * @param applicationModule Maven module containing the application
   * @param mavenProfiles Maven profiles enabled for this context
   * @param launchMode classpath or module-path launch arrangement
   * @param buildRuntime logical name of the runtime used for the Maven build
   * @param targetRuntime logical name of the runtime executing application code
   * @param buildJava Java feature required for the build role
   * @param targetJava Java feature required for the preview role
   * @param requiredCapabilities required capabilities in the selected set
   * @param preview application preview configuration or session associated with the request
   * @param modulePath entries used to resolve named modules
   */
  public record Context(
      String applicationModule,
      List<String> mavenProfiles,
      String launchMode,
      String buildRuntime,
      String targetRuntime,
      int buildJava,
      int targetJava,
      Set<String> requiredCapabilities,
      Preview preview,
      ModulePath modulePath) {
    /**
     * Creates context from application module, Maven profiles and launch mode.
     *
     * @param applicationModule Maven module containing the application
     * @param mavenProfiles Maven profiles enabled for this context
     * @param launchMode classpath or module-path launch arrangement
     * @param buildRuntime logical name of the runtime used for the Maven build
     * @param targetRuntime logical name of the runtime executing application code
     * @param buildJava Java feature required for the build role
     * @param targetJava Java feature required for the preview role
     * @param requiredCapabilities required capabilities in the selected set
     * @param preview application preview configuration or session associated with the request
     * @param modulePath entries used to resolve named modules
     */
    public Context {
      mavenProfiles = List.copyOf(mavenProfiles);
      requiredCapabilities = Set.copyOf(requiredCapabilities);
    }
  }
}
