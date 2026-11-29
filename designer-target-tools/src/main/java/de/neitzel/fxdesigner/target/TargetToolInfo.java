package de.neitzel.fxdesigner.target;

import de.neitzel.fx.view.ViewLoader;
import de.neitzel.fxdesigner.contracts.DocumentSnapshot;
import de.neitzel.fxdesigner.preview.ExampleDescriptor;

/** Target-side linkage smoke entry point; it is not yet a discovery/rendering worker. */
public final class TargetToolInfo {
  /** Prevents instantiation of the static target tool info helpers. */
  private TargetToolInfo() {}

  /**
   * Runs the target tool info entry point.
   *
   * @param args arguments passed by the launcher
   */
  public static void main(String[] args) {
    System.out.println("target-java=" + Runtime.version().feature());
    System.out.println("loader=" + ViewLoader.class.getName());
    System.out.println("preview-api=" + ExampleDescriptor.class.getName());
    System.out.println("contracts=" + DocumentSnapshot.class.getName());
  }
}
