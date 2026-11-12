package de.neitzel.fxdesigner.host;

import java.util.*;
import java.util.concurrent.*;

/**
 * Explicit local mappings; no fallback to the host JVM. Discovery/requirements arrive with
 * configuration.
 */
public final class ConfiguredRuntimes implements HostServices.Runtimes {
  public record Key(String logicalName, HostServices.RuntimeRole role) {}

  private final Map<Key, HostServices.RuntimeInstallation> installations;

  public ConfiguredRuntimes(Map<Key, HostServices.RuntimeInstallation> installations) {
    this.installations = Map.copyOf(installations);
  }

  public CompletionStage<HostServices.RuntimeInstallation> resolve(
      String name, HostServices.RuntimeRole role) {
    var found = installations.get(new Key(name, role));
    return found == null
        ? CompletableFuture.failedFuture(
            new IllegalStateException("Configure runtime " + name + " for " + role))
        : CompletableFuture.completedFuture(found);
  }
}
