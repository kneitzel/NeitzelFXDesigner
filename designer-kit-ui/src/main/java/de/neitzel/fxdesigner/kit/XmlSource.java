package de.neitzel.fxdesigner.kit;

import de.neitzel.fxdesigner.contracts.EditBatch.Replacement;
import java.io.IOException;
import java.util.*;
import java.util.regex.*;

/** Lexical ranges for an already securely parsed XML document; never serializes untouched XML. */
final class XmlSource {
  record Attribute(int start, int end, int valueStart, int valueEnd, char quote) {}

  record Tag(
      int start,
      int insert,
      int openEnd,
      int closeStart,
      int end,
      boolean selfClosing,
      Map<String, Attribute> attributes) {}

  private static final Pattern ATTRIBUTE =
      Pattern.compile("([^\\s=<>/]+)\\s*=\\s*(['\"])(.*?)\\2", Pattern.DOTALL);
  final String text;
  final List<Tag> tags = new ArrayList<>();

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

  static String escape(String value, char quote) {
    return value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(quote == '"' ? "\"" : "'", quote == '"' ? "&quot;" : "&apos;")
        .replace("\r", "&#13;")
        .replace("\n", "&#10;")
        .replace("\t", "&#9;");
  }

  String apply(List<Replacement> edits) {
    var sorted = new ArrayList<>(edits);
    sorted.sort(Comparator.comparingInt(Replacement::start).reversed());
    var out = new StringBuilder(text);
    for (var edit : sorted) out.replace(edit.start(), edit.end(), edit.text());
    return out.toString();
  }
}
