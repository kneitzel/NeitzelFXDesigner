package de.neitzel.fxdesigner.config;

import com.fasterxml.jackson.core.*;
import com.fasterxml.jackson.databind.*;
import com.networknt.schema.*;
import de.neitzel.fxdesigner.config.DesignerConfiguration.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/**
 * Strict, bounded JSON input, validated against the packaged schemas; never resolves user $refs.
 */
public final class ConfigurationFiles {
  public static final int MAX_BYTES = 1024 * 1024;
  private static final ObjectMapper JSON =
      new ObjectMapper(
              JsonFactory.builder()
                  .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
                  .streamReadConstraints(
                      StreamReadConstraints.builder()
                          .maxNestingDepth(32)
                          .maxStringLength(65536)
                          .build())
                  .build())
          .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

  private ConfigurationFiles() {}

  public static JsonNode read(Path file, String schema) {
    try (var in = Files.newInputStream(file)) {
      byte[] bytes = in.readNBytes(MAX_BYTES + 1);
      if (bytes.length > MAX_BYTES)
        throw new ConfigurationException("CONFIG_SIZE", "Configuration exceeds 1 MiB");
      return validate(bytes, schema);
    } catch (IOException e) {
      throw new ConfigurationException("CONFIG_IO", "Cannot read configuration: " + file);
    }
  }

  public static JsonNode validate(byte[] bytes, String schema) {
    if (bytes.length > MAX_BYTES)
      throw new ConfigurationException("CONFIG_SIZE", "Configuration exceeds 1 MiB");
    if (!Set.of("configuration", "local-settings").contains(schema))
      throw new IllegalArgumentException("Unknown built-in schema");
    try (var resource =
        ConfigurationFiles.class.getResourceAsStream("/schema/" + schema + "-1.0.json")) {
      JsonNode node = JSON.readTree(bytes);
      var validator =
          JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012).getSchema(resource);
      var errors = validator.validate(node);
      if (!errors.isEmpty())
        throw new ConfigurationException(
            "CONFIG_SCHEMA",
            errors.stream()
                .map(ValidationMessage::getMessage)
                .sorted()
                .limit(8)
                .reduce((a, b) -> a + "; " + b)
                .orElse("Invalid configuration"));
      return node;
    } catch (IOException e) {
      throw new ConfigurationException("CONFIG_JSON", "Malformed JSON configuration");
    }
  }

  static List<String> strings(JsonNode node) {
    var result = new ArrayList<String>();
    node.forEach(n -> result.add(n.asText()));
    return List.copyOf(result);
  }

  public static DesignerConfiguration load(Path file) {
    return model(read(file, "configuration"));
  }

  public static DesignerConfiguration loadDraft(byte[] draft) {
    return model(validate(draft, "configuration"));
  }

  private static DesignerConfiguration model(JsonNode root) {
    var contexts = new TreeMap<String, Context>();
    root.get("contexts")
        .fields()
        .forEachRemaining(
            e -> {
              var n = e.getValue();
              var p = n.get("preview");
              var m = n.get("modulePath");
              contexts.put(
                  e.getKey(),
                  new Context(
                      n.get("applicationModule").asText(),
                      strings(n.path("mavenProfiles")),
                      n.get("launchMode").asText(),
                      n.get("buildRuntime").asText(),
                      n.get("targetRuntime").asText(),
                      n.path("buildJava").asInt(21),
                      n.path("targetJava").asInt(21),
                      new HashSet<>(strings(n.path("requiredCapabilities"))),
                      new Preview(
                          p.get("sourceSet").asText(),
                          p.path("module").asText(null),
                          p.get("provider").asText(),
                          p.path("defaultExample").asText(null),
                          strings(p.path("examples")),
                          p.path("requestTimeoutSeconds").asInt(30),
                          p.path("readinessTimeoutSeconds").asInt(20)),
                      m == null
                          ? null
                          : new ModulePath(
                              m.get("entryModule").asText(),
                              strings(m.path("addReads")),
                              strings(m.path("addOpens")))));
            });
    return new DesignerConfiguration("1.0", contexts);
  }
}
