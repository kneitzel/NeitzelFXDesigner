package de.neitzel.fxdesigner.config;

import de.neitzel.fxdesigner.host.*;
import java.util.*;
import java.util.concurrent.*;

/** Shared tooling gate. Failing setup reports diagnostics but never mutates host document state. */
public final class ConfigurationGate {
  public record Ready(
      String context,
      HostServices.RuntimeInstallation build,
      HostServices.RuntimeInstallation target) {}

  private final HostServices host;

  public ConfigurationGate(HostServices host) {
    this.host = Objects.requireNonNull(host);
  }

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

  private void report(Throwable e) {
    while (e instanceof CompletionException && e.getCause() != null) e = e.getCause();
    host.diagnostics()
        .report(
            new HostServices.Diagnostic(
                "configuration", HostServices.Severity.ERROR, e.getMessage(), Optional.empty()));
  }
}
