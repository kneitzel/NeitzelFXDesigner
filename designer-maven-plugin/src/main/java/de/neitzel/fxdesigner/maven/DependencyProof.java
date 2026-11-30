package de.neitzel.fxdesigner.maven;

import java.nio.file.*;
import java.util.*;
import org.apache.maven.project.MavenProject;

/** Captures artifact signatures so a build can verify the inputs used for discovery. */
final class DependencyProof {

  /** Creates an instance of {@code DependencyProof}. */
  DependencyProof() {}

  /**
   * Computes a signature for verifying the captured dependency.
   *
   * @param path filesystem path used for dependency proof
   * @return signature used to compare the captured and current inputs
   * @throws Exception if the dependency artifact cannot be read to compute its signature
   */
  static String signature(Path path) throws Exception {
    var a = Files.readAttributes(path, java.nio.file.attribute.BasicFileAttributes.class);
    var hash = java.security.MessageDigest.getInstance("SHA-256");
    try (var in = Files.newInputStream(path)) {
      byte[] b = new byte[65536];
      for (int n; (n = in.read(b)) != -1; ) hash.update(b, 0, n);
    }
    return HexFormat.of().formatHex(hash.digest())
        + ":"
        + a.size()
        + ":"
        + a.lastModifiedTime()
        + ":"
        + a.fileKey();
  }

  /**
   * Records the resolved dependency artifacts for this build.
   *
   * @param project project owning the resources
   * @return captured metadata describing the inputs of the build
   * @throws Exception if a resolved dependency cannot be identified or its signature cannot be captured
   */
  static Properties capture(MavenProject project) throws Exception {
    var p = new Properties();
    int n = 0;
    for (var a : project.getArtifacts()) {
      Path path = a.getFile().toPath().toRealPath();
      if (!Files.isRegularFile(path))
        throw new IllegalArgumentException("Dependency is not a packaged file: " + path);
      p.setProperty("artifact." + n + ".path", path.toString());
      p.setProperty("artifact." + n + ".coordinates", a.getId());
      p.setProperty("artifact." + n + ".signature", signature(path));
      n++;
    }
    p.setProperty("artifact.count", Integer.toString(n));
    return p;
  }

  /**
   * Identifies the resolved dependency artifact.
   *
   * @param project project owning the resources
   * @return identifier used to locate the requested entry
   * @throws Exception if the dependency cannot be identified from its coordinates or resolved file
   */
  static String id(MavenProject project) throws Exception {
    return HexFormat.of()
        .formatHex(
            java.security.MessageDigest.getInstance("SHA-256")
                .digest(
                    project
                        .getBasedir()
                        .getCanonicalPath()
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8)));
  }

  /**
   * Checks the resolved artifacts against the dependency capture.
   *
   * @param p named settings or metadata read by the caller
   * @throws Exception if the recorded dependency evidence cannot be read or no longer matches the resolved inputs
   */
  static void verify(Properties p) throws Exception {
    int n = Integer.parseInt(p.getProperty("artifact.count"));
    for (int i = 0; i < n; i++)
      if (!signature(Path.of(p.getProperty("artifact." + i + ".path")))
          .equals(p.getProperty("artifact." + i + ".signature")))
        throw new IllegalStateException("Dependency changed during Maven build");
  }
}
