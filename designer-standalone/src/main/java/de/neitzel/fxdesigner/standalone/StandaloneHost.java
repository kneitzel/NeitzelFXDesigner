package de.neitzel.fxdesigner.standalone;

import de.neitzel.fxdesigner.host.*;

/** Host composition with explicit native navigation, diagnostic and runtime integrations. */
public final class StandaloneHost implements AutoCloseable {
  private final SessionScope scope = new SessionScope();
  private final FileDocuments documents = scope.own(new FileDocuments());
  private final HostServices services;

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

  public HostServices services() {
    return services;
  }

  public void close() {
    scope.close();
  }
}
