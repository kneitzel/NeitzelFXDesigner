package de.neitzel.fxdesigner.config;

import de.neitzel.fxdesigner.contracts.*;
import de.neitzel.fxdesigner.host.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** Same behavioral contract executed with real standalone and IntelliJ document stores. */
public final class ConfigurationHostContract {

  /** Creates the ConfigurationHostContract fixture. */
  public ConfigurationHostContract() {}

  /** Valid used by configuration host contract. */
  public static final String VALID =
      """
      {"schemaVersion":"1.0","contexts":{"desktop":{"applicationModule":".","launchMode":"classpath","buildRuntime":"build","targetRuntime":"target","preview":{"sourceSet":"test","provider":"fixtures.Examples"}}}}
      """;

  /**
   * Locates the configuration fixture used by the host contract.
   *
   * @param root root from which the search begins
   * @return the configuration fixture used by the host contract
   * @throws Exception if the fixture cannot be prepared or executed
   */
  public static ContextCatalog fixture(Path root) throws Exception {
    Files.createDirectories(root.resolve("src"));
    Files.writeString(root.resolve("pom.xml"), "<project/>");
    Files.writeString(root.resolve("src/View.fxml"), "original");
    Path file = root.resolve("neitzel-fx-designer.json");
    Files.writeString(file, VALID);
    return new ContextCatalog(
        file,
        ConfigurationFiles.load(file),
        List.of(new ContextCatalog.MavenModule(root, List.of(root.resolve("src")), Set.of())));
  }

  /**
   * Runs the shared configuration-failure checks against the supplied host adapter.
   *
   * @param host adapter providing document, navigation and diagnostic services
   * @param catalog index used to resolve application contexts or examples
   * @throws Exception if the fixture cannot be prepared or executed
   */
  public static void exercise(HostServices host, ContextCatalog catalog) throws Exception {
    Path file = catalog.configuration().getParent().resolve("src/View.fxml");
    var document =
        host.documents().open(file.toUri()).toCompletableFuture().get(10, TimeUnit.SECONDS);
    try {
      var choice = catalog.select(file, Optional.empty(), Optional.empty());
      if (!choice.selected().equals(Optional.of("desktop")))
        throw new AssertionError("Context not selected");
      var gate = new ConfigurationGate(host);
      try {
        gate.check(catalog, "desktop", Set.of()).toCompletableFuture().get(10, TimeUnit.SECONDS);
        throw new AssertionError("Missing runtime accepted");
      } catch (ExecutionException expected) {
      }
      var draft = document.snapshot().toCompletableFuture().get(10, TimeUnit.SECONDS);
      var changed =
          document
              .apply(
                  new EditBatch(
                      draft.revision(),
                      "Edit despite setup failure",
                      List.of(new EditBatch.Replacement(0, 8, "editable"))))
              .toCompletableFuture()
              .get(10, TimeUnit.SECONDS);
      if (!changed.writable() || !changed.text().equals("editable"))
        throw new AssertionError("Configuration failure disabled source editing");
    } finally {
      document.close();
    }
  }
}
