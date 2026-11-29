package de.neitzel.fxdesigner.protocol;

import java.util.*;

/**
 * Non-constructing target metadata; compatibility is computed by the target type system.
 *
 * @param model application model exposed to the view
 * @param path location or property path to resolve
 * @param direction direction in which the binding propagates values
 * @param attributes declared attributes available for inspection
 * @param targets targets in declaration order
 * @param diagnostics problems available for display or navigation
 * @param converters candidate converter types available to the binding
 * @param problems validation problems found during discovery
 * @param controller controller associated with the view
 * @param viewModel view model supplying observable attributes and commands
 * @param computed computed in declaration order
 * @param collections collections in declaration order
 * @param components application components selected for the view
 * @param panes panes in declaration order
 * @param tableCollections table collections in declaration order
 * @param tableRows table rows in declaration order
 * @param tableColumns table columns in declaration order
 * @param commandPaths command paths in declaration order
 * @param commandTargets command targets in declaration order
 * @param actionEventHandlers controller methods eligible to handle actions in the target view
 */
public record BindingMetadata(
    String model,
    String path,
    String direction,
    List<Attribute> attributes,
    List<Target> targets,
    List<String> diagnostics,
    List<Converter> converters,
    List<Problem> problems,
    String controller,
    String viewModel,
    List<Computed> computed,
    List<RepeatOption> collections,
    List<RepeatOption> components,
    List<RepeatOption> panes,
    List<RepeatOption> tableCollections,
    List<RepeatOption> tableRows,
    List<RepeatOption> tableColumns,
    List<String> commandPaths,
    List<String> commandTargets,
    Optional<List<String>> actionEventHandlers) {
  /**
   * Creates binding metadata from model, path and direction.
   *
   * @param model application model exposed to the view
   * @param path location or property path to resolve
   * @param direction direction in which the binding propagates values
   * @param attributes declared attributes available for inspection
   * @param targets targets in declaration order
   * @param diagnostics problems available for display or navigation
   * @param converters candidate converter types available to the binding
   * @param problems validation problems found during discovery
   * @param controller controller associated with the view
   * @param viewModel view model supplying observable attributes and commands
   * @param computed computed in declaration order
   * @param collections collections in declaration order
   * @param components application components selected for the view
   * @param panes panes in declaration order
   * @param tableCollections table collections in declaration order
   * @param tableRows table rows in declaration order
   * @param tableColumns table columns in declaration order
   * @param commandPaths command paths in declaration order
   * @param commandTargets command targets in declaration order
   */
  public BindingMetadata(
      String model,
      String path,
      String direction,
      List<Attribute> attributes,
      List<Target> targets,
      List<String> diagnostics,
      List<Converter> converters,
      List<Problem> problems,
      String controller,
      String viewModel,
      List<Computed> computed,
      List<RepeatOption> collections,
      List<RepeatOption> components,
      List<RepeatOption> panes,
      List<RepeatOption> tableCollections,
      List<RepeatOption> tableRows,
      List<RepeatOption> tableColumns,
      List<String> commandPaths,
      List<String> commandTargets) {
    this(
        model,
        path,
        direction,
        attributes,
        targets,
        diagnostics,
        converters,
        problems,
        controller,
        viewModel,
        computed,
        collections,
        components,
        panes,
        tableCollections,
        tableRows,
        tableColumns,
        commandPaths,
        commandTargets,
        Optional.empty());
  }

  /**
   * Creates binding metadata from model, path and direction.
   *
   * @param model application model exposed to the view
   * @param path location or property path to resolve
   * @param direction direction in which the binding propagates values
   * @param attributes declared attributes available for inspection
   * @param targets targets in declaration order
   * @param diagnostics problems available for display or navigation
   * @param converters candidate converter types available to the binding
   * @param problems validation problems found during discovery
   * @param controller controller associated with the view
   * @param viewModel view model supplying observable attributes and commands
   * @param computed computed in declaration order
   * @param collections collections in declaration order
   * @param components application components selected for the view
   * @param panes panes in declaration order
   * @param tableCollections table collections in declaration order
   * @param tableRows table rows in declaration order
   * @param tableColumns table columns in declaration order
   */
  public BindingMetadata(
      String model,
      String path,
      String direction,
      List<Attribute> attributes,
      List<Target> targets,
      List<String> diagnostics,
      List<Converter> converters,
      List<Problem> problems,
      String controller,
      String viewModel,
      List<Computed> computed,
      List<RepeatOption> collections,
      List<RepeatOption> components,
      List<RepeatOption> panes,
      List<RepeatOption> tableCollections,
      List<RepeatOption> tableRows,
      List<RepeatOption> tableColumns) {
    this(
        model,
        path,
        direction,
        attributes,
        targets,
        diagnostics,
        converters,
        problems,
        controller,
        viewModel,
        computed,
        collections,
        components,
        panes,
        tableCollections,
        tableRows,
        tableColumns,
        List.of(),
        List.of());
  }

  /**
   * Creates binding metadata from model, path and direction.
   *
   * @param model application model exposed to the view
   * @param path location or property path to resolve
   * @param direction direction in which the binding propagates values
   * @param attributes declared attributes available for inspection
   * @param targets targets in declaration order
   * @param diagnostics problems available for display or navigation
   * @param converters candidate converter types available to the binding
   * @param problems validation problems found during discovery
   * @param controller controller associated with the view
   * @param viewModel view model supplying observable attributes and commands
   * @param computed computed in declaration order
   * @param collections collections in declaration order
   * @param components application components selected for the view
   * @param panes panes in declaration order
   */
  public BindingMetadata(
      String model,
      String path,
      String direction,
      List<Attribute> attributes,
      List<Target> targets,
      List<String> diagnostics,
      List<Converter> converters,
      List<Problem> problems,
      String controller,
      String viewModel,
      List<Computed> computed,
      List<RepeatOption> collections,
      List<RepeatOption> components,
      List<RepeatOption> panes) {
    this(
        model,
        path,
        direction,
        attributes,
        targets,
        diagnostics,
        converters,
        problems,
        controller,
        viewModel,
        computed,
        collections,
        components,
        panes,
        List.of(),
        List.of(),
        List.of());
  }

  /**
   * Repeat option for binding metadata carrying name, type and status.
   *
   * @param name name used for lookup or display
   * @param type declared type or category
   * @param status current outcome or availability classification
   * @param reason human-readable explanation of the outcome
   */
  public record RepeatOption(String name, String type, String status, String reason) {
    /**
     * Formats this entry for display by the host.
     *
     * @return formatted text
     */
    public String toString() {
      return name + " : " + type + " — " + status + " (" + reason + ")";
    }
  }

  /**
   * Creates binding metadata from model, path and direction.
   *
   * @param model application model exposed to the view
   * @param path location or property path to resolve
   * @param direction direction in which the binding propagates values
   * @param attributes declared attributes available for inspection
   * @param targets targets in declaration order
   * @param diagnostics problems available for display or navigation
   * @param converters candidate converter types available to the binding
   * @param problems validation problems found during discovery
   * @param controller controller associated with the view
   * @param viewModel view model supplying observable attributes and commands
   * @param computed computed in declaration order
   */
  public BindingMetadata(
      String model,
      String path,
      String direction,
      List<Attribute> attributes,
      List<Target> targets,
      List<String> diagnostics,
      List<Converter> converters,
      List<Problem> problems,
      String controller,
      String viewModel,
      List<Computed> computed) {
    this(
        model,
        path,
        direction,
        attributes,
        targets,
        diagnostics,
        converters,
        problems,
        controller,
        viewModel,
        computed,
        List.of(),
        List.of(),
        List.of());
  }

  /**
   * Computed for binding metadata carrying method, return type and status.
   *
   * @param method method referenced by the declaration
   * @param returnType type produced by the selected method
   * @param status current outcome or availability classification
   * @param reason human-readable explanation of the outcome
   */
  public record Computed(String method, String returnType, String status, String reason) {
    /**
     * Formats this entry for display by the host.
     *
     * @return formatted text
     */
    public String toString() {
      return method + " : " + returnType + " — " + status + " (" + reason + ")";
    }
  }

  /**
   * Creates binding metadata from model, path and direction.
   *
   * @param model application model exposed to the view
   * @param path location or property path to resolve
   * @param direction direction in which the binding propagates values
   * @param attributes declared attributes available for inspection
   * @param targets targets in declaration order
   * @param diagnostics problems available for display or navigation
   * @param converters candidate converter types available to the binding
   * @param problems validation problems found during discovery
   */
  public BindingMetadata(
      String model,
      String path,
      String direction,
      List<Attribute> attributes,
      List<Target> targets,
      List<String> diagnostics,
      List<Converter> converters,
      List<Problem> problems) {
    this(
        model,
        path,
        direction,
        attributes,
        targets,
        diagnostics,
        converters,
        problems,
        "",
        "",
        List.of());
  }

  /**
   * Converter for binding metadata carrying name, status and reason.
   *
   * @param name name used for lookup or display
   * @param status current outcome or availability classification
   * @param reason human-readable explanation of the outcome
   */
  public record Converter(String name, String status, String reason) {
    /**
     * Formats this entry for display by the host.
     *
     * @return formatted text
     */
    public String toString() {
      return name + " — " + status + ": " + reason;
    }
  }

  /**
   * Problem for binding metadata carrying control, property and severity.
   *
   * @param control control referenced by the declaration
   * @param property property addressed on the selected object
   * @param severity diagnostic importance shown by the host
   * @param message message delivered to the caller
   */
  public record Problem(String control, String property, String severity, String message) {}

  /**
   * Creates binding metadata from model, path and direction.
   *
   * @param model application model exposed to the view
   * @param path location or property path to resolve
   * @param direction direction in which the binding propagates values
   * @param attributes declared attributes available for inspection
   * @param targets targets in declaration order
   * @param diagnostics problems available for display or navigation
   */
  public BindingMetadata(
      String model,
      String path,
      String direction,
      List<Attribute> attributes,
      List<Target> targets,
      List<String> diagnostics) {
    this(model, path, direction, attributes, targets, diagnostics, List.of(), List.of());
  }

  /**
   * Attribute for binding metadata carrying path, type and kind.
   *
   * @param path location or property path to resolve
   * @param type declared type or category
   * @param kind category used to interpret the remaining data
   * @param elementType declared type of collection elements
   */
  public record Attribute(String path, String type, String kind, String elementType) {
    /**
     * Formats this entry for display by the host.
     *
     * @return formatted text
     */
    public String toString() {
      return path + " : " + type + " (" + kind + ")";
    }
  }

  /**
   * Target for binding metadata carrying control, property and type.
   *
   * @param control control referenced by the declaration
   * @param property property addressed on the selected object
   * @param type declared type or category
   * @param status current outcome or availability classification
   * @param reason human-readable explanation of the outcome
   */
  public record Target(
      String control, String property, String type, String status, String reason) {}

  /**
   * Creates binding metadata from model, path and direction.
   *
   * @param model application model exposed to the view
   * @param path location or property path to resolve
   * @param direction direction in which the binding propagates values
   * @param attributes declared attributes available for inspection
   * @param targets targets in declaration order
   * @param diagnostics problems available for display or navigation
   * @param converters candidate converter types available to the binding
   * @param problems validation problems found during discovery
   * @param controller controller associated with the view
   * @param viewModel view model supplying observable attributes and commands
   * @param computed computed in declaration order
   * @param collections collections in declaration order
   * @param components application components selected for the view
   * @param panes panes in declaration order
   * @param tableCollections table collections in declaration order
   * @param tableRows table rows in declaration order
   * @param tableColumns table columns in declaration order
   * @param commandPaths command paths in declaration order
   * @param commandTargets command targets in declaration order
   * @param actionEventHandlers controller methods eligible to handle actions in the target view
   */
  public BindingMetadata {
    attributes = List.copyOf(attributes);
    targets = List.copyOf(targets);
    diagnostics = List.copyOf(diagnostics);
    converters = List.copyOf(converters);
    problems = List.copyOf(problems);
    computed = List.copyOf(computed);
    collections = List.copyOf(collections);
    components = List.copyOf(components);
    panes = List.copyOf(panes);
    tableCollections = List.copyOf(tableCollections);
    tableRows = List.copyOf(tableRows);
    tableColumns = List.copyOf(tableColumns);
    commandPaths = List.copyOf(commandPaths);
    commandTargets = List.copyOf(commandTargets);
    actionEventHandlers = actionEventHandlers.map(List::copyOf);
    if (!Set.of("view", "model", "both").contains(direction))
      throw new IllegalArgumentException("Invalid direction");
  }

  /**
   * Flattens the discovery result into named fields for a worker response.
   *
   * @return entries indexed for binding metadata lookup
   */
  public Map<String, String> encode() {
    var m = new TreeMap<String, String>();
    m.put("format", "5");
    actionEventHandlers.ifPresent(names -> encodeStrings(m, "actionEvents", names));
    encodeStrings(m, "commands", commandPaths);
    encodeStrings(m, "commandTargets", commandTargets);
    encodeOptions(m, "rc", collections);
    encodeOptions(m, "rt", components);
    encodeOptions(m, "rp", panes);
    encodeOptions(m, "tc", tableCollections);
    encodeOptions(m, "tr", tableRows);
    encodeOptions(m, "ta", tableColumns);
    m.put("controller", controller);
    m.put("viewModel", viewModel);
    m.put("computed", "" + computed.size());
    m.put("converters", "" + converters.size());
    m.put("problems", "" + problems.size());
    m.put("model", model);
    m.put("path", path);
    m.put("direction", direction);
    m.put("attributes", "" + attributes.size());
    m.put("targets", "" + targets.size());
    m.put("diagnostics", "" + diagnostics.size());
    for (int i = 0; i < attributes.size(); i++) {
      var a = attributes.get(i);
      String p = "a." + i + ".";
      m.put(p + "path", a.path);
      m.put(p + "type", a.type);
      m.put(p + "kind", a.kind);
      m.put(p + "element", a.elementType);
    }
    for (int i = 0; i < targets.size(); i++) {
      var t = targets.get(i);
      String p = "t." + i + ".";
      m.put(p + "control", t.control);
      m.put(p + "property", t.property);
      m.put(p + "type", t.type);
      m.put(p + "status", t.status);
      m.put(p + "reason", t.reason);
    }
    for (int i = 0; i < diagnostics.size(); i++) m.put("d." + i, diagnostics.get(i));
    for (int i = 0; i < converters.size(); i++) {
      var c = converters.get(i);
      String p = "c." + i + ".";
      m.put(p + "name", c.name());
      m.put(p + "status", c.status());
      m.put(p + "reason", c.reason());
    }
    for (int i = 0; i < problems.size(); i++) {
      var v = problems.get(i);
      String p = "v." + i + ".";
      m.put(p + "control", v.control());
      m.put(p + "property", v.property());
      m.put(p + "severity", v.severity());
      m.put(p + "message", v.message());
    }
    for (int i = 0; i < computed.size(); i++) {
      var c = computed.get(i);
      String p = "m." + i + ".";
      m.put(p + "method", c.method());
      m.put(p + "type", c.returnType());
      m.put(p + "status", c.status());
      m.put(p + "reason", c.reason());
    }
    return m;
  }

  /**
   * Writes an indexed string list and its count to the metadata fields.
   *
   * @param fields field declarations included in the current operation
   * @param key field name in the wire metadata
   * @param values values forming the operation's input
   */
  private static void encodeStrings(Map<String, String> fields, String key, List<String> values) {
    fields.put(key, Integer.toString(values.size()));
    for (int i = 0; i < values.size(); i++) fields.put(key + "." + i, values.get(i));
  }

  /**
   * Reads exactly the number of indexed string entries declared in the metadata.
   *
   * @param fields field declarations included in the current operation
   * @param key field name in the wire metadata
   * @return exactly the number of indexed string entries declared in the metadata
   */
  private static List<String> decodeStrings(Map<String, String> fields, String key) {
    return java.util.stream.IntStream.range(0, count(fields, key))
        .mapToObj(i -> field(fields, key + "." + i))
        .toList();
  }

  /**
   * Writes repeat choices and their compatibility evidence under an indexed prefix.
   *
   * @param m named metadata fields in wire order
   * @param prefix prefix used when constructing or resolving names
   * @param values values forming the operation's input
   */
  private static void encodeOptions(
      Map<String, String> m, String prefix, List<RepeatOption> values) {
    m.put(prefix, "" + values.size());
    for (int i = 0; i < values.size(); i++) {
      var v = values.get(i);
      String p = prefix + "." + i + ".";
      m.put(p + "name", v.name());
      m.put(p + "type", v.type());
      m.put(p + "status", v.status());
      m.put(p + "reason", v.reason());
    }
  }

  /**
   * Reconstructs the repeat choices below the selected field prefix.
   *
   * @param m named metadata fields in wire order
   * @param prefix prefix used when constructing or resolving names
   * @return the repeat choices below the selected field prefix
   */
  private static List<RepeatOption> decodeOptions(Map<String, String> m, String prefix) {
    var result = new ArrayList<RepeatOption>();
    for (int i = 0; i < count(m, prefix); i++) {
      String p = prefix + "." + i + ".";
      result.add(
          new RepeatOption(
              field(m, p + "name"),
              field(m, p + "type"),
              field(m, p + "status"),
              field(m, p + "reason")));
    }
    return result;
  }

  /**
   * Reads a mandatory metadata field and rejects an absent key.
   *
   * @param m named metadata fields in wire order
   * @param key field name in the wire metadata
   * @return field selected for the current inspection
   */
  private static String field(Map<String, String> m, String key) {
    return Objects.requireNonNull(m.get(key), "Missing " + key);
  }

  /**
   * Parses an indexed collection size and rejects counts outside the protocol bound.
   *
   * @param m named metadata fields in wire order
   * @param key field name in the wire metadata
   * @return number of entries to process
   */
  private static int count(Map<String, String> m, String key) {
    int n = Integer.parseInt(field(m, key));
    if (n < 0 || n > 2048) throw new IllegalArgumentException("Invalid metadata count");
    return n;
  }

  /**
   * Reconstructs binding candidates and validation problems from the worker's named fields.
   *
   * @param m named metadata fields in wire order
   * @return decoded binding metadata
   */
  public static BindingMetadata decode(Map<String, String> m) {
    boolean commands = m.containsKey("commands");
    if (!"5".equals(field(m, "format")))
      throw new IllegalArgumentException("Unsupported binding metadata");
    var a = new ArrayList<Attribute>();
    var t = new ArrayList<Target>();
    var d = new ArrayList<String>();
    for (int i = 0; i < count(m, "attributes"); i++) {
      String p = "a." + i + ".";
      a.add(
          new Attribute(
              field(m, p + "path"),
              field(m, p + "type"),
              field(m, p + "kind"),
              field(m, p + "element")));
    }
    for (int i = 0; i < count(m, "targets"); i++) {
      String p = "t." + i + ".";
      t.add(
          new Target(
              field(m, p + "control"),
              field(m, p + "property"),
              field(m, p + "type"),
              field(m, p + "status"),
              field(m, p + "reason")));
    }
    for (int i = 0; i < count(m, "diagnostics"); i++) d.add(field(m, "d." + i));
    var c = new ArrayList<Converter>();
    var v = new ArrayList<Problem>();
    for (int i = 0; i < count(m, "converters"); i++) {
      String p = "c." + i + ".";
      c.add(new Converter(field(m, p + "name"), field(m, p + "status"), field(m, p + "reason")));
    }
    for (int i = 0; i < count(m, "problems"); i++) {
      String p = "v." + i + ".";
      v.add(
          new Problem(
              field(m, p + "control"),
              field(m, p + "property"),
              field(m, p + "severity"),
              field(m, p + "message")));
    }
    var methods = new ArrayList<Computed>();
    for (int i = 0; i < count(m, "computed"); i++) {
      String p = "m." + i + ".";
      methods.add(
          new Computed(
              field(m, p + "method"),
              field(m, p + "type"),
              field(m, p + "status"),
              field(m, p + "reason")));
    }
    return new BindingMetadata(
        field(m, "model"),
        field(m, "path"),
        field(m, "direction"),
        a,
        t,
        d,
        c,
        v,
        field(m, "controller"),
        field(m, "viewModel"),
        methods,
        decodeOptions(m, "rc"),
        decodeOptions(m, "rt"),
        decodeOptions(m, "rp"),
        decodeOptions(m, "tc"),
        decodeOptions(m, "tr"),
        decodeOptions(m, "ta"),
        commands ? decodeStrings(m, "commands") : List.of(),
        commands ? decodeStrings(m, "commandTargets") : List.of(),
        m.containsKey("actionEvents")
            ? Optional.of(decodeStrings(m, "actionEvents"))
            : Optional.empty());
  }
}
