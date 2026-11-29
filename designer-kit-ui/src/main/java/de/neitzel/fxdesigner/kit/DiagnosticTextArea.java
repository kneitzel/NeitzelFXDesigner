package de.neitzel.fxdesigner.kit;

import de.neitzel.fxdesigner.host.HostServices.Diagnostic;
import java.util.*;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.control.skin.TextAreaSkin;
import javafx.scene.paint.Color;
import javafx.scene.shape.Path;

/** Diagnostic underlines in the existing TextArea; input, selection and undo stay unchanged. */
final class DiagnosticTextArea extends TextArea {
  /** Observations written by the verification probe. */
  private String evidence = "";
  /** Problems available for display or navigation. */
  private List<Diagnostic> diagnostics = List.of();

  /** Creates diagnostic text area. */
  DiagnosticTextArea() {
    setId("fxml-source");
  }

  /**
   * Collects the problems associated with the current source.
   *
   * @param text text to read or replace
   * @param values values forming the operation's input
   */
  void diagnostics(String text, List<Diagnostic> values) {
    evidence = text;
    diagnostics = List.copyOf(values);
    if (getSkin() instanceof HighlightSkin skin) skin.refresh();
  }

  /** {@inheritDoc} */
  @Override
  protected Skin<?> createDefaultSkin() {
    return new HighlightSkin(this);
  }

  /** Highlight skin for diagnostic text area. */
  private static final class HighlightSkin extends TextAreaSkin {
    /** Selected docking or editing region. */
    private final DiagnosticTextArea area;
    /** Marks retained for highlight skin. */
    private final List<Node> marks = new ArrayList<>();
    /** Whether dirty applies. */
    private boolean dirty = true;

    /**
     * Initializes highlight skin with area.
     *
     * @param area selected docking or editing region
     */
    HighlightSkin(DiagnosticTextArea area) {
      super(area);
      this.area = area;
      registerChangeListener(area.textProperty(), o -> refresh());
      registerChangeListener(area.fontProperty(), o -> refresh());
      registerChangeListener(area.widthProperty(), o -> refresh());
      registerChangeListener(area.heightProperty(), o -> refresh());
      registerChangeListener(area.wrapTextProperty(), o -> refresh());
    }

    /** Rebuilds the displayed diagnostic ranges for the current text. */
    void refresh() {
      dirty = true;
      area.requestLayout();
    }

    /** {@inheritDoc} */
    @Override
    protected void layoutChildren(double x, double y, double w, double h) {
      super.layoutChildren(x, y, w, h);
      // TextAreaSkin only resizes its ScrollPane; lay out its content before reading glyphs.
      for (var child : getChildren())
        if (child instanceof javafx.scene.Parent parent) parent.layout();
      if (!dirty) return;
      dirty = false;
      removeHighlight(marks);
      marks.clear();
      if (!area.getText().equals(area.evidence)) return;
      for (var d : area.diagnostics)
        d.range()
            .ifPresent(
                range -> {
                  if (range.end() > area.getLength() || range.start() == range.end()) return;
                  var path = new Path(getUnderlineShape(range.start(), range.end()));
                  path.setManaged(false);
                  path.setMouseTransparent(true);
                  path.setFill(null);
                  path.setStroke(
                      switch (d.severity()) {
                        case ERROR -> Color.FIREBRICK;
                        case WARNING -> Color.DARKORANGE;
                        case INFO -> Color.STEELBLUE;
                      });
                  path.setStrokeWidth(1.5);
                  path.getStyleClass().add("diagnostic-highlight");
                  path.getStyleClass()
                      .add("diagnostic-" + d.severity().name().toLowerCase(java.util.Locale.ROOT));
                  path.setUserData(d);
                  marks.add(path);
                  addHighlight(List.of(path), range.start());
                });
    }

    /** {@inheritDoc} */
    @Override
    public void dispose() {
      removeHighlight(marks);
      marks.clear();
      super.dispose();
    }
  }
}
