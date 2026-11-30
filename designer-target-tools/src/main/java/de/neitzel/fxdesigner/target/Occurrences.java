package de.neitzel.fxdesigner.target;

import java.util.*;
import javafx.scene.*;

/**
 * Target-only attached declaration keys and snapshot-local identities; CSS IDs remain untouched.
 */
public final class Occurrences {

  /** Creates an instance of {@code Occurrences}. */
  public Occurrences() {}

  /** Key identifier {@code de.neitzel.fxdesigner.declaration}. */
  private static final String KEY = "de.neitzel.fxdesigner.declaration";

  /**
   * Updates the key.
   *
   * @param node node being inspected or manipulated
   * @param value new key value
   */
  public static void setKey(Node node, String value) {
    node.getProperties().put(KEY, value);
  }

  /**
   * Returns lookup key.
   *
   * @param node node being inspected or manipulated
   * @return lookup key
   */
  public static String getKey(Node node) {
    return (String) node.getProperties().get(KEY);
  }

  /** Monotonic sequence used to distinguish requests. */
  private int sequence;
  /** Model declarations selected for compilation or discovery. */
  private final IdentityHashMap<Node, Object> models = new IdentityHashMap<>();
  /** Identities retained for occurrences. */
  private final IdentityHashMap<Node, String> identities = new IdentityHashMap<>();
  /** Nodes participating in the current traversal. */
  private final Map<String, Node> nodes = new LinkedHashMap<>();

  /**
   * Associates target nodes with locating keys for this render snapshot.
   *
   * @param node node being inspected or manipulated
   * @return text produced for occurrences
   */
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

  /**
   * Resolves a captured identity to its target node.
   *
   * @param root root from which the search begins
   * @param key lookup key
   * @return resolved node
   */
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

  /**
   * Reads the occurrence identities associated with the current render.
   *
   * @param root root from which the search begins
   * @return index used to resolve application contexts or examples
   */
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

  /**
   * Drops occurrence identities whose nodes are no longer present.
   *
   * @param all ordered entries
   */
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

  /**
   * Traverses the target scene graph to collect eligible occurrences.
   *
   * @param node node being inspected or manipulated
   * @param all ordered entries
   */
  private static void collect(Node node, List<Node> all) {
    if (all.size() >= 10000) throw new IllegalStateException("Occurrence limit exceeded");
    all.add(node);
    if (node instanceof Parent p) p.getChildrenUnmodifiable().forEach(n -> collect(n, all));
  }
}
