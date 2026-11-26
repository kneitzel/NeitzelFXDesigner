package fixture.spring.app;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

/** Verifies the artifact isolation in both the fixture application and its preview process. */
final class SpringRuntime {
  private static final Pattern NEITZEL_DI = Pattern.compile("(?:fx-injection|injection|reflections)-.*\\.jar");

  private SpringRuntime() {}

  static void requireNoNeitzelDi(String label) {
    var loader = Thread.currentThread().getContextClassLoader();
    for (String type : List.of("de.neitzel.injection.ApplicationContext", "org.reflections.Reflections")) {
      try {
        Class.forName(type, false, loader);
        throw new IllegalStateException("Unexpected runtime type " + type);
      } catch (ClassNotFoundException expected) {
        // The fixture must be usable without either implementation.
      }
    }
    for (String property : List.of("java.class.path", "jdk.module.path")) {
      String path = System.getProperty(property, "");
      if (path.isEmpty()) continue;
      for (String entry : path.split(Pattern.quote(File.pathSeparator))) {
        if (NEITZEL_DI.matcher(Path.of(entry).getFileName().toString()).matches())
          throw new IllegalStateException("Unexpected DI artifact on " + property + ": " + entry);
      }
    }
    var mode = SpringRuntime.class.getModule().isNamed() ? "module-path" : "classpath";
    System.out.println("SPRING FX ISOLATION " + mode + " " + label);
  }
}
