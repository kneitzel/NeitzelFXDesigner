package de.neitzel.fxdesigner.config;

import de.neitzel.fxdesigner.host.*;
import java.util.*;
import java.util.concurrent.*;

/** Shared tooling gate. Failing setup reports diagnostics but never mutates host document state. */
public final class ConfigurationGate {
  /**
   * Ready for configuration gate carrying context, build and target.
   *
   * @param context designer configuration context
   * @param build build or captured build identity used by the operation
   * @param target destination of the operation
   */
  public record Ready(
      String context,
      HostServices.RuntimeInstallation build,
      HostServices.RuntimeInstallation target) {}

  /** Adapter providing document, navigation and diagnostic services. */
  private final HostServices host;

  /**
   * Initializes configuration gate with host.
   *
   * @param host adapter providing document, navigation and diagnostic services
   */
  public ConfigurationGate(HostServices host) {
    this.host = Objects.requireNonNull(host);
  }

  /**
   * Resolves the chosen context and the two runtime roles before enabling designer operations.
   *
   * @param catalog index used to resolve application contexts or examples
   * @param name name used for lookup or display
   * @param capabilities features advertised for negotiation
   * @return stage completed with the resulting ready
   */
  public CompletionStage<Ready> check(
      ContextCatalog catalog, String name, Set<String> capabilities) {
    try {
      var context = catalog.context(name);
      var missing = new TreeSet<>(context.requiredCapabilities());
      missing.removeAll(capabilities);
      if (!missing.isEmpty())
        throw new ConfigurationException(
            "CAPABILITY_MISSING", "Unsupported required capabilities: " + missing);
      return host.runtimes()
          .resolve(context.buildRuntime(), HostServices.RuntimeRole.BUILD)
          .thenCombine(
              host.runtimes().resolve(context.targetRuntime(), HostServices.RuntimeRole.TARGET),
              (build, target) -> {
                if (build.javaFeature() < context.buildJava()
                    || target.javaFeature() < context.targetJava())
                  throw new ConfigurationException(
                      "RUNTIME_VERSION",
                      "Selected build/target JDK does not satisfy context requirements");
                return new Ready(name, build, target);
              })
          .whenComplete(
              (r, e) -> {
                if (e != null) report(e);
              });
    } catch (RuntimeException e) {
      report(e);
      return CompletableFuture.failedFuture(e);
    }
  }

  /**
   * Publishes setup problems through the host's diagnostic service.
   *
   * @param e failure reported by the asynchronous operation
   */
  private void report(Throwable e) {
    while (e instanceof CompletionException && e.getCause() != null) e = e.getCause();
    host.diagnostics()
        .report(
            new HostServices.Diagnostic(
                "configuration", HostServices.Severity.ERROR, e.getMessage(), Optional.empty()));
  }
}
