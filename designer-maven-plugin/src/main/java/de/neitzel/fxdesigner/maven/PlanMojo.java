package de.neitzel.fxdesigner.maven;

import java.nio.file.*;
import java.util.*;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.lifecycle.internal.LifecycleExecutionPlanCalculator;
import org.apache.maven.lifecycle.internal.LifecycleTask;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.PluginParameterExpressionEvaluator;
import org.apache.maven.plugins.annotations.*;
import org.apache.maven.project.MavenProject;

/** Validates Maven's selected effective projects before any application lifecycle phase. */
@Mojo(name = "plan", aggregator = true, threadSafe = true)
public final class PlanMojo extends AbstractMojo {

  /** Plugin whose executable-producing goals must be skipped during JVM capture. */
  private static final String NATIVE_PLUGIN = "org.graalvm.buildtools:native-maven-plugin";

  /** Native Build Tools goals that build or run an image. */
  private static final Set<String> NATIVE_GOALS =
      Set.of("build", "compile", "compile-no-fork", "test", "integration-test");

  /** Creates an instance of {@code PlanMojo}. */
  public PlanMojo() {}

  /** Session associated with this operation. */
  @Parameter(defaultValue = "${session}", readonly = true, required = true)
  private MavenSession session;

  /** Maven's planner for effective phases and execution-level plugin configuration. */
  @Component private LifecycleExecutionPlanCalculator lifecycle;

  /** Local workspace used for isolated build or editor checks. */
  @Parameter(property = "designer.workspace", required = true)
  private java.io.File workspace;

  /**
   * Captures the effective reactor plan for context selection.
   *
   * @throws MojoExecutionException if the effective build plan cannot be inspected or its metadata cannot be written
   */
  public void execute() throws MojoExecutionException {
    try {
      Path root = workspace.toPath().toRealPath();
      var activeProfiles = new HashSet<String>();
      for (var project : session.getProjects()) {
        Path base = project.getBasedir().toPath().toRealPath();
        if (!base.startsWith(root))
          throw new IllegalArgumentException("Module outside isolated reactor");
        var paths = new ArrayList<String>();
        paths.add(project.getBuild().getDirectory());
        paths.add(project.getBuild().getOutputDirectory());
        paths.add(project.getBuild().getTestOutputDirectory());
        paths.addAll(project.getCompileSourceRoots());
        paths.addAll(project.getTestCompileSourceRoots());
        project.getResources().forEach(r -> paths.add(r.getDirectory()));
        project.getTestResources().forEach(r -> paths.add(r.getDirectory()));
        for (String path : paths)
          if (!Path.of(path).toAbsolutePath().normalize().startsWith(base))
            throw new IllegalArgumentException(
                "Effective source/output path outside module: " + path);
        project.getActiveProfiles().forEach(p -> activeProfiles.add(p.getId()));
        project.getInjectedProfileIds().values().forEach(activeProfiles::addAll);
        validateNativeExecutions(project);
        getLog().info("Designer scope: " + root.relativize(base) + " (" + project.getId() + ")");
      }
      if (!activeProfiles.containsAll(session.getRequest().getActiveProfiles()))
        throw new IllegalArgumentException("Requested Maven profile did not activate");
    } catch (Exception e) {
      throw new MojoExecutionException("Unsupported effective Maven build plan", e);
    }
  }

  /**
   * Requires configured Native Build Tools executions in this JVM build to honor the skip flags.
   *
   * @param project selected effective Maven module
   * @throws Exception if a Native Image execution would run or Maven cannot inspect its plan
   */
  private void validateNativeExecutions(MavenProject project) throws Exception {
    if (project.getPlugin(NATIVE_PLUGIN) == null) return;
    var moduleSession = session.clone();
    moduleSession.setCurrentProject(project);
    var plan = lifecycle.calculateExecutionPlan(
        moduleSession, project, List.of(new LifecycleTask("clean"), new LifecycleTask("package")));
    for (var execution : plan.getMojoExecutions()) {
      if (!NATIVE_PLUGIN.equals(execution.getPlugin().getKey())
          || !NATIVE_GOALS.contains(execution.getGoal())) continue;
      var skip = execution.getConfiguration().getChild("skip");
      String configured = skip == null ? null : skip.getValue();
      var evaluator = new PluginParameterExpressionEvaluator(moduleSession, execution);
      if (configured != null && Boolean.parseBoolean(String.valueOf(evaluator.evaluate(configured))))
        continue;
      throw new IllegalArgumentException(
          "Native Image skip was overridden in " + project.getId() + " for "
              + execution.getGoal() + " (" + execution.getExecutionId() + "). "
              + "Use the Native Build Tools skip property or move this execution to a separate native build.");
    }
  }
}
