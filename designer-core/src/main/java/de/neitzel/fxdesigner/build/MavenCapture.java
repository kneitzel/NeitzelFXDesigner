package de.neitzel.fxdesigner.build;

import de.neitzel.fxdesigner.config.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Reads machine-readable metadata emitted by the dedicated Maven plugin, never console parsing. */
final class MavenCapture {

  /** Creates an instance of {@code MavenCapture}. */
  MavenCapture() {}

  /**
   * Result for Maven capture carrying runtime, reactor and coordinates.
   *
   * @param runtime runtime used by the target application
   * @param reactor effective Maven reactor for this selection
   * @param coordinates Maven coordinates recorded for the resolved reactor
   * @param dependencyProof evidence that resolved dependencies match the captured artifacts
   */
  record Result(
      List<Path> runtime,
      ContextCatalog.ReactorView reactor,
      Map<String, String> coordinates,
      Map<Path, String> dependencyProof) {}

  /**
   * Decodes the indexed entries in a Maven capture.
   *
   * @param p named settings or metadata read by the caller
   * @param key lookup key
   * @return the indexed entries in a Maven capture
   * @throws IOException if reading or writing the required data fails
   */
  static List<String> list(Properties p, String key) throws IOException {
    int count = Integer.parseInt(p.getProperty(key + ".count"));
    if (count < 0 || count > 100000) throw new IOException("Invalid metadata count");
    var values = new ArrayList<String>();
    for (int i = 0; i < count; i++)
      values.add(Objects.requireNonNull(p.getProperty(key + "." + i)));
    return values;
  }

  /**
   * Reads the captured runtime, coordinates and reactor description.
   *
   * @param directory filesystem directory used by this operation
   * @param workspace path to workspace
   * @param original original file or source before the proposed edit
   * @param context designer configuration context
   * @return decoded result
   * @throws IOException if reading or writing the required data fails
   */
  static Result read(
      Path directory, Path workspace, Path original, DesignerConfiguration.Context context)
      throws IOException {
    var projects = new HashMap<Path, Properties>();
    try (var files = Files.list(directory)) {
      for (Path file : files.filter(p -> p.toString().endsWith(".properties")).toList()) {
        var p = new Properties();
        try (var in = Files.newInputStream(file)) {
          p.load(in);
        }
        if (!"2".equals(p.getProperty("format")))
          throw new IOException("Unsupported Maven metadata");
        Path module = Path.of(p.getProperty("module")).toRealPath();
        if (!module.startsWith(workspace)) throw new IOException("Module outside isolated reactor");
        projects.put(module, p);
      }
    }
    Path app = workspace.resolve(context.applicationModule()).normalize();
    Path preview =
        context.preview().sourceSet().equals("module")
            ? workspace.resolve(context.preview().module()).normalize()
            : app;
    var ordered = new LinkedHashSet<Path>();
    var coords = new TreeMap<String, String>();
    var proof = new LinkedHashMap<Path, String>();
    var modules = new ArrayList<ContextCatalog.MavenModule>();
    for (var e : projects.entrySet()) {
      var p = e.getValue();
      int artifactCount = Integer.parseInt(p.getProperty("artifact.count"));
      if (artifactCount < 0 || artifactCount > 100000)
        throw new IOException("Invalid dependency proof count");
      for (int i = 0; i < artifactCount; i++) {
        Path artifact = Path.of(p.getProperty("artifact." + i + ".path"));
        String signature = p.getProperty("artifact." + i + ".signature");
        if (proof.putIfAbsent(artifact, signature) != null
            && !proof.get(artifact).equals(signature))
          throw new IOException("Dependency identity changed between projects");
        coords.put("artifact:" + artifact, p.getProperty("artifact." + i + ".coordinates"));
      }
      var sources = new ArrayList<Path>();
      for (String s : list(p, "sources")) {
        Path source = Path.of(s).normalize();
        if (!source.startsWith(e.getKey())) throw new IOException("Source root outside its module");
        Path originalSource = original.resolve(workspace.relativize(source));
        if (Files.isDirectory(originalSource)
            && InputTree.included(original, original.relativize(originalSource)))
          sources.add(originalSource);
      }
      var deps = new HashSet<Path>();
      for (String d : list(p, "dependencies"))
        deps.add(original.resolve(workspace.relativize(Path.of(d))));
      modules.add(
          new ContextCatalog.MavenModule(
              original.resolve(workspace.relativize(e.getKey())), sources, deps));
      coords.put(workspace.relativize(e.getKey()).toString(), p.getProperty("coordinates"));
    }
    for (Path selected : new LinkedHashSet<>(List.of(preview, app))) {
      Properties p = projects.get(selected);
      if (p == null) throw new IOException("Selected module absent from Maven result");
      boolean test = selected.equals(app) && context.preview().sourceSet().equals("test");
      for (String item : list(p, test ? "test" : "runtime")) {
        Path path = Path.of(item).toAbsolutePath().normalize();
        if (Files.exists(path)) ordered.add(path.toRealPath());
        else if (!path.startsWith(workspace))
          throw new IOException("Missing runtime dependency: " + path);
      }
    }
    if (ordered.isEmpty()) throw new IOException("Maven returned no runtime outputs");
    return new Result(
        List.copyOf(ordered),
        new ContextCatalog.ReactorView(context.mavenProfiles(), modules),
        Map.copyOf(coords),
        Map.copyOf(proof));
  }
}
