package de.neitzel.fxdesigner.build;

import de.neitzel.fxdesigner.host.*;
import de.neitzel.fxdesigner.standalone.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** Executed by check-bootstrap after the helper plugin and shared artifacts are installed. */
public final class BuildRefreshSmoke {

  /** Creates the BuildRefreshSmoke fixture. */
  public BuildRefreshSmoke() {}

  /** Count or collection of completed verification steps. */
  private static int checks;

  /**
   * Fails the check when its condition is false.
   *
   * @param condition required condition
   * @param message message delivered to the caller
   */
  private static void check(boolean condition, String message) {
    if (!condition) throw new AssertionError(message);
    checks++;
  }

  /**
   * Writes the supplied temporary fixture data.
   *
   * @param root root from which the search begins
   * @param name name used for lookup or display
   * @param text text to read or replace
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static void write(Path root, String name, String text) throws Exception {
    Path p = root.resolve(name);
    Files.createDirectories(p.getParent());
    Files.writeString(p, text);
  }

  /**
   * Runs the build fixture as a separate child process.
   *
   * @param name name used for lookup or display
   * @param extra additional input appended to the fixture configuration
   * @return element below the selected container
   */
  private static String child(String name, String extra) {
    return "<project><modelVersion>4.0.0</modelVersion><parent><groupId>fixture</groupId><artifactId>parent</artifactId><version>1</version></parent><artifactId>"
        + name
        + "</artifactId>"
        + extra
        + "</project>";
  }

  /** Dep used by build refresh smoke. */
  private static final String DEP =
      "<dependencies><dependency><groupId>fixture</groupId><artifactId>dep</artifactId><version>1</version></dependency></dependencies>";

