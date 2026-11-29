package de.neitzel.fxdesigner.host;

import java.util.*;
import java.util.concurrent.*;

/**
 * Explicit local mappings; no fallback to the host JVM. Discovery/requirements arrive with
 * configuration.
 */
public final class ConfiguredRuntimes implements HostServices.Runtimes {
  /**
   * Key for configured runtimes carrying logical name and role.
   *
   * @param logicalName runtime name used in the shared configuration
   * @param role purpose for which the runtime is selected
   */
  public record Key(String logicalName, HostServices.RuntimeRole role) {}

  /** Available build or preview runtime installations. */
  private final Map<Key, HostServices.RuntimeInstallation> installations;

  /**
   * Initializes configured runtimes with installations.
   *
   * @param installations available build or preview runtime installations
   */
  public ConfiguredRuntimes(Map<Key, HostServices.RuntimeInstallation> installations) {
    this.installations = Map.copyOf(installations);
  }

  /**
   * Matches a logical runtime name and its purpose to a configured JDK.
   *
   * @param name name used for lookup or display
   * @param role purpose for which the runtime is selected
   * @return stage completed with the resulting runtime installation
   */
  public CompletionStage<HostServices.RuntimeInstallation> resolve(
      String name, HostServices.RuntimeRole role) {
    var found = installations.get(new Key(name, role));
    return found == null
        ? CompletableFuture.failedFuture(
            new IllegalStateException("Configure runtime " + name + " for " + role))
        : CompletableFuture.completedFuture(found);
  }
}
