package de.neitzel.fxdesigner.maven;

import java.nio.file.*;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.annotations.*;
import org.apache.maven.project.MavenProject;

/** Maven goal recording dependency evidence for an isolated designer build. */
@Mojo(name = "dependencies", requiresDependencyResolution = ResolutionScope.TEST, threadSafe = true)
public final class DependenciesMojo extends AbstractMojo {

  /** Creates an instance of {@code DependenciesMojo}. */
  public DependenciesMojo() {}

  /** Project owning the resources. */
  @Parameter(defaultValue = "${project}", readonly = true, required = true)
  private MavenProject project;

  /** Filesystem directory used by this operation. */
  @Parameter(property = "designer.captureDir", required = true)
  private java.io.File directory;

  /**
   * Captures dependency evidence for later validation during a designer build.
   *
   * @throws MojoExecutionException if resolved dependencies cannot be captured for this Maven project
   */
  public void execute() throws MojoExecutionException {
    try {
      Files.createDirectories(directory.toPath());
      try (var out =
          Files.newOutputStream(
              directory.toPath().resolve(DependencyProof.id(project) + ".dependencies"))) {
        DependencyProof.capture(project).store(out, "Dependency identities before compilation");
      }
    } catch (Exception e) {
      throw new MojoExecutionException("Cannot capture build dependency identities", e);
    }
  }
}
