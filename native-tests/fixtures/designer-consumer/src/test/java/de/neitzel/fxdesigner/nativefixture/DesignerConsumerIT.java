package de.neitzel.fxdesigner.nativefixture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.neitzel.core.io.StringEncoder;
import de.neitzel.fxdesigner.contracts.EditBatch;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Qualifies a document edit through the packaged consumer's command-line interface. */
class DesignerConsumerIT {
  /** Creates the integration test. */
  DesignerConsumerIT() {}

  /**
   * Launches the executable outside the build tree and checks its edited document.
   *
   * @param workingDirectory fresh process working directory
   * @throws IOException if a test artifact cannot be read or written
   * @throws InterruptedException if the test is interrupted while waiting for the child
   * @throws URISyntaxException if a packaged dependency has an invalid location
   * @throws NoSuchAlgorithmException if SHA-256 is unavailable
   */
  @Test
  void appliesAnEditInPackagedProgram(@TempDir Path workingDirectory)
      throws IOException, InterruptedException, URISyntaxException, NoSuchAlgorithmException {
    Path target = Path.of(System.getProperty("native.tests.target"));
    Path executable = target.resolve("app/designer-consumer");
    Path reports = Files.createDirectories(target.resolve("failsafe-reports"));
    Path stdout = reports.resolve("designer-consumer.stdout");
    Path stderr = reports.resolve("designer-consumer.stderr");

    assertTrue(Files.isExecutable(executable), () -> "Missing packaged consumer: " + executable);
    Path contracts = artifactOf(EditBatch.class);
    Path neitzellib = artifactOf(StringEncoder.class);
    Files.writeString(
        reports.resolve("designer-consumer.sha256"),
        checksumLine(executable) + checksumLine(contracts) + checksumLine(neitzellib));

    var child =
        new ProcessBuilder(
                executable.toString(), "-XX:MissingRegistrationReportingMode=Exit", "Gr&#252;&#223;e")
            .directory(workingDirectory.toFile())
            .redirectOutput(stdout.toFile())
            .redirectError(stderr.toFile())
            .start();
    try {
      assertTrue(child.waitFor(15, TimeUnit.SECONDS), "Packaged consumer timed out after 15 seconds");
    } finally {
      if (child.isAlive()) {
        child.destroyForcibly();
        assertTrue(child.waitFor(5, TimeUnit.SECONDS), "Could not terminate the packaged consumer");
      }
    }

    assertEquals(0, child.exitValue(), () -> "See " + stderr + " for the native process failure");
    assertEquals("<Label text=\"Grüße\"/>" + System.lineSeparator(), Files.readString(stdout));
  }

  /**
   * Gets the standalone artifact that provided a runtime dependency.
   *
   * @param type class exposed by the dependency
   * @return path of its packaged JAR
   * @throws URISyntaxException if the class source has an invalid location
   */
  private static Path artifactOf(Class<?> type) throws URISyntaxException {
    Path path = Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI());
    assertTrue(Files.isRegularFile(path), () -> "Expected a dependency JAR at " + path);
    return path;
  }

  /**
   * Computes a SHA-256 line in the format accepted by {@code sha256sum}.
   *
   * @param artifact binary or JAR to hash
   * @return checksum followed by the filename and a newline
   * @throws IOException if the artifact cannot be read
   * @throws NoSuchAlgorithmException if SHA-256 is unavailable
   */
  private static String checksumLine(Path artifact) throws IOException, NoSuchAlgorithmException {
    var digest = MessageDigest.getInstance("SHA-256");
    try (InputStream input = new DigestInputStream(Files.newInputStream(artifact), digest)) {
      input.transferTo(OutputStream.nullOutputStream());
    }
    return HexFormat.of().formatHex(digest.digest()) + "  " + artifact.getFileName() + "\n";
  }
}
