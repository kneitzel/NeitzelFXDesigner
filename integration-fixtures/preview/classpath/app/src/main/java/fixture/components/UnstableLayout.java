package fixture.components;

public class UnstableLayout extends javafx.scene.layout.VBox {
  protected void layoutChildren() {
    requestLayout();
  }
}
