package de.neitzel.fxdesigner.standalone;

import javafx.event.Event;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.*;
import javafx.scene.text.Text;

/** Shared real-control mouse event assertions; native device checks are separate. */
public final class TextSelectionChecks {

  /** Creates the TextSelectionChecks fixture. */
  public TextSelectionChecks() {}

  /**
   * Dispatches the mouse gesture used by the UI check.
   *
   * @param t text input whose selection is being exercised
   * @param type declared type or category
   * @param count number of entries to process
   * @param index zero-based position in the selection
   * @param down whether down applies
   */
  static void mouse(
      TextInputControl t,
      javafx.event.EventType<MouseEvent> type,
      int count,
      int index,
      boolean down) {
    Text text = (Text) t.lookup(".text");
    Text prefix = new Text(t.getText().substring(0, index));
    prefix.setFont(t.getFont());
    var point =
        text.localToScene(
            prefix.getLayoutBounds().getWidth() + 1, text.getLayoutBounds().getCenterY());
    var screen = t.getScene().getRoot().localToScreen(point);
    Event.fireEvent(
        t,
        new MouseEvent(
            type,
            point.getX(),
            point.getY(),
            screen.getX(),
            screen.getY(),
            MouseButton.PRIMARY,
            count,
            false,
            false,
            false,
            false,
            down,
            false,
            false,
            false,
            false,
            type != MouseEvent.MOUSE_DRAGGED,
            new PickResult(t, point.getX(), point.getY())));
  }

  /**
   * Activates the requested control.
   *
   * @param t text input whose selection is being exercised
   * @param count number of entries to process
   * @param index zero-based position in the selection
   */
  static void click(TextInputControl t, int count, int index) {
    mouse(t, MouseEvent.MOUSE_PRESSED, count, index, true);
    mouse(t, MouseEvent.MOUSE_RELEASED, count, index, false);
  }

  /**
   * Executes the text selection scenario against the prepared fixture.
   *
   * @param t text input whose selection is being exercised
   * @param result report buffer receiving one pass or failure line per click and selection gesture
   */
  public static void run(TextInputControl t, StringBuilder result) {
    t.requestFocus();
    t.positionCaret(t.getLength());
    click(t, 1, 7);
    int caret = t.getCaretPosition();
    boolean single = t.getSelection().getLength() == 0 && caret > 0 && caret < t.getLength();
    result.append((single ? "PASS" : "FAIL") + " single click: " + t.getSelection() + "\n");
    t.positionCaret(t.getLength());
    click(t, 1, 8);
    click(t, 2, 8);
    boolean word = "bravo".equals(t.getSelectedText());
    result.append((word ? "PASS" : "FAIL") + " double click: " + t.getSelectedText() + "\n");
    t.positionCaret(t.getLength());
    mouse(t, MouseEvent.MOUSE_PRESSED, 1, 7, true);
    mouse(t, MouseEvent.MOUSE_DRAGGED, 1, 10, true);
    mouse(t, MouseEvent.MOUSE_RELEASED, 1, 10, false);
    boolean drag =
        t.getSelection().getStart() > 0
            && t.getSelection().getEnd() < t.getLength()
            && t.getSelection().getLength() > 0;
    result.append((drag ? "PASS" : "FAIL") + " interior drag: " + t.getSelection() + "\n");
    t.positionCaret(0);
    mouse(t, MouseEvent.MOUSE_PRESSED, 1, 10, true);
    mouse(t, MouseEvent.MOUSE_DRAGGED, 1, 7, true);
    mouse(t, MouseEvent.MOUSE_RELEASED, 1, 7, false);
    boolean reverse = t.getAnchor() == 10 && t.getCaretPosition() == 7;
    result.append(
        (reverse ? "PASS" : "FAIL")
            + " reverse drag: anchor="
            + t.getAnchor()
            + " caret="
            + t.getCaretPosition()
            + "\n");
    click(t, 3, 8);
    boolean triple = t.getSelectedText().equals(t.getText());
    result.append((triple ? "PASS" : "FAIL") + " triple click retains select-all\n");
    if (!single || !word || !drag || !reverse || !triple)
      throw new AssertionError("Kit must preserve native text selection");
  }
}
