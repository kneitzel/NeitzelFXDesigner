package de.neitzel.fxdesigner.intellij;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.fileEditor.*;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.UserDataHolderBase;
import com.intellij.openapi.vfs.VirtualFile;
import de.neitzel.fxdesigner.kit.DesignerPane;
import de.neitzel.fxdesigner.workflow.ConfigurationDraft;
import java.awt.BorderLayout;
import java.beans.*;
import java.nio.file.*;
import java.util.List;
import javafx.application.Platform;
import javafx.embed.swing.JFXPanel;
import javafx.scene.Scene;
import javax.swing.*;

/** IDE-owned FXML remains available in its normal text editor when designer setup fails. */
public final class DesignerFileEditor extends UserDataHolderBase implements FileEditor {
  private final Project project;
  private final VirtualFile file;
  private final JPanel panel = new JPanel(new BorderLayout());
  private final JLabel status = new JLabel("Checking exclusive JavaFX setup…");
  private final PropertyChangeSupport changes = new PropertyChangeSupport(this);
  private volatile boolean disposed;
  private boolean started;
  private IntellijHost host;
  private DesignerPane pane;
  private JFXPanel bridge;
  private Timer gate;

  DesignerFileEditor(Project project, VirtualFile file) {
    this.project = project;
    this.file = file;
    panel.add(status, BorderLayout.NORTH);
  }

  @Override
  public void selectNotify() {
    if (started || disposed) return;
    started = true;
    ApplicationManager.getApplication()
        .executeOnPooledThread(
            () -> {
              try {
                ToolkitGate.check(project, file);
                var launch = ProjectLaunch.load(project, file, this::setupChoice, this::reviewDraft);
                SwingUtilities.invokeLater(
                    () -> {
                      if (disposed) return;
                      try {
                        host =
                            new IntellijHost(
                                project,
                                launch.runtimes(),
                                d -> SwingUtilities.invokeLater(() -> status.setText(d.message())));
                        var previous = Thread.currentThread().getContextClassLoader();
                        try {
                          Thread.currentThread().setContextClassLoader(getClass().getClassLoader());
                          bridge = new JFXPanel();
                        } finally {
                          Thread.currentThread().setContextClassLoader(previous);
                        }
                        panel.add(bridge, BorderLayout.CENTER);
                        panel.revalidate();
                        Platform.setImplicitExit(false);
                        Platform.runLater(
                            () -> {
                              if (disposed) return;
                              try {
                                Thread.currentThread()
                                    .setContextClassLoader(getClass().getClassLoader());
                                pane =
                                    new DesignerPane(
                                        host.services(), launch, Path.of(file.getPath()));
                                bridge.setScene(new Scene(pane, 1200, 800));
                                SwingUtilities.invokeLater(
                                    () ->
                                        status.setText(
                                            "Neitzel FX Designer · JavaFX 26 · native IDE"
                                                + " documents"));
                              } catch (Exception e) {
                                failed(e);
                              }
                            });
                        gate =
                            new Timer(
                                500,
                                e -> {
                                  if (!ToolkitGate.allowed()) {
                                    status.setText(
                                        "JavaFX configuration changed; restart required");
                                    Platform.runLater(
                                        () -> {
                                          if (pane != null) {
                                            pane.close();
                                            pane.setDisable(true);
                                          }
                                        });
                                  }
                                });
                        gate.start();
                      } catch (Exception e) {
                        failed(e);
                      }
                    });
              } catch (Exception e) {
                failed(e);
              }
            });
  }

  private String setupChoice(String question, List<String> candidates) throws Exception {
    var choice = new java.util.concurrent.atomic.AtomicReference<String>();
    SwingUtilities.invokeAndWait(
        () -> {
          if (disposed) return;
          var input = new JComboBox<>(candidates.toArray(String[]::new));
          input.setEditable(true);
          input.setSelectedIndex(-1);
          int result = JOptionPane.showConfirmDialog(panel, new Object[] {question, input},
              "Neitzel FX Designer setup", JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
          if (result == JOptionPane.OK_OPTION) choice.set((String) input.getEditor().getItem());
        });
    return choice.get();
  }

  private boolean reviewDraft(ConfigurationDraft draft) throws Exception {
    var accepted = new java.util.concurrent.atomic.AtomicBoolean();
    SwingUtilities.invokeAndWait(() -> {
      if (disposed) return;
      var text = new JTextArea(draft.reviewText(), 22, 76);
      text.setEditable(false);
      text.setCaretPosition(0);
      String create = draft.scaffold().isEmpty() ? "Create configuration" : "Create configuration and provider scaffold";
      Object[] buttons = {create, "Cancel"};
      accepted.set(JOptionPane.showOptionDialog(panel, new JScrollPane(text),
          "Set up Neitzel FX Designer", JOptionPane.OK_CANCEL_OPTION,
          JOptionPane.PLAIN_MESSAGE, null, buttons, buttons[0]) == 0);
    });
    return accepted.get();
  }

  private void failed(Throwable error) {
    SwingUtilities.invokeLater(
        () ->
            status.setText(
                "Designer unavailable: "
                    + error.getMessage()
                    + ". Source editing remains available."));
  }

  public JComponent getComponent() {
    return panel;
  }

  public JComponent getPreferredFocusedComponent() {
    return bridge == null ? panel : bridge;
  }

  public String getName() {
    return "Neitzel Designer";
  }

  public boolean isModified() {
    return false;
  }

  public boolean isValid() {
    return !disposed && file.isValid();
  }

  public VirtualFile getFile() {
    return file;
  }

  public void setState(FileEditorState state) {}

  public void addPropertyChangeListener(PropertyChangeListener listener) {
    changes.addPropertyChangeListener(listener);
  }

  public void removePropertyChangeListener(PropertyChangeListener listener) {
    changes.removePropertyChangeListener(listener);
  }

  public void dispose() {
    disposed = true;
    if (gate != null) gate.stop();
    if (pane != null)
      Platform.runLater(
          () ->
              pane.flush()
                  .whenComplete(
                      (v, error) -> {
                        pane.close();
                        bridge.setScene(null);
                        if (host != null) host.close();
                      }));
    else if (host != null) host.close();
  }
}
