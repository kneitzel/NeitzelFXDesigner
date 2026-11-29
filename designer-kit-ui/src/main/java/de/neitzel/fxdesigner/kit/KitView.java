package de.neitzel.fxdesigner.kit;

import com.oracle.javafx.scenebuilder.kit.editor.EditorController;
import de.neitzel.fxdesigner.host.HostServices;
import java.util.Objects;
import javafx.application.Platform;

/**
 * Shared Kit instance. Host setup/toolkit checks must complete before construction on the FX
 * thread.
 */
public final class KitView {
  /** Adapter providing document, navigation and diagnostic services. */
  private final HostServices host;
  /** Editor receiving the operation. */
  private final EditorController editor;

  /**
   * Initializes kit view with host.
   *
   * @param host adapter providing document, navigation and diagnostic services
   */
  public KitView(HostServices host) {
    if (!Platform.isFxApplicationThread())
      throw new IllegalStateException("Kit requires the FX thread");
    this.host = Objects.requireNonNull(host);
    this.editor = new EditorController();
  }

  /**
   * Returns editor receiving the operation.
   *
   * @return editor receiving the operation
   */
  public EditorController editor() {
    return editor;
  }

  /**
   * Returns adapter providing document, navigation and diagnostic services.
   *
   * @return adapter providing document, navigation and diagnostic services
   */
  public HostServices host() {
    return host;
  }
}