  /**
   * Runs the build refresh smoke integration scenario.
   *
   * @param args arguments passed by the launcher
   * @throws Exception if the fixture cannot be prepared or executed
   */
  public static void main(String[] args) throws Exception {
    Path repository = Path.of(args[0]).toRealPath(), javaHome = Path.of(args[1]).toRealPath();
    Path root = Files.createTempDirectory("designer-maven-smoke-").toRealPath();
    var logs = new java.util.concurrent.CopyOnWriteArrayList<String>();
    try {
      write(
          root,
          "pom.xml",
          """
          <project><modelVersion>4.0.0</modelVersion><groupId>fixture</groupId><artifactId>parent</artifactId><version>1</version><packaging>pom</packaging><modules><module>dep</module><module>app</module><module>unrelated</module></modules><properties><maven.compiler.release>25</maven.compiler.release></properties><profiles><profile><id>designer-preview</id><modules><module>preview</module></modules></profile></profiles><build><pluginManagement><plugins><plugin><groupId>org.apache.maven.plugins</groupId><artifactId>maven-compiler-plugin</artifactId><version>3.14.1</version></plugin><plugin><groupId>org.apache.maven.plugins</groupId><artifactId>maven-resources-plugin</artifactId><version>3.3.1</version></plugin><plugin><groupId>org.apache.maven.plugins</groupId><artifactId>maven-surefire-plugin</artifactId><version>3.5.4</version></plugin><plugin><groupId>org.apache.maven.plugins</groupId><artifactId>maven-jar-plugin</artifactId><version>3.4.2</version></plugin></plugins></pluginManagement></build></project>
          """);
      write(root, "dep/pom.xml", child("dep", ""));
      write(
          root,
          "dep/src/main/java/fixture/Model.java",
          "package fixture; public class Model { public static String value(){return \"first\";}"
              + " }");
      write(
          root,
          "app/pom.xml",
          child(
              "app",
              DEP
                  + """
                  <profiles>
                    <profile>
                      <id>native-image</id>
                      <properties>
                        <native.maven.plugin.version>1.1.20</native.maven.plugin.version>
                      </properties>
                      <build>
                        <plugins>
                          <plugin>
                            <groupId>org.graalvm.buildtools</groupId>
                            <artifactId>native-maven-plugin</artifactId>
                            <version>${native.maven.plugin.version}</version>
                            <configuration><mainClass>fixture.Main</mainClass></configuration>
                            <executions>
                              <execution>
                                <phase>package</phase>
                                <goals><goal>compile-no-fork</goal></goals>
                              </execution>
                            </executions>
                          </plugin>
                        </plugins>
                      </build>
                    </profile>
                  </profiles>
                  """));
      write(
          root,
          "app/src/main/java/fixture/Main.java",
          "package fixture; public class Main {public static void main(String[]"
              + " a){System.out.print(Model.value());}}");
      write(root, "app/src/main/resources/data.txt", "resource-v1");
      write(
          root,
          "app/src/test/java/fixture/TestPreview.java",
          "package fixture; public class TestPreview {public static void main(String[]"
              + " a){System.out.print(\"test-\"+Model.value());}}");
      write(
          root,
          "preview/pom.xml",
          child(
              "preview",
              "<dependencies><dependency><groupId>fixture</groupId><artifactId>app</artifactId><version>1</version></dependency></dependencies>"));
      write(
          root,
          "preview/src/main/java/fixture/Preview.java",
          "package fixture; public class Preview {public static void main(String[]"
              + " a){System.out.print(\"preview-\"+Model.value());}}");
      write(root, "unrelated/pom.xml", child("unrelated", ""));
      write(root, "unrelated/src/main/java/Broken.java", "THIS MUST NEVER COMPILE");
      Files.copy(
          repository.resolve("mvnw"), root.resolve("mvnw"), StandardCopyOption.COPY_ATTRIBUTES);
      Files.createDirectories(root.resolve(".mvn/wrapper"));
      Files.copy(
          repository.resolve(".mvn/wrapper/maven-wrapper.properties"),
          root.resolve(".mvn/wrapper/maven-wrapper.properties"));
      Path config = root.resolve("neitzel-fx-designer.json");
      write(root, "neitzel-fx-designer.json", configuration(true));
      var runtime = new HostServices.RuntimeInstallation(javaHome, 25);
      var mapping =
          new ConfiguredRuntimes(
              Map.of(
                  new ConfiguredRuntimes.Key("java", HostServices.RuntimeRole.BUILD),
                  runtime,
                  new ConfiguredRuntimes.Key("java", HostServices.RuntimeRole.TARGET),
                  runtime));
      try (var host =
              new StandaloneHost(
                  mapping,
                  l -> CompletableFuture.completedFuture(null),
                  d -> logs.add(d.message()));
          var refresh =
              new BuildRefresh(
                  host.services(),
                  new SnapshotStore(root.resolve(".neitzel-fx-designer/snapshots")))) {
        var request = new BuildRefresh.Request(config, "desktop", null);
        var first =
            refresh
                .start(request, Map.of(), o -> logs.add(o.line()))
                .completion()
                .toCompletableFuture()
                .get(180, TimeUnit.SECONDS);
        check(
            first.status() == BuildRefresh.Status.READY,
            "JVM preview failed in native-enabled project: " + first.message() + "\n" + logs);
        check(
            logs.stream().anyMatch(line -> line.contains("Skipping native-image generation")
                && line.contains("skipNativeBuild")),
            "The active Native Build Tools execution did not report skipping generation");
        check(
            first.reactor().modules().stream().noneMatch(m -> m.directory().endsWith("unrelated")),
            "Unrelated module entered scope");
        check(!Files.exists(root.resolve("app/target")), "Build touched original target");
        try (var old = refresh.previewCurrent(request)) {
          check(
              run(javaHome, old, "fixture.Preview").equals("preview-first"),
              "Preview module runtime incorrect");
          check(
              old.runtime().stream().anyMatch(p -> Files.exists(p.resolve("data.txt"))),
              "Resources missing from snapshot");
          write(
              root,
              "dep/src/main/java/fixture/Model.java",
              "package fixture; public class Model { public static String value(){return"
                  + " \"second\";} }");
          write(root, "neitzel-fx-designer.json", configuration(false));
          var second =
              refresh
                  .start(request, Map.of(), o -> logs.add(o.line()))
                  .completion()
                  .toCompletableFuture()
                  .get(180, TimeUnit.SECONDS);
          check(
              second.status() == BuildRefresh.Status.READY,
              "Test preview build failed: " + second.message());
          try (var current = refresh.previewCurrent(request)) {
            check(
                run(javaHome, current, "fixture.TestPreview").equals("test-second"),
                "Test source arrangement missing");
          }
          check(
              run(javaHome, old, "fixture.Preview").equals("preview-first"),
              "Rebuild mutated active snapshot");
          Path appPom = root.resolve("app/pom.xml");
          String pom = Files.readString(appPom);
          int beforeForcedNative = logs.size();
          Files.writeString(
              appPom, pom.replace("</mainClass>", "</mainClass><skip>false</skip>"));
          var forcedNative =
              refresh
                  .start(request, Map.of(), o -> logs.add(o.line()))
                  .completion()
                  .toCompletableFuture()
                  .get(180, TimeUnit.SECONDS);
          var planOutput = logs.subList(beforeForcedNative, logs.size());
          check(
              forcedNative.status() == BuildRefresh.Status.FAILED
                  && planOutput.stream().anyMatch(line -> line.contains("Native Image skip was overridden"))
                  && planOutput.stream().noneMatch(line -> line.contains(":compile-no-fork (")),
              "Build plan did not reject a forced Native Image before packaging: " + planOutput);
          Files.writeString(appPom, pom);
          write(root, "app/src/main/java/fixture/Main.java", "INVALID JAVA");
          var failed =
              refresh
                  .start(request, Map.of(), o -> logs.add(o.line()))
                  .completion()
                  .toCompletableFuture()
                  .get(180, TimeUnit.SECONDS);
          check(
              failed.status() == BuildRefresh.Status.FAILED,
              "Compiler failure incorrectly activated");
          try (var retained = refresh.previewLastSuccessful("desktop")) {
            check(
                run(javaHome, retained, "fixture.TestPreview").equals("test-second"),
                "Last successful build lost");
          }
        }
      }
      System.out.println(
          "PASS real Maven Build and Refresh: "
              + checks
              + " checks (Java 25, profile/module preview, test preview, scope, resources,"
              + " isolation, native generation skip, failed build retention)");
    } finally {
      Path log = repository.resolve("designer-standalone/target/build-refresh-smoke.log");
      Files.createDirectories(log.getParent());
      Files.write(log, logs);
      try (var files = Files.walk(root)) {
        for (Path file : files.sorted(Comparator.reverseOrder()).toList())
          Files.deleteIfExists(file);
      }
    }
  }

