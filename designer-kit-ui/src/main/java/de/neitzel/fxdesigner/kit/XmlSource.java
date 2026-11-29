package de.neitzel.fxdesigner.kit;

import de.neitzel.fxdesigner.contracts.EditBatch.Replacement;
import java.io.IOException;
import java.util.*;
import java.util.regex.*;

/** Lexical ranges for an already securely parsed XML document; never serializes untouched XML. */
final class XmlSource {
  /**
   * Attribute for XML source carrying start, end and value start.
   *
   * @param start inclusive UTF-16 source offset
   * @param end exclusive UTF-16 source offset
   * @param valueStart first character in the attribute value
   * @param valueEnd position following the attribute value
   * @param quote delimiter enclosing the XML attribute value
   */
  record Attribute(int start, int end, int valueStart, int valueEnd, char quote) {}

  /**
   * Tag for XML source carrying start, insert and open end.
   *
   * @param start inclusive UTF-16 source offset
   * @param insert source offset for insertion
   * @param openEnd source offset following the opening tag
   * @param closeStart source offset at the start of the closing tag
   * @param end exclusive UTF-16 source offset
   * @param selfClosing whether self closing applies
   * @param attributes declared attributes available for inspection
   */
  record Tag(
      int start,
      int insert,
      int openEnd,
      int closeStart,
      int end,
      boolean selfClosing,
      Map<String, Attribute> attributes) {}

  /** Attribute used by XML source. */
  private static final Pattern ATTRIBUTE =
      Pattern.compile("([^\\s=<>/]+)\\s*=\\s*(['\"])(.*?)\\2", Pattern.DOTALL);
  /** Text to read or replace. */
  final String text;
  /** Tags retained for XML source. */
  final List<Tag> tags = new ArrayList<>();

  /**
   * Initializes XML source with text.
   *
   * @param text text to read or replace
   * @throws IOException if reading or writing the required data fails
   */
  XmlSource(String text) throws IOException {
    this.text = text;
    int i = 0;
    var stack = new ArrayDeque<Integer>();
    while ((i = text.indexOf('<', i)) >= 0) {
      String end =
          text.startsWith("<!--", i)
              ? "-->"
              : text.startsWith("<![CDATA[", i) ? "]]>" : text.startsWith("<?", i) ? "?>" : null;
      if (end != null) {
        int close = text.indexOf(end, i);
        if (close < 0) throw new IOException("Incomplete XML");
        i = close + end.length();
        continue;
      }
      int start = i++, quote = 0;
      while (i < text.length()) {
        char c = text.charAt(i);
        if (quote != 0) {
          if (c == quote) quote = 0;
        } else if (c == '\'' || c == '"') quote = c;
        else if (c == '>') break;
        i++;
      }
      if (i == text.length()) throw new IOException("Incomplete XML tag");
      if (text.charAt(start + 1) != '/') {
        var attrs = new LinkedHashMap<String, Attribute>();
        var matcher = ATTRIBUTE.matcher(text);
        matcher.region(start + 1, i);
        while (matcher.find())
          attrs.put(
              matcher.group(1),
              new Attribute(
                  matcher.start(),
                  matcher.end(),
                  matcher.start(3),
                  matcher.end(3),
                  matcher.group(2).charAt(0)));
        boolean self = text.charAt(i - 1) == '/';
        int index = tags.size();
        tags.add(
            new Tag(
                start, self ? i - 1 : i, i + 1, self ? i - 1 : -1, self ? i + 1 : -1, self, attrs));
        if (!self) stack.push(index);
      } else {
        if (stack.isEmpty()) throw new IOException("Unbalanced XML closing tag");
        int index = stack.pop();
        var tag = tags.get(index);
        tags.set(
            index,
            new Tag(
                tag.start(), tag.insert(), tag.openEnd(), start, i + 1, false, tag.attributes()));
      }
      i++;
    }
    if (!stack.isEmpty()) throw new IOException("Unclosed XML element");
  }

  /**
   * Reads lexical ranges of attributes in an opening tag.
   *
   * @param index zero-based position in the selection
   * @param values values forming the operation's input
   * @return declared attributes available for inspection
   */
  List<Replacement> attributes(int index, Map<String, String> values) {
    var tag = tags.get(index);
    var result = new ArrayList<Replacement>();
    var added = new StringBuilder();
    new TreeMap<>(values)
        .forEach(
            (name, value) -> {
              var attr = tag.attributes().get(name);
              if (attr == null) {
                if (value != null)
                  added
                      .append(' ')
                      .append(name)
                      .append("=\"")
                      .append(escape(value, '"'))
                      .append('"');
              } else if (value == null) result.add(new Replacement(attr.start(), attr.end(), ""));
              else
                result.add(
                    new Replacement(
                        attr.valueStart(), attr.valueEnd(), escape(value, attr.quote())));
            });
    if (!added.isEmpty()) result.add(new Replacement(tag.insert(), tag.insert(), added.toString()));
    return result;
  }

  /**
   * Escapes text for insertion into XML.
   *
   * @param value value supplied to the operation
   * @param quote delimiter enclosing the XML attribute value
   * @return formatted text
   */
  static String escape(String value, char quote) {
    return value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(quote == '"' ? "\"" : "'", quote == '"' ? "&quot;" : "&apos;")
        .replace("\r", "&#13;")
        .replace("\n", "&#10;")
        .replace("\t", "&#9;");
  }

  /**
   * Applies lexical replacements to the original source text.
   *
   * @param edits ordered source replacements for one host undo command
   * @return callback that commits an accepted change
   */
  String apply(List<Replacement> edits) {
    var sorted = new ArrayList<>(edits);
    sorted.sort(Comparator.comparingInt(Replacement::start).reversed());
    var out = new StringBuilder(text);
    for (var edit : sorted) out.replace(edit.start(), edit.end(), edit.text());
    return out.toString();
  }
}
