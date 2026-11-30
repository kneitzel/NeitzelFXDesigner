package de.neitzel.fxdesigner.intellij;

import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.newvfs.impl.VfsRootAccess;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import java.nio.file.*;

/** Verifies build input inventory behavior in the IntelliJ host. */
public final class BuildInputInventoryTest extends BasePlatformTestCase {

  /** Creates the BuildInputInventoryTest fixture. */
  public BuildInputInventoryTest() {}

  /**
   * Verifies that test native Java draft inventory and autosave before explicit save.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  public void testNativeJavaDraftInventoryAndAutosaveBeforeExplicitSave() throws Exception {
    Path file = Files.createTempFile("designer-build-input-", ".java").toRealPath();
    Files.writeString(file, "class Original {}");
    VfsRootAccess.allowRootAccess(getTestRootDisposable(), file.toString());
    try (var documents = new IntellijDocuments(getProject())) {
      var virtual = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(file);
      var nativeDocument = FileDocumentManager.getInstance().getDocument(virtual);
      WriteCommandAction.runWriteCommandAction(
          getProject(), () -> nativeDocument.setText("class Edited {}"));
      var draft =
          documents.unsaved().toCompletableFuture().get().stream()
              .filter(d -> d.document().equals(file.toUri()))
              .findFirst()
              .orElseThrow();
      assertTrue(draft.dirty());
      FileDocumentManager.getInstance().saveDocument(nativeDocument);
      try (var handle = documents.open(file.toUri()).toCompletableFuture().get()) {
        assertFalse(handle.save(draft.revision()).toCompletableFuture().get().dirty());
      }
      assertEquals("class Edited {}", Files.readString(file));
    } finally {
      Files.deleteIfExists(file);
    }
  }
}
