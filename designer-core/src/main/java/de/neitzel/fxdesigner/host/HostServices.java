package de.neitzel.fxdesigner.host;

import java.net.URI;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletionStage;
import java.util.function.Consumer;

/**
 * Host integrations supplied to each designer session, with no host SDK types.
 *
 * @param documents source documents involved in the operation
 * @param builds host service that executes build processes
 * @param runtimes configured runtime installations
 * @param navigation host service for opening source locations
 * @param diagnostics problems available for display or navigation
 * @param lifecycle scope owning resources until the session closes
 */
public record HostServices(
    Documents documents,
    Builds builds,
    Runtimes runtimes,
    Navigation navigation,
    Diagnostics diagnostics,
    SessionScope lifecycle) {
  /**
   * Creates host services from documents, builds and runtimes.
   *
   * @param documents source documents involved in the operation
   * @param builds host service that executes build processes
   * @param runtimes configured runtime installations
   * @param navigation host service for opening source locations
   * @param diagnostics problems available for display or navigation
   * @param lifecycle scope owning resources until the session closes
   */
  public HostServices {
    Objects.requireNonNull(documents);
    Objects.requireNonNull(builds);
    Objects.requireNonNull(runtimes);
    Objects.requireNonNull(navigation);
    Objects.requireNonNull(diagnostics);
    Objects.requireNonNull(lifecycle);
  }

  /** Documents contract for host services. */
  public interface Documents {
    /**
     * Opens a host-owned source document at the requested location.
     *
     * @param document source document involved in the operation
     * @return stage completed with the opened document session
     */
    CompletionStage<DocumentSession> open(URI document);

    /**
     * Explicit new-document creation; must never replace an existing path.
     *
     * @param document source document involved in the operation
     * @param text text to read or replace
     * @return stage completed with the opened document session
     */
    default CompletionStage<DocumentSession> create(URI document, String text) {
      return java.util.concurrent.CompletableFuture.failedFuture(
          new UnsupportedOperationException("Host does not support new documents"));
    }

    /**
     * Fired synchronously with host edits; listeners must not block the host thread.
     *
     * @param listener callback notified when the observed state changes
     * @return registration that removes this change listener when closed
     */
    default AutoCloseable onChange(Consumer<URI> listener) {
      return () -> {};
    }

    /**
     * Saved resources restart affected interactive sessions; draft edits only mark them outdated.
     * @param listener callback notified when the observed state changes
     * @return registration that removes this save listener when closed
     */
    default AutoCloseable onSave(Consumer<URI> listener) {
      return () -> {};
    }

    /**
     * Collects the revisions currently owned by the host.
     *
     * @return stage completed with the resulting ordered entries
     */
    default CompletionStage<List<de.neitzel.fxdesigner.contracts.DocumentSnapshot>> snapshots() {
      return unsaved();
    }

    /**
     * Reports host-owned drafts with unsaved changes.
     *
     * @return stage completed with the resulting ordered entries
     */
    default CompletionStage<List<de.neitzel.fxdesigner.contracts.DocumentSnapshot>> unsaved() {
      return java.util.concurrent.CompletableFuture.failedFuture(
          new UnsupportedOperationException("Host must enumerate known unsaved build inputs"));
    }
  }

  /** Allowed runtime role values for host services. */
  public enum RuntimeRole {
    /** Runtime used to execute the application's build. */
    BUILD,
    /** Runtime used to execute the application preview. */
    TARGET
  }

  /**
   * Runtime installation for host services carrying Java home and Java feature.
   *
   * @param javaHome root directory of the Java installation
   * @param javaFeature major Java version required or detected
   */
  public record RuntimeInstallation(Path javaHome, int javaFeature) {
    /**
     * Creates runtime installation from Java home and Java feature.
     *
     * @param javaHome root directory of the Java installation
     * @param javaFeature major Java version required or detected
     */
    public RuntimeInstallation {
      Objects.requireNonNull(javaHome);
      if (javaFeature < 1) throw new IllegalArgumentException("Invalid Java feature");
    }
  }

  /** Runtimes contract for host services. */
  public interface Runtimes {
    /**
     * Maps an explicitly named runtime and role to a local installation.
     *
     * @param logicalName runtime name used in the shared configuration
     * @param role purpose for which the runtime is selected
     * @return stage completed with the resulting runtime installation
     */
    CompletionStage<RuntimeInstallation> resolve(String logicalName, RuntimeRole role);
  }

  /**
   * Location for host services carrying document and offset.
   *
   * @param document source document involved in the operation
   * @param offset position within the source text
   */
  public record Location(URI document, int offset) {
    /**
     * Creates location from document and offset.
     *
     * @param document source document involved in the operation
     * @param offset UTF-16 position in the document
     */
    public Location {
      Objects.requireNonNull(document);
      if (offset < 0) throw new IllegalArgumentException("Negative offset");
    }
  }

  /** Navigation contract for host services. */
  public interface Navigation {
    /**
     * Opens a host-owned source document at the requested location.
     *
     * @param location source position available for navigation
     * @return stage completed when the host operation finishes
     */
    CompletionStage<Void> open(Location location);

    /**
     * Open authoritative source at an offset, rather than selecting the visual designer.
     *
     * @param location source position available for navigation
     * @return stage completed when the host operation finishes
     */
    default CompletionStage<Void> openSource(Location location) {
      return open(location);
    }

    /**
     * Editable attached sources whose owning project is known to the host.
     *
     * @param type declared type or category
     * @return stage completed with the resulting ordered entries
     */
    default CompletionStage<List<Location>> componentSources(String type) {
      return java.util.concurrent.CompletableFuture.completedFuture(List.of());
    }
  }

  /** Allowed severity values for host services. */
  public enum Severity {
    /** Informational diagnostic that does not block the operation. */
    INFO,
    /** Diagnostic that signals a possible problem. */
    WARNING,
    /** Failure of the correlated operation. */
    ERROR
  }

  /**
   * Half-open UTF-16 range in the authoritative source.
   *
   * @param start inclusive starting position
   * @param end exclusive ending position
   */
  public record SourceRange(int start, int end) {
    /**
     * Creates source range from start and end.
     *
     * @param start inclusive starting position
     * @param end exclusive ending position
     */
    public SourceRange {
      if (start < 0 || end < start) throw new IllegalArgumentException("Invalid diagnostic range");
    }
  }

  /**
   * Quick fix for host services carrying label and edits.
   *
   * @param label label shown to the user
   * @param edits ordered source replacements for one host undo command
   */
  public record QuickFix(
      String label, List<de.neitzel.fxdesigner.contracts.EditBatch.Replacement> edits) {
    /**
     * Creates quick fix from label and edits.
     *
     * @param label label shown to the user
     * @param edits ordered source replacements for one host undo command
     */
    public QuickFix {
      if (label == null || label.isBlank()) throw new IllegalArgumentException("Missing fix label");
      edits = List.copyOf(edits);
      if (edits.isEmpty()) throw new IllegalArgumentException("Empty fix");
    }

    /** {@inheritDoc} */
    @Override
    public String toString() {
      return label;
    }
  }

  /**
   * Diagnostic for host services carrying operation, severity and message.
   *
   * @param operation requested protocol operation
   * @param severity diagnostic importance shown by the host
   * @param message message delivered to the caller
   * @param location source position available for navigation
   * @param range source coordinates associated with the selected declaration
   * @param fixes fixes in declaration order
   */
  public record Diagnostic(
      String operation,
      Severity severity,
      String message,
      Optional<Location> location,
      Optional<SourceRange> range,
      List<QuickFix> fixes) {
    /**
     * Creates diagnostic from operation, severity and message.
     *
     * @param operation requested protocol operation
     * @param severity diagnostic importance shown by the host
     * @param message message delivered to the caller
     * @param location source position available for navigation
     */
    public Diagnostic(
        String operation, Severity severity, String message, Optional<Location> location) {
      this(operation, severity, message, location, Optional.empty(), List.of());
    }

    /**
     * Creates diagnostic from operation, severity and message.
     *
     * @param operation requested protocol operation
     * @param severity diagnostic importance shown by the host
     * @param message message delivered to the caller
     * @param location source position available for navigation
     * @param range source coordinates associated with the selected declaration
     * @param fixes fixes in declaration order
     */
    public Diagnostic {
      Objects.requireNonNull(operation);
      Objects.requireNonNull(severity);
      Objects.requireNonNull(message);
      Objects.requireNonNull(location);
      Objects.requireNonNull(range);
      fixes = List.copyOf(fixes);
    }
  }

  /** Diagnostics contract for host services. */
  public interface Diagnostics {
    /**
     * Publishes diagnostics for presentation by the host.
     *
     * @param diagnostic problem and source location reported to the user
     */
    void report(Diagnostic diagnostic);

    /**
     * Replace one editor's current diagnostics, never append obsolete validation results.
     *
     * @param owner object responsible for the associated state
     * @param source input source for the operation
     * @param context designer configuration context
     * @param diagnostics problems available for display or navigation
     */
    default void replace(
        String owner,
        de.neitzel.fxdesigner.contracts.DocumentSnapshot source,
        String context,
        List<Diagnostic> diagnostics) {}

    /**
     * Fix execution stays with the shared editor's revision-checked host transaction.
     *
     * @param owner object responsible for the associated state
     * @param source input source for the operation
     * @param context designer configuration context
     * @param diagnostics problems available for display or navigation
     * @param apply callback that commits an accepted change
     */
    default void replace(
        String owner,
        de.neitzel.fxdesigner.contracts.DocumentSnapshot source,
        String context,
        List<Diagnostic> diagnostics,
        Consumer<QuickFix> apply) {
      replace(owner, source, context, diagnostics);
    }

    /**
     * Withdraw this editor's diagnostics without removing another editor's results.
     *
     * @param owner object responsible for the associated state
     */
    default void clear(String owner) {}
  }

  /**
   * Build request for host services carrying directory, command and environment.
   *
   * @param directory filesystem directory used by this operation
   * @param command command in declaration order
   * @param environment environment entries visible to the process
   */
  public record BuildRequest(
      Path directory, List<String> command, Map<String, String> environment) {
    /**
     * Creates build request from directory, command and environment.
     *
     * @param directory filesystem directory used by this operation
     * @param command command in declaration order
     * @param environment environment entries visible to the process
     */
    public BuildRequest {
      Objects.requireNonNull(directory);
      command = List.copyOf(command);
      environment = Map.copyOf(environment);
      if (command.isEmpty()) throw new IllegalArgumentException("Empty build command");
    }
  }

  /**
   * Build output for host services carrying stderr and line.
   *
   * @param stderr whether stderr applies
   * @param line output line emitted by the running process
   */
  public record BuildOutput(boolean stderr, String line) {}

  /**
   * Build result for host services carrying exit code and cancelled.
   *
   * @param exitCode process exit status reported to the coordinator
   * @param cancelled cancellation signal consulted while work is in progress
   */
  public record BuildResult(int exitCode, boolean cancelled) {}

  /** Build run contract for host services. */
  public interface BuildRun extends AutoCloseable {
    /**
     * Exposes the eventual outcome of the host build.
     *
     * @return stage completed with the process exit status and captured output
     */
    CompletionStage<BuildResult> completion();

    /** Requests cancellation of the active build process. */
    void cancel();

    /** {@inheritDoc} */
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
    /**
     * Launches the build described by the supplied request.
     *
     * @param request request being handled
     * @param output destination for the operation's output
     * @return inclusive starting position
     * @throws java.io.IOException if the command cannot be started in the requested working directory
     */
    BuildRun start(BuildRequest request, Consumer<BuildOutput> output) throws java.io.IOException;
  }
}