  /**
   * Creates the configuration used by the build fixture.
   *
   * @param module Maven or Java module selected for the operation
   * @return shared project configuration
   */
  private static String configuration(boolean module) {
    return "{\"schemaVersion\":\"1.0\",\"contexts\":{\"desktop\":{\"applicationModule\":\"app\",\"mavenProfiles\":[\"designer-preview\",\"native-image\"],\"launchMode\":\"classpath\",\"buildRuntime\":\"java\",\"targetRuntime\":\"java\",\"preview\":{\"sourceSet\":\""
        + (module ? "module" : "test")
        + "\","
        + (module ? "\"module\":\"preview\"," : "")
        + "\"provider\":\"fixture.Preview\"}}}}";
  }

  /**
   * Executes the build refresh scenario against the prepared fixture.
   *
   * @param home local installation or fixture-model home address
   * @param lease ownership claim held until the captured runtime is released
   * @param main main source or entry point used for this fixture
   * @return active execution whose cancellation and completion are tracked
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private static String run(Path home, SnapshotStore.Lease lease, String main) throws Exception {
    String cp =
        String.join(
            java.io.File.pathSeparator, lease.runtime().stream().map(Path::toString).toList());
    var process =
        new ProcessBuilder(home.resolve("bin/java").toString(), "-cp", cp, main)
            .redirectErrorStream(true)
            .start();
    if (!process.waitFor(15, TimeUnit.SECONDS)) {
      process.destroyForcibly();
      throw new AssertionError("Target did not exit");
    }
    String output =
        new String(
            process.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
    check(process.exitValue() == 0, output);
    return output;
  }
}
