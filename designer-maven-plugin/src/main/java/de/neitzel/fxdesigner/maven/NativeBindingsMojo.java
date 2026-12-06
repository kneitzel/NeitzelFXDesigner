package de.neitzel.fxdesigner.maven;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;
import org.apache.maven.artifact.Artifact;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.plugins.annotations.ResolutionScope;
import org.apache.maven.project.MavenProject;
import org.codehaus.plexus.util.DirectoryScanner;

/** Generates native binding metadata after resources and compiled application types are available. */
@Mojo(name = "native-bindings", defaultPhase = LifecyclePhase.PROCESS_CLASSES,
    requiresDependencyResolution = ResolutionScope.RUNTIME, threadSafe = true)
public final class NativeBindingsMojo extends AbstractMojo {
  /** Main class run on the effective application classpath, outside the Maven JVM. */
  private static final String SCANNER = "de.neitzel.fxdesigner.target.NativeBindingMetadata";

  /** Project whose processed resources and runtime artifacts are inspected. */
  @Parameter(defaultValue = "${project}", readonly = true, required = true)
  private MavenProject project;

  /** Resolved plugin dependencies appended to the disposable scanner's classpath. */
  @Parameter(defaultValue = "${plugin.artifacts}", readonly = true, required = true)
  private List<Artifact> toolArtifacts;

  /** Explicit selections such as path/to/View.fxml#model=com.example.Model. */
  @Parameter
  private List<String> resourceTypes = List.of();

  /** Creates the goal instance for Maven. */
  public NativeBindingsMojo() {}

  /** Resolves module resources, runs the target scanner, and publishes only a successful result.
   * @throws MojoExecutionException if input preparation, discovery or output publication fails
   */
  @Override
  public void execute() throws MojoExecutionException {
    Path classes = Path.of(project.getBuild().getOutputDirectory());
    Path destination = classes.resolve("META-INF/native-image")
        .resolve(project.getGroupId()).resolve(project.getArtifactId() + "-bindings")
        .resolve("reachability-metadata.json");
    Path manifest = null;
    Path staged = null;
    try {
      Files.deleteIfExists(destination);
      var entries = resources();
      if (entries.isEmpty() && resourceTypes.isEmpty()) return;
      Files.createDirectories(destination.getParent());
      manifest = Files.createTempFile(destination.getParent(), "bindings-", ".inputs");
      staged = Files.createTempFile(destination.getParent(), "bindings-", ".json.tmp");
      for (String selection : resourceTypes) {
        if (selection.indexOf('\n') >= 0 || selection.indexOf('\r') >= 0) {
          throw new IllegalArgumentException("Invalid multiline resourceTypes value");
        }
        entries.add("type=" + selection);
      }
      Files.write(manifest, entries);
      scan(staged, manifest, classes);
      Files.move(staged, destination, StandardCopyOption.REPLACE_EXISTING);
      getLog().info("Generated native bindings metadata in " + destination);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new MojoExecutionException("Native binding discovery was interrupted", interrupted);
    } catch (Exception failure) {
      throw new MojoExecutionException("Cannot generate native binding metadata: " + failure.getMessage(), failure);
    } finally {
      discard(manifest);
      discard(staged);
    }
  }

  /** Finds the currently declared FXML resources, excluding stale copies from earlier builds.
   * @return classpath names as they appear after Maven resource processing
   */
  private TreeSet<String> resources() {
    var names = new TreeSet<String>();
    for (var resource : project.getResources()) {
      File directory = new File(resource.getDirectory());
      if (!directory.isDirectory()) continue;
      var scanner = new DirectoryScanner();
      scanner.setBasedir(directory);
      if (!resource.getIncludes().isEmpty()) scanner.setIncludes(resource.getIncludes().toArray(String[]::new));
      scanner.setExcludes(resource.getExcludes().toArray(String[]::new));
      scanner.addDefaultExcludes();
      scanner.scan();
      var prefix = resource.getTargetPath() == null ? Path.of("") : Path.of(resource.getTargetPath());
      for (String path : scanner.getIncludedFiles()) {
        if (path.endsWith(".fxml")) {
          names.add(prefix.resolve(path).normalize().toString().replace('\\', '/'));
        }
      }
    }
    return names;
  }

  /** Runs the reflective discovery in a disposable process with the consumer's effective classpath.
   * @param destination staged result path
   * @param manifest resource and override list
   * @param classes application output directory
   * @throws Exception if the scanner cannot be started, exceeds its deadline or reports an error
   */
  private void scan(Path destination, Path manifest, Path classes) throws Exception {
    var classpath = new ArrayList<String>();
    for (Artifact tool : toolArtifacts) {
      if (tool.getFile() != null) classpath.add(tool.getFile().getAbsolutePath());
    }
    classpath.addAll(project.getRuntimeClasspathElements());
    var javaHome = Path.of(System.getProperty("java.home"), "bin");
    var java = javaHome.resolve(Files.exists(javaHome.resolve("java.exe")) ? "java.exe" : "java");
    var process = new ProcessBuilder(java.toString(), "-cp", String.join(File.pathSeparator, classpath),
        SCANNER, destination.toString(), manifest.toString(), classes.toString()).inheritIO().start();
    try {
      if (!process.waitFor(90, TimeUnit.SECONDS)) {
        throw new MojoExecutionException("Native binding discovery exceeded 90 seconds");
      }
      if (process.exitValue() != 0) {
        throw new MojoExecutionException("Native binding discovery failed, see its resource/binding diagnostic");
      }
    } finally {
      if (process.isAlive()) process.destroyForcibly();
    }
  }

  /** Removes one temporary invocation artifact, recording cleanup failures in Maven.
   * @param path temporary file, if it was created
   */
  private void discard(Path path) {
    if (path == null) return;
    try {
      Files.deleteIfExists(path);
    } catch (java.io.IOException failure) {
      getLog().warn("Cannot remove " + path, failure);
    }
  }
}
