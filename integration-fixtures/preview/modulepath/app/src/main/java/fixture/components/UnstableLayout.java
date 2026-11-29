package fixture.components;

/** Fixture node whose changing layout exercises the preview's readiness bounds. */
public class UnstableLayout extends javafx.scene.layout.VBox {
  /** Positions the child nodes within the available bounds. */
  protected void layoutChildren() {
    requestLayout();
  }
}
