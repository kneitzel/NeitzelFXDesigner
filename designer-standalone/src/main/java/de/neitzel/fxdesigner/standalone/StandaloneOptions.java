package de.neitzel.fxdesigner.standalone;

import de.neitzel.fxdesigner.config.*;
import de.neitzel.fxdesigner.workflow.HostLaunch;
import java.nio.file.*;
import java.util.*;

/** Standalone launch inputs; application runtimes remain explicitly configured. */
public record StandaloneOptions(
    Path legacy, Path configuration, Path settings, String context, Path maven, Path document) {
  public static final String USAGE =
      "Neitzel FX Designer\n"
          + "  --configuration project/neitzel-fx-designer.json --settings runtimes.json\n"
          + "  [--context name] [--maven /path/to/mvnw] [View.fxml]\n"
          + "  --launch host.properties [View.fxml]\n"
          + "  --help | --version\n"
          + "Without View.fxml, select a document in the file chooser. Multiple contexts require"
          + " --context.";

  public static StandaloneOptions parse(List<String> args) {
    if (args.size() == 2 && !args.get(0).startsWith("--"))
      return new StandaloneOptions(
          Path.of(args.get(0)), null, null, null, null, Path.of(args.get(1)));
    var values = new HashMap<String, String>();
    Path document = null;
    for (int i = 0; i < args.size(); i++) {
      String arg = args.get(i);
      if (arg.startsWith("--")) {
        if (!Set.of("--launch", "--configuration", "--settings", "--context", "--maven")
                .contains(arg)
            || i + 1 == args.size()
            || args.get(i + 1).startsWith("--")
            || values.containsKey(arg))
          throw new IllegalArgumentException("Unknown, duplicate or incomplete option: " + arg);
        values.put(arg, args.get(++i));
      } else {
        if (document != null)
          throw new IllegalArgumentException("Specify only one initial FXML document");
        document = Path.of(arg);
      }
    }
    if (values.containsKey("--launch")) {
      if (values.size() != 1)
        throw new IllegalArgumentException("--launch cannot be combined with project options");
    } else if (!values.containsKey("--configuration") || !values.containsKey("--settings"))
      throw new IllegalArgumentException("Supply --configuration and --settings, or --launch");
    return new StandaloneOptions(
        path(values, "--launch"),
        path(values, "--configuration"),
        path(values, "--settings"),
        values.get("--context"),
        path(values, "--maven"),
        document);
  }

  private static Path path(Map<String, String> values, String key) {
    return values.containsKey(key) ? Path.of(values.get(key)).toAbsolutePath().normalize() : null;
  }

  public HostLaunch load() throws Exception {
    if (legacy != null) return HostLaunch.load(legacy);
    var contexts = ConfigurationFiles.load(configuration).contexts();
    String selected = context;
    if (selected == null && contexts.size() == 1) selected = contexts.keySet().iterator().next();
    if (selected == null || !contexts.containsKey(selected))
      throw new IllegalArgumentException(
          "Select --context from: " + String.join(", ", contexts.keySet()));
    Path app =
        Path.of(StandaloneOptions.class.getProtectionDomain().getCodeSource().getLocation().toURI())
            .getParent();
    Path directory = app.resolve("tools");
    List<Path> tools;
    try (var entries = Files.list(directory)) {
      tools = entries.filter(p -> p.toString().endsWith(".jar")).sorted().toList();
    }
    if (tools.size() != 3)
      throw new IllegalArgumentException("Bundled target tools missing: " + directory);
    return new HostLaunch(configuration, selected, maven, tools, LocalSettings.load(settings));
  }
}
