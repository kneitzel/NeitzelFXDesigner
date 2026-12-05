package de.neitzel.fxdesigner.build;

import java.io.IOException;
import java.util.Properties;

/** Supplies the reactor version shared by both hosts and their worker tools. */
public final class DesignerVersion {
  /** Reactor version recorded when Maven builds the core module. */
  private static final String VERSION = load();

  /** Provides access to build metadata without constructing an instance. */
  private DesignerVersion() {}

  /** @return the effective Maven reactor version, including any development suffix */
  public static String value() {
    return VERSION;
  }

  /** @return the version from the resource filtered by Maven */
  private static String load() {
    try (var input = DesignerVersion.class.getResourceAsStream("designer-version.properties")) {
      if (input == null) throw new IllegalStateException("Designer build version is missing");
      var metadata = new Properties();
      metadata.load(input);
      String version = metadata.getProperty("version", "");
      if (version.isBlank() || version.contains("${")) {
        throw new IllegalStateException("Designer build version was not set by Maven");
      }
      return version;
    } catch (IOException failure) {
      throw new IllegalStateException("Cannot read the Designer build version", failure);
    }
  }
}
