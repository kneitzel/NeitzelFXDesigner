package de.neitzel.fxdesigner.config;

import java.util.*;

/** Versioned shared configuration. Validated and resolved by core before use. */
public record DesignerConfiguration(String schemaVersion, Map<String, Context> contexts) {
  public DesignerConfiguration {
    contexts = Map.copyOf(contexts);
  }

  public record Preview(
      String sourceSet,
      String module,
      String provider,
      String defaultExample,
      List<String> examples,
      int requestTimeoutSeconds,
      int readinessTimeoutSeconds) {
    public Preview(
        String sourceSet,
        String module,
        String provider,
        String defaultExample,
        List<String> examples) {
      this(sourceSet, module, provider, defaultExample, examples, 30, 20);
    }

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

  public record ModulePath(String entryModule, List<String> addReads, List<String> addOpens) {
    public ModulePath {
      addReads = List.copyOf(addReads);
      addOpens = List.copyOf(addOpens);
    }
  }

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
    public Context {
      mavenProfiles = List.copyOf(mavenProfiles);
      requiredCapabilities = Set.copyOf(requiredCapabilities);
    }
  }
}
