package de.neitzel.fxdesigner.kit;

import de.neitzel.fxdesigner.contracts.DocumentSnapshot;
import de.neitzel.fxdesigner.contracts.EditBatch.Replacement;
import de.neitzel.fxdesigner.host.HostServices.*;
import java.util.*;
import org.w3c.dom.Element;

/** Conservative, lexical fixes; no inference about application semantics. */
final class DiagnosticActions {
  static List<Diagnostic> localBindings(DocumentSnapshot source, BindingDocument xml) {
    var out = new ArrayList<Diagnostic>();
    var occupied = new HashSet<String>();
    for (int i = 0; i < xml.elements.size(); i++) {
      Element e = xml.elements.get(i);
      if (!binding(xml, e) || children(e)) continue;
      if (xml.named(e, "DirectBinding")
          && !Set.of("view", "model", "both").contains(e.getAttribute("direction"))) {
        var tag = xml.source.tags.get(i);
        var attr = tag.attributes().get("direction");
        var range =
            attr == null
                ? new SourceRange(tag.start(), tag.openEnd())
                : new SourceRange(
                    attr.valueStart() == attr.valueEnd() ? attr.start() : attr.valueStart(),
                    attr.valueStart() == attr.valueEnd() ? attr.end() : attr.valueEnd());
        var choices = new ArrayList<QuickFix>();
        if (source.writable())
          for (String direction : List.of("view", "model", "both"))
            choices.add(
                new QuickFix(
                    "Set binding direction to " + direction,
                    xml.source.attributes(i, Map.of("direction", direction))));
        out.add(
            new Diagnostic(
                "FXML",
                Severity.ERROR,
                "Invalid or missing direction: "
                    + e.getAttribute("control")
                    + "."
                    + e.getAttribute("property"),
                Optional.of(new Location(source.document(), range.start())),
                Optional.of(range),
                choices));
      }
      if (!xml.named(e, "Repeat")) {
        String target = e.getAttribute("control") + "." + e.getAttribute("property");
        if (!occupied.add(target))
          out.add(
              at(
                  source,
                  xml,
                  i,
                  "FXML",
                  Severity.ERROR,
                  "Duplicate binding target: " + target,
                  true));
      }
    }
    return out;
  }

  static Diagnostic at(
      DocumentSnapshot source,
      BindingDocument xml,
      int index,
      String operation,
      Severity severity,
      String message,
      boolean allowRemoval) {
    var tag = xml.source.tags.get(index);
    var e = xml.elements.get(index);
    var fixes =
        source.writable()
                && allowRemoval
                && severity == Severity.ERROR
                && binding(xml, e)
                && !children(e)
                && !e.hasAttributeNS(BindingDocument.FX, "id")
            ? List.of(
                new QuickFix(
                    "Remove this binding declaration",
                    List.of(new Replacement(tag.start(), tag.end(), ""))))
            : List.<QuickFix>of();
    return new Diagnostic(
        operation,
        severity,
        message,
        Optional.of(new Location(source.document(), tag.start())),
        Optional.of(new SourceRange(tag.start(), tag.openEnd())),
        fixes);
  }

  private static boolean binding(BindingDocument xml, Element e) {
    // Only declarations in the root BindingList are eligible, including its elements wrapper.
    if (!(xml.named(e, "DirectBinding")
        || xml.named(e, "ComputedBinding")
        || xml.named(e, "Repeat"))) return false;
    var parent = e.getParentNode();
    if (parent instanceof Element p && p.getTagName().equals("elements"))
      parent = p.getParentNode();
    return parent instanceof Element list
        && xml.named(list, "BindingList")
        && list.getParentNode() instanceof Element define
        && BindingDocument.FX.equals(define.getNamespaceURI())
        && "define".equals(define.getLocalName())
        && define.getParentNode() == xml.document.getDocumentElement();
  }

  private static boolean children(Element e) {
    for (var n = e.getFirstChild(); n != null; n = n.getNextSibling())
      if (n instanceof Element) return true;
    return false;
  }
}
