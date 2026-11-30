package de.neitzel.fxdesigner.intellij;

import com.intellij.openapi.application.*;
import com.intellij.openapi.fileEditor.FileEditorProvider;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.registry.*;
import com.intellij.openapi.vfs.VirtualFile;
import java.nio.file.*;
import java.util.concurrent.*;

/**
 * Qualified exclusive JavaFX 27 setup. Never initializes Glass when bundled embedding is enabled.
 */
final class ToolkitGate {

  /** Creates an instance of {@code ToolkitGate}. */
  ToolkitGate() {}

  /** Whether initialized applies. */
  private static boolean initialized;
  /** Whether revoked applies. */
  private static volatile boolean revoked;

  /**
   * Rejects incompatible IDE embedding before initializing the JavaFX toolkit.
   *
   * @param project project owning the resources
   * @param file IntelliJ virtual file backing the editor
   * @throws Exception if the IDE embedding setting or loaded native libraries cannot be verified
   */
  static synchronized void check(Project project, VirtualFile file) throws Exception {
    if (revoked) throw new IllegalStateException("JavaFX configuration changed; restart IntelliJ");
    if (!ApplicationInfo.getInstance().getBuild().asString().endsWith("263.7307.200"))
      throw new IllegalStateException("Designer requires the qualified IntelliJ 263.7307.200 SDK");
    if (Registry.is("embed.scene.builder"))
      throw new IllegalStateException(
          "Disable embed.scene.builder in IntelliJ Registry and restart. Keep JavaFX/FXML language"
              + " support enabled.");
    var provider =
        FileEditorProvider.EP_FILE_EDITOR_PROVIDER.getExtensionList().stream()
            .filter(p -> p.getEditorTypeId().equals("JavaFX-Scene-Builder"))
            .findFirst()
            .orElseThrow(
                () -> new IllegalStateException("Bundled Scene Builder contract unavailable"));
    if (ReadAction.compute(() -> provider.accept(project, file)))
      throw new IllegalStateException("Bundled Scene Builder still accepts FXML; restart IntelliJ");
    if (initialized) return;
    Path log = Files.createTempFile("designer-native-", ".txt");
    try {
      var process =
          new ProcessBuilder(
                  Path.of(System.getProperty("java.home"), "bin", "jcmd").toString(),
                  Long.toString(ProcessHandle.current().pid()),
                  "VM.dynlibs")
              .redirectErrorStream(true)
              .redirectOutput(log.toFile())
              .start();
      if (!process.waitFor(15, TimeUnit.SECONDS)) {
        process.destroyForcibly();
        throw new IllegalStateException("Cannot inspect loaded JavaFX libraries");
      }
      if (process.exitValue() != 0 || Files.readString(log).contains("libglass."))
        throw new IllegalStateException(
            "JavaFX already loaded or native inspection unavailable; restart with bundled Scene"
                + " Builder disabled");
    } finally {
      Files.deleteIfExists(log);
    }
    Registry.get("embed.scene.builder")
        .addListener(
            new RegistryValueListener() {
              public void afterValueChanged(RegistryValue value) {
                revoked = true;
              }
            },
            ApplicationManager.getApplication());
    initialized = true;
  }

  /**
   * Checks compatibility with the supported IDE toolkit configuration.
   *
   * @return whether the allowed condition holds
   */
  static boolean allowed() {
    return !revoked && !Registry.is("embed.scene.builder");
  }
}
