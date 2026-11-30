package de.neitzel.fxdesigner.intellij;

import com.intellij.openapi.fileEditor.*;
import com.intellij.openapi.project.*;
import com.intellij.openapi.vfs.VirtualFile;

/** Registers the Neitzel designer as an IntelliJ file editor for supported FXML. */
public final class DesignerEditorProvider implements FileEditorProvider, DumbAware {

  /** Creates an instance of {@code DesignerEditorProvider}. */
  public DesignerEditorProvider() {}

  /**
   * Checks whether this IDE file can be opened by the designer editor.
   *
   * @param project project owning the resources
   * @param file IntelliJ virtual file backing the editor
   * @return whether the accept condition holds
   */
  public boolean accept(Project project, VirtualFile file) {
    return !file.isDirectory() && "fxml".equalsIgnoreCase(file.getExtension());
  }

  /**
   * Creates the designer editor for the selected IDE file.
   *
   * @param project project owning the resources
   * @param file IntelliJ virtual file backing the editor
   * @return the designer editor for the selected IDE file
   */
  public FileEditor createEditor(Project project, VirtualFile file) {
    return new DesignerFileEditor(project, file);
  }

  /**
   * Identifies the file-editor provider in the IntelliJ extension registry.
   *
   * @return {@code neitzel-fx-designer}
   */
  public String getEditorTypeId() {
    return "neitzel-fx-designer";
  }

  /**
   * Selects how the designer appears alongside the IDE's text editor.
   *
   * @return policy
   */
  public FileEditorPolicy getPolicy() {
    return FileEditorPolicy.PLACE_AFTER_DEFAULT_EDITOR;
  }
}
