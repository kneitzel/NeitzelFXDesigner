package de.neitzel.fxdesigner.standalone;

import de.neitzel.fxdesigner.host.*;

/** Host composition with explicit native navigation, diagnostic and runtime integrations. */
public final class StandaloneHost implements AutoCloseable {
  /** Scope in which declarations or resources are resolved. */
  private final SessionScope scope = new SessionScope();
  /** Source documents involved in the operation. */
  private final FileDocuments documents = scope.own(new FileDocuments());
  /** Services used by standalone host. */
  private final HostServices services;

  /**
   * Creates standalone host from runtimes, navigation and diagnostics.
   *
   * @param runtimes configured runtime installations
   * @param navigation host service for opening source locations
   * @param diagnostics problems available for display or navigation
   */
  public StandaloneHost(
      HostServices.Runtimes runtimes,
      HostServices.Navigation navigation,
      HostServices.Diagnostics diagnostics) {
    var builds = new ProcessBuilds();
    services =
        new HostServices(
            documents,
            (request, output) -> scope.own(builds.start(request, output)),
            runtimes,
            navigation,
            diagnostics,
            scope);
  }

  /**
   * Returns services.
   *
   * @return services
   */
  public HostServices services() {
    return services;
  }

  /** Releases resources owned by this instance. */
  public void close() {
    scope.close();
  }
}
