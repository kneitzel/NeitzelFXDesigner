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
  /** Project owning the resources. */
  private final Project project;
  /** File read or updated by the operation. */
  private final VirtualFile file;
  /** Editor surface associated with the operation. */
  private final JPanel panel = new JPanel(new BorderLayout());
  /** Current outcome or availability classification. */
  private final JLabel status = new JLabel("Checking exclusive JavaFX setup…");
  /** Observed document or model changes used by the check. */
  private final PropertyChangeSupport changes = new PropertyChangeSupport(this);
  /** Whether disposed applies. */
  private volatile boolean disposed;
  /** Whether started applies. */
  private boolean started;
  /** Adapter providing document, navigation and diagnostic services. */
  private IntellijHost host;
  /** Designer surface used by the operation. */
  private DesignerPane pane;
  /** Connects the registered IDE editor to the shared designer surface. */
  private JFXPanel bridge;
  /** Synchronization or validation point before execution is allowed to proceed. */
  private Timer gate;

  /**
   * Initializes designer file editor with project and file.
   *
   * @param project project owning the resources
   * @param file IntelliJ virtual file backing the editor
   */
  DesignerFileEditor(Project project, VirtualFile file) {
    this.project = project;
    this.file = file;
    panel.add(status, BorderLayout.NORTH);
  }

  /** {@inheritDoc} */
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
                                            "Neitzel FX Designer · JavaFX 27 · native IDE"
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

  /**
   * Requests the user's selection among the available project setup options.
   *
   * @param question prompt explaining the setup choice to present to the user
   * @param candidates eligible alternatives in the current selection
   * @return text produced for designer file editor
   * @throws Exception if the IDE cannot complete the setup dialog on its UI thread
   */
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

  /**
   * Presents the proposed project setup for the user's approval.
   *
   * @param draft in-memory source before saving
   * @return whether the review draft condition holds
   * @throws Exception if the IDE cannot present or complete the proposed configuration review
   */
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

  /**
   * Shows the diagnostic for a failed editor initialization.
   *
   * @param error cause or diagnostic describing the failure
   */
  private void failed(Throwable error) {
    SwingUtilities.invokeLater(
        () ->
            status.setText(
                "Designer unavailable: "
                    + error.getMessage()
                    + ". Source editing remains available."));
  }

  /**
   * Returns the component presented by the IntelliJ editor.
   *
   * @return editor surface associated with the operation
   */
  public JComponent getComponent() {
    return panel;
  }

  /**
   * Chooses the component to focus when opening this editor.
   *
   * @return preferred focused component
   */
  public JComponent getPreferredFocusedComponent() {
    return bridge == null ? panel : bridge;
  }

  /**
   * Returns {@code Neitzel Designer}.
   *
   * @return {@code Neitzel Designer}
   */
  public String getName() {
    return "Neitzel Designer";
  }

  /**
   * Reports whether the underlying source document contains unsaved edits.
   *
   * @return {@code false} for this implementation
   */
  public boolean isModified() {
    return false;
  }

  /**
   * Reports whether the IDE editor can still represent its file.
   *
   * @return whether valid applies
   */
  public boolean isValid() {
    return !disposed && file.isValid();
  }

  /**
   * Returns file read or updated by the operation.
   *
   * @return file read or updated by the operation
   */
  public VirtualFile getFile() {
    return file;
  }

  /**
   * Receives an editor state restored by IntelliJ.
   *
   * @param state state associated with the current operation
   */
  public void setState(FileEditorState state) {}

  /**
   * Subscribes to changes in editor properties.
   *
   * @param listener callback notified when the observed state changes
   */
  public void addPropertyChangeListener(PropertyChangeListener listener) {
    changes.addPropertyChangeListener(listener);
  }

  /**
   * Unsubscribes from editor property changes.
   *
   * @param listener callback notified when the observed state changes
   */
  public void removePropertyChangeListener(PropertyChangeListener listener) {
    changes.removePropertyChangeListener(listener);
  }

  /** Releases resources owned by the editor. */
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
