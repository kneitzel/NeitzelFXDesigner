package de.neitzel.fxdesigner.host;

import java.net.URI;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletionStage;
import java.util.function.Consumer;

/** Host integrations supplied to each designer session, with no host SDK types. */
public record HostServices(
    Documents documents,
    Builds builds,
    Runtimes runtimes,
    Navigation navigation,
    Diagnostics diagnostics,
    SessionScope lifecycle) {
  public HostServices {
    Objects.requireNonNull(documents);
    Objects.requireNonNull(builds);
    Objects.requireNonNull(runtimes);
    Objects.requireNonNull(navigation);
    Objects.requireNonNull(diagnostics);
    Objects.requireNonNull(lifecycle);
  }

  public interface Documents {
    CompletionStage<DocumentSession> open(URI document);

    /** Fired synchronously with host edits; listeners must not block the host thread. */
    default AutoCloseable onChange(Consumer<URI> listener) {
      return () -> {};
    }

    /**
     * Saved resources restart affected interactive sessions; draft edits only mark them outdated.
     */
    default AutoCloseable onSave(Consumer<URI> listener) {
      return () -> {};
    }

    default CompletionStage<List<de.neitzel.fxdesigner.contracts.DocumentSnapshot>> snapshots() {
      return unsaved();
    }

    default CompletionStage<List<de.neitzel.fxdesigner.contracts.DocumentSnapshot>> unsaved() {
      return java.util.concurrent.CompletableFuture.failedFuture(
          new UnsupportedOperationException("Host must enumerate known unsaved build inputs"));
    }
  }

  public enum RuntimeRole {
    BUILD,
    TARGET
  }

  public record RuntimeInstallation(Path javaHome, int javaFeature) {
    public RuntimeInstallation {
      Objects.requireNonNull(javaHome);
      if (javaFeature < 1) throw new IllegalArgumentException("Invalid Java feature");
    }
  }

  public interface Runtimes {
    CompletionStage<RuntimeInstallation> resolve(String logicalName, RuntimeRole role);
  }

  public record Location(URI document, int offset) {
    public Location {
      Objects.requireNonNull(document);
      if (offset < 0) throw new IllegalArgumentException("Negative offset");
    }
  }

  public interface Navigation {
    CompletionStage<Void> open(Location location);

    /** Open authoritative source at an offset, rather than selecting the visual designer. */
    default CompletionStage<Void> openSource(Location location) {
      return open(location);
    }

    /** Editable attached sources whose owning project is known to the host. */
    default CompletionStage<List<Location>> componentSources(String type) {
      return java.util.concurrent.CompletableFuture.completedFuture(List.of());
    }
  }

  public enum Severity {
    INFO,
    WARNING,
    ERROR
  }

  public record Diagnostic(
      String operation, Severity severity, String message, Optional<Location> location) {
    public Diagnostic {
      Objects.requireNonNull(operation);
      Objects.requireNonNull(severity);
      Objects.requireNonNull(message);
      Objects.requireNonNull(location);
    }
  }

  public interface Diagnostics {
    void report(Diagnostic diagnostic);

    /** Replace one editor's current diagnostics, never append obsolete validation results. */
    default void replace(
        String owner,
        de.neitzel.fxdesigner.contracts.DocumentSnapshot source,
        String context,
        List<Diagnostic> diagnostics) {}

    /** Withdraw this editor's diagnostics without removing another editor's results. */
    default void clear(String owner) {}
  }

  public record BuildRequest(
      Path directory, List<String> command, Map<String, String> environment) {
    public BuildRequest {
      Objects.requireNonNull(directory);
      command = List.copyOf(command);
      environment = Map.copyOf(environment);
      if (command.isEmpty()) throw new IllegalArgumentException("Empty build command");
    }
  }

  public record BuildOutput(boolean stderr, String line) {}

  public record BuildResult(int exitCode, boolean cancelled) {}

  public interface BuildRun extends AutoCloseable {
    CompletionStage<BuildResult> completion();

    void cancel();

    @Override
    default void close() {
      cancel();
    }
  }

  /**
   * Executes an already-resolved build plan; Maven resolution/snapshot capture belong to later
   * steps.
   */
  public interface Builds {
    BuildRun start(BuildRequest request, Consumer<BuildOutput> output) throws java.io.IOException;
  }
}
