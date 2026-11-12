package de.neitzel.fxdesigner.target;

import java.util.*;
import javafx.scene.*;

/**
 * Target-only attached declaration keys and snapshot-local identities; CSS IDs remain untouched.
 */
public final class Occurrences {
  private static final String KEY = "de.neitzel.fxdesigner.declaration";

  public static void setKey(Node node, String value) {
    node.getProperties().put(KEY, value);
  }

  public static String getKey(Node node) {
    return (String) node.getProperties().get(KEY);
  }

  private int sequence;
  private final IdentityHashMap<Node, Object> models = new IdentityHashMap<>();
  private final IdentityHashMap<Node, String> identities = new IdentityHashMap<>();
  private final Map<String, Node> nodes = new LinkedHashMap<>();

  public String identify(Node node) {
    Object model = null;
    try {
      model = node.getClass().getMethod("getModel").invoke(node);
    } catch (NoSuchMethodException ignored) {
    } catch (ReflectiveOperationException failure) {
      throw new IllegalStateException("Cannot identify Component Model", failure);
    }
    if (models.containsKey(node) && models.get(node) != model) {
      nodes.remove(identities.remove(node));
    }
    models.put(node, model);
    return identities.computeIfAbsent(
        node,
        n -> {
          String id = "occurrence-" + (sequence++);
          nodes.put(id, n);
          return id;
        });
  }

  public Node resolve(Parent root, String key) {
    var all = new ArrayList<Node>();
    collect(root, all);
    prune(all);
    all.forEach(this::identify);
    if (key.isEmpty()) return root;
    Node occurrence = nodes.get(key);
    if (occurrence != null && all.contains(occurrence)) return occurrence;
    var matches = all.stream().filter(n -> key.equals(getKey(n))).toList();
    // Compatibility for callers without an instrumented overlay. Ambiguous IDs fail explicitly.
    if (matches.isEmpty()) matches = all.stream().filter(n -> key.equals(n.getId())).toList();
    if (matches.size() != 1)
      throw new IllegalArgumentException("No unique rendered occurrence: " + key);
    return matches.getFirst();
  }

  public Map<String, String> catalog(Parent root) {
    var all = new ArrayList<Node>();
    collect(root, all);
    prune(all);
    var data = new LinkedHashMap<String, String>();
    int i = 0;
    for (Node node : all) {
      if (node != root && node.getClass().getName().startsWith("javafx.")) continue;
      String p = "occurrence." + (i++) + ".";
      data.put(p + "id", identify(node));
      data.put(p + "parent", node.getParent() == null ? "" : identify(node.getParent()));
      data.put(p + "type", node.getClass().getName());
      data.put(p + "key", Objects.toString(getKey(node), ""));
      var resource = node.getClass().getResource(node.getClass().getSimpleName() + ".fxml");
      data.put(p + "resource", resource == null ? "" : resource.toString());
    }
    data.put("count", "" + i);
    return data;
  }

  private void prune(List<Node> all) {
    var live = Collections.newSetFromMap(new IdentityHashMap<Node, Boolean>());
    live.addAll(all);
    identities
        .keySet()
        .removeIf(
            n -> {
              if (live.contains(n)) return false;
              nodes.remove(identities.get(n));
              models.remove(n);
              return true;
            });
  }

  private static void collect(Node node, List<Node> all) {
    if (all.size() >= 10000) throw new IllegalStateException("Occurrence limit exceeded");
    all.add(node);
    if (node instanceof Parent p) p.getChildrenUnmodifiable().forEach(n -> collect(n, all));
  }
}
