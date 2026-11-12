package de.neitzel.fxdesigner.intellij;

import com.intellij.openapi.fileEditor.*;
import com.intellij.openapi.project.*;
import com.intellij.openapi.vfs.VirtualFile;

public final class DesignerEditorProvider implements FileEditorProvider, DumbAware {
  public boolean accept(Project project, VirtualFile file) {
    return !file.isDirectory() && "fxml".equalsIgnoreCase(file.getExtension());
  }

  public FileEditor createEditor(Project project, VirtualFile file) {
    return new DesignerFileEditor(project, file);
  }

  public String getEditorTypeId() {
    return "neitzel-fx-designer";
  }

  public FileEditorPolicy getPolicy() {
    return FileEditorPolicy.PLACE_AFTER_DEFAULT_EDITOR;
  }
}
