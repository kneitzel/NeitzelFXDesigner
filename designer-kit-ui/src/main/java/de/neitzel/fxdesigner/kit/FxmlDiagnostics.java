package de.neitzel.fxdesigner.kit;

import de.neitzel.fxdesigner.contracts.DocumentSnapshot;
import de.neitzel.fxdesigner.host.HostServices.*;
import de.neitzel.fxdesigner.protocol.BindingMetadata.Problem;
import java.util.*;
import org.w3c.dom.Element;
import org.xml.sax.SAXParseException;

/** Maps shared validation evidence to the authoritative FXML, never to the Kit projection. */
final class FxmlDiagnostics {

  /** Creates an instance of {@code FxmlDiagnostics}. */
  FxmlDiagnostics() {}

  /**
   * Collects errors discoverable directly from the document source.
   *
   * @param source input source for the operation
   * @return errors discoverable directly from the document source
   */
  static List<Diagnostic> local(DocumentSnapshot source) {
    var messages = new LinkedHashSet<String>();
    int offset = 0;
    var located = new ArrayList<Diagnostic>();
    try {
      var xml = new BindingDocument(source.text());
      offset = xml.source.tags.getFirst().start();
      located.addAll(DiagnosticActions.localBindings(source, xml));
      var detailed =
          located.stream().map(Diagnostic::message).collect(java.util.stream.Collectors.toSet());
      xml.errors().stream().filter(m -> !detailed.contains(m)).forEach(messages::add);
      messages.addAll(new TableDocument(source.text()).errors());
      messages.addAll(new ReferenceDocument(source.text()).referenceErrors());
    } catch (Exception e) {
      if (e instanceof SAXParseException parse)
        offset = offset(source.text(), parse.getLineNumber() - 1, parse.getColumnNumber() - 1);
      messages.add(String.valueOf(e.getMessage()));
    }
    int origin = offset;
    located.addAll(
        messages.stream().map(m -> diagnostic(source, "FXML", "ERROR", m, origin)).toList());
    return List.copyOf(located);
  }

  /**
   * Locates the source element corresponding to the diagnostic target.
   *
   * @param source input source for the operation
   * @param problems validation problems found during discovery
   * @return destination of the operation
   */
  static List<Diagnostic> target(DocumentSnapshot source, List<Problem> problems) {
    var result = new LinkedHashSet<Diagnostic>();
    try {
      var xml = new BindingDocument(source.text());
      for (var p : problems) {
        var matches = new ArrayList<Integer>();
        for (int i = 0; i < xml.elements.size(); i++) {
          var e = xml.elements.get(i);
          if ((xml.named(e, "DirectBinding") || xml.named(e, "ComputedBinding"))
              && property(e, "control").equals(p.control())
              && property(e, "property").equals(p.property())) matches.add(i);
          else if (xml.named(e, "CommandBinding")
              && p.property().equals("command")
              && property(e, "control").equals(p.control())) matches.add(i);
          else if (xml.named(e, "Repeat")
              && p.property().equals("children")
              && property(e, "pane").equals(p.control())) matches.add(i);
        }
        if (matches.isEmpty()) {
          for (int i = 0; i < xml.elements.size(); i++) {
            var e = xml.elements.get(i);
            if ((!p.control().isEmpty()
                    && e.getAttributeNS(BindingDocument.FX, "id").equals(p.control()))
                || xml.named(e, "Table") && p.control().equals("Table #" + i)) matches.add(i);
          }
        }
        // Unknown or aggregate origins remain at the document root, not a guessed Java/Row
        // location.
        if (matches.isEmpty()) matches.add(0);
        for (int i : matches)
          result.add(
              DiagnosticActions.at(
                  source, xml, i, "Bindings", Severity.valueOf(p.severity()), p.message(), true));
      }
    } catch (Exception e) {
      return local(source);
    }
    return List.copyOf(result);
  }

  /**
   * Locates the property declaration associated with a diagnostic.
   *
   * @param e XML element whose declaration is being inspected
   * @param name name used for lookup or display
   * @return property addressed on the selected object
   */
  private static String property(Element e, String name) {
    if (e.hasAttribute(name)) return e.getAttribute(name);
    for (var n = e.getFirstChild(); n != null; n = n.getNextSibling())
      if (n instanceof Element child && child.getTagName().equals(name))
        return child.getTextContent().trim();
    return "";
  }

  /**
   * Creates a diagnostic referencing a location in the original FXML.
   *
   * @param source input source for the operation
   * @param operation requested protocol operation
   * @param severity diagnostic importance shown by the host
   * @param message message delivered to the caller
   * @param offset position within the source text
   * @return problem and source location reported to the user
   */
  private static Diagnostic diagnostic(
      DocumentSnapshot source, String operation, String severity, String message, int offset) {
    return new Diagnostic(
        operation,
        Severity.valueOf(severity),
        message,
        Optional.of(new Location(source.document(), offset)),
        Optional.of(new SourceRange(offset, Math.min(source.text().length(), offset + 1))),
        List.of());
  }

  /**
   * Maps the diagnostic location to a source offset.
   *
   * @param text text to read or replace
   * @param line output line emitted by the running process
   * @param column column to inspect or edit
   * @return position within the source text
   */
  static int offset(String text, int line, int column) {
    int at = 0;
    for (int n = 0; n < line && at < text.length(); n++) {
      int next = text.indexOf('\n', at);
      at = next < 0 ? text.length() : next + 1;
    }
    return Math.min(text.length(), at + Math.max(0, column));
  }
}
