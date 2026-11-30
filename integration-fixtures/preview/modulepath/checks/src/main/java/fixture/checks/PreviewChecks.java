package fixture.checks;

import de.neitzel.fxdesigner.preview.*;
import de.neitzel.fxdesigner.target.*;
import fixture.components.*;
import fixture.model.*;
import fixture.preview.Examples;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.*;

/** Exercises preview in the running integration scenario. */
public final class PreviewChecks {

  /** Creates an instance of {@code PreviewChecks}. */
  public PreviewChecks() {}

  /** Count or collection of completed verification steps. */
  static int checks;

  /**
   * Fails the check when its condition is false.
   *
   * @param b flag used by check
   * @param message message delivered to the caller
   */
  static void check(boolean b, String message) {
    if (!b) throw new AssertionError(message);
    checks++;
  }

  /**
   * Runs the supplied operation on the JavaFX application thread.
   *
   * @param <T> type of value produced or consumed
   * @param action operation to execute on the required thread
   * @return value produced by the supplied operation
   * @throws Exception if the fixture cannot be prepared or executed
   */
  static <T> T fx(Callable<T> action) throws Exception {
    var result = new CompletableFuture<T>();
    Platform.runLater(
        () -> {
          try {
            result.complete(action.call());
          } catch (Throwable e) {
            result.completeExceptionally(e);
          }
        });
    return result.get(10, TimeUnit.SECONDS);
  }

  /**
   * Verifies or reports a failure of the target preview fixture.
   *
   * @param error cause or diagnostic describing the failure
   * @return failure reported by the operation
   */
  static PreviewFailure failure(Throwable error) {
    for (Throwable t = error; t != null; t = t.getCause())
      if (t instanceof PreviewFailure f) return f;
    throw new AssertionError("No structured preview diagnostic", error);
  }

  /**
   * Runs the preview checks integration scenario.
   *
   * @param args arguments passed by the launcher
   * @throws Exception if the fixture cannot be prepared or executed
   */
  public static void main(String[] args) throws Exception {
    String mode = args[0];
    if (mode.equals("generated")) {
      GeneratedViewModelChecks.run();
      return;
    }
    if (mode.equals("viewmodels")) {
      ViewModelRuntimeChecks.run();
      return;
    }
    if (mode.equals("unstable")
        || mode.equals("full")
        || mode.equals("full-empty")
        || mode.equals("card")
        || mode.equals("command-card")) {
      StageChecks.run(mode);
      return;
    }
    ClassLoader loader = PreviewChecks.class.getClassLoader();
    var descriptors = ExampleCatalog.discover(loader);
    check(descriptors.size() == 15, "Descriptor discovery");
    check(
        System.getProperty("fixture.provider.initialized") == null,
        "Discovery initialized provider");
    check(System.getProperty("fixture.models") == null, "Discovery constructed Model");
    check(System.getProperty("fixture.controllers") == null, "Discovery constructed Controller");
    if (mode.equals("discovery")) {
      System.out.println("PASS discovery " + checks);
      return;
    }
    if (mode.equals("bindings")) {
      String xml;
      try (var in = loader.getResourceAsStream("fixture/components/Person.fxml")) {
        xml = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
      }
      var metadata = BindingDiscovery.inspect(xml, "home", "both", loader);
      check(
          metadata.diagnostics().contains("Generated Model metadata 1.0: fixture.model.Person"),
          "Generated Person metadata not used: " + metadata.diagnostics());
      check(
          metadata.diagnostics().contains("Generated Model metadata 1.0: fixture.model.Address"),
          "Generated nested metadata not used");
      check(
          metadata.problems().stream().noneMatch(p -> p.message().contains("metadata rejected")),
          "Generated metadata rejected");
      check(
          metadata.attributes().stream().anyMatch(a -> a.path().equals("home.street")),
          "Nested metadata");
      check(
          metadata.attributes().stream()
              .anyMatch(
                  a ->
                      a.path().equals("visits") && a.elementType().equals("fixture.model.Address")),
          "Collection element metadata");
      check(
          metadata.targets().stream()
              .anyMatch(
                  t ->
                      t.control().equals("card")
                          && t.property().equals("model")
                          && t.status().equals("COMPATIBLE")),
          "Component Model target metadata");
      check(
          System.getProperty("fixture.person.initialized") == null, "Discovery initialized Person");
      check(System.getProperty("fixture.models") == null, "Discovery constructed Model");
      check(System.getProperty("fixture.controllers") == null, "Discovery constructed Controller");
      check(
          System.getProperty("fixture.provider.initialized") == null,
          "Discovery initialized provider");
      try (var in = loader.getResourceAsStream("fixture/components/Full.fxml")) {
        String full = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        var details = BindingDiscovery.inspect(full, "rank", "both", "rankInput", "text", loader);
        check(
            details.problems().stream().allMatch(p -> p.severity().equals("INFO")),
            "Valid converter binding rejected: " + details.problems());
        for (var expected :
            java.util.Map.of(
                    "RankConverter",
                    "COMPATIBLE",
                    "LegacyRankConverter",
                    "UNVERIFIED",
                    "BrokenReverseConverter",
                    "ERROR",
                    "ForwardRankConverter",
                    "INCOMPATIBLE")
                .entrySet())
          check(
              details.converters().stream()
                  .anyMatch(
                      c ->
                          c.name().equals("fixture.components." + expected.getKey())
                              && c.status().equals(expected.getValue())),
              "Converter status: " + expected);
        var invalid =
            BindingDiscovery.inspect(
                full.replace(
                    "converter=\"fixture.components.RankConverter\"",
                    "converter=\"fixture.components.BrokenReverseConverter\""),
                "rank",
                "both",
                loader);
        check(
            invalid.problems().stream().anyMatch(v -> v.severity().equals("ERROR")),
            "Invalid reverse metadata accepted");
        check(
            System.getProperty("fixture.converter.initialized") == null,
            "Discovery initialized Converter");
      }
      check(
          metadata.viewModel().equals("fixture.components.PersonViewModel"),
          "Explicit custom ViewModel");
      check(
          metadata.attributes().stream().anyMatch(a -> a.path().equals("badge")),
          "Custom property absent");
      check(
          metadata.computed().stream().anyMatch(m -> m.method().equals("#greeting")),
          "Computed method absent");
      for (String resource : java.util.List.of("Replacement", "BadgeCard")) {
        String path = "fixture/components/" + resource + ".fxml";
        try (var in = loader.getResourceAsStream(path)) {
          var result =
              BindingDiscovery.inspect(
                  new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8),
                  "badge",
                  "view",
                  "badge",
                  "text",
                  path,
                  loader);
          check(result.problems().isEmpty(), "Custom resource rejected: " + result.problems());
          check(
              result
                  .controller()
                  .equals(
                      "fixture.components."
                          + (resource.equals("BadgeCard") ? "BadgeCard" : "ReplacementController")),
              "Wrong resource Controller");
          check(
              result.attributes().stream().anyMatch(a -> a.path().equals("badge")),
              "Missing custom resource property");
          if (resource.equals("Replacement"))
            check(
                result.attributes().stream().noneMatch(a -> a.path().equals("name")),
                "Replacement inherited Model");
        }
      }
      for (String key :
          java.util.List.of(
              "fixture.viewmodel.initialized",
              "fixture.controller.initialized",
              "fixture.replacement.initialized",
              "fixture.badgecard.initialized"))
        check(System.getProperty(key) == null, "Discovery initialized " + key);
      try (var in = loader.getResourceAsStream("fixture/components/Full.fxml")) {
        String full = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        var repeat = BindingDiscovery.inspect(full, "visits", "view", loader);
        check(
            repeat.collections().stream()
                .anyMatch(c -> c.name().equals("visits") && c.status().equals("COMPATIBLE")),
            "Repeat collection absent");
        check(
            repeat.components().stream()
                .anyMatch(
                    c ->
                        c.name().equals("fixture.components.AddressForm")
                            && c.status().equals("COMPATIBLE")),
            "Repeat Component absent");
        check(
            repeat.components().stream()
                .anyMatch(
                    c ->
                        c.name().equals("fixture.components.WrongRepeatCard")
                            && c.status().equals("INCOMPATIBLE")),
            "Wrong Repeat Model accepted");
        check(
            repeat.panes().stream()
                .anyMatch(c -> c.name().equals("visits") && c.status().equals("COMPATIBLE")),
            "Repeat pane absent");
        check(
            repeat.problems().stream().allMatch(p -> p.severity().equals("INFO")),
            "Valid Repeat/Table rejected: " + repeat.problems());
        check(
            repeat.tableCollections().stream()
                .anyMatch(c -> c.name().equals("visits") && c.status().equals("COMPATIBLE")),
            "Table collection absent");
        check(
            repeat.tableRows().stream()
                .anyMatch(
                    c ->
                        c.name().equals("fixture.components.VisitRow")
                            && c.status().equals("COMPATIBLE")),
            "Table Row absent");
        check(
            repeat.tableColumns().stream()
                .anyMatch(c -> c.name().equals("street") && c.status().equals("COMPATIBLE")),
            "Table Attribute absent");
        check(
            repeat.problems().stream()
                .anyMatch(p -> p.property().equals("alignment") && p.severity().equals("INFO")),
            "Row alignment not discovered");
        var wrongColumn =
            BindingDiscovery.inspect(
                full.replace("attribute=\"street\"", "attribute=\"missing\""),
                "visits",
                "view",
                loader);
        check(
            wrongColumn.problems().stream()
                .anyMatch(p -> p.property().equals("columns") && p.severity().equals("ERROR")),
            "Missing Column Attribute accepted");
        check(
            wrongColumn.problems().stream()
                .anyMatch(
                    p -> p.property().equals("alignment") && p.message().contains("mismatch")),
            "Column/Row mismatch not found");
        var wrongRow =
            BindingDiscovery.inspect(
                full.replace(
                    "row=\"fixture.components.VisitRow\"",
                    "row=\"fixture.components.WrongRepeatCard\""),
                "visits",
                "view",
                loader);
        check(
            wrongRow.problems().stream()
                .anyMatch(p -> p.property().equals("row") && p.severity().equals("ERROR")),
            "Wrong Row Model accepted");
        var bad =
            BindingDiscovery.inspect(
                full.replace(
                    "component=\"fixture.components.AddressForm\"",
                    "component=\"fixture.components.WrongRepeatCard\""),
                "visits",
                "view",
                loader);
        check(
            bad.problems().stream()
                .anyMatch(
                    p -> p.severity().equals("ERROR") && p.message().contains("incompatible")),
            "Repeat mismatch not diagnosed");
        check(
            System.getProperty("fixture.repeat.initialized") == null,
            "Component discovery initialized class");
      }
      System.out.println("PASS bindings " + checks);
      return;
    }
    var started = new CountDownLatch(1);
    Platform.startup(
        () -> {
          Platform.setImplicitExit(false);
          started.countDown();
        });
    check(started.await(10, TimeUnit.SECONDS), "FX startup");
    TargetPreview preview = null;
    try {
      String id = mode.startsWith("missing-") ? "standard" : mode;
      var descriptor =
          descriptors.stream().filter(d -> d.id().equals(id)).findFirst().orElseThrow();
      preview =
          TargetPreview.open(
              descriptor, loader, Duration.ofMillis(mode.equals("timeout") ? 2000 : 10000));
      if (mode.equals("async") || mode.equals("cancel")) {
        for (int i = 0; i < 100 && Examples.pending == null; i++) Thread.sleep(20);
        check(Examples.pending != null, "Provider readiness created");
        check(!preview.ready().toCompletableFuture().isDone(), "Premature readiness");
        if (mode.equals("async")) Examples.pending.complete(null);
        else preview.cancel();
      }
      if (java.util.Set.of(
              "timeout",
              "cancel",
              "readiness-failure",
              "wrong-model",
              "invalid-attribute",
              "factory-failure",
              "missing-components",
              "missing-model")
          .contains(mode)) {
        try {
          preview.ready().toCompletableFuture().get(15, TimeUnit.SECONDS);
          throw new AssertionError("Failure accepted: " + mode);
        } catch (ExecutionException error) {
          var f = failure(error);
          var expected =
              switch (mode) {
                case "timeout" -> PreviewFailure.Code.TIMEOUT;
                case "cancel" -> PreviewFailure.Code.CANCELLED;
                case "readiness-failure" -> PreviewFailure.Code.READINESS;
                case "wrong-model" -> PreviewFailure.Code.MODEL_TYPE;
                case "missing-components", "missing-model" -> PreviewFailure.Code.MODULE_ACCESS;
                default -> PreviewFailure.Code.LOAD;
              };
          check(f.code() == expected, "Wrong diagnostic: " + f.code() + " expected " + expected);
        }
        preview.cleanup().toCompletableFuture().get(5, TimeUnit.SECONDS);
        if (!mode.equals("missing-components")) {
          check(Examples.service.closes == 1, "Failure did not clean services once");
          if (!mode.equals("factory-failure"))
            check(Examples.closes == 1, "Session cleanup missing");
        }
      } else {
        TargetPreview ready = preview.ready().toCompletableFuture().get(15, TimeUnit.SECONDS);
        fx(
            () -> {
              var view = ready.loadedView();
              check(view.getViewModel() instanceof PersonViewModel, "Named ViewModel not selected");
              var controller = PersonController.boundController;
              check(controller.received == view.getViewModel(), "Controller ViewModel handoff");
              check(controller.greeting == Examples.service, "Configured service not injected");
              var card = (Card) view.getRoot().lookup("#card");
              var second = (Card) view.getRoot().lookup("#second");
              check(card != second, "Component instances reused");
              check(
                  card.getModel() == Examples.person.getHome()
                      && second.getModel() == card.getModel(),
                  "Nested Model identity not shared");
              check(card.received == second.received, "Nested ViewModel identity changed");
              check(
                  card.greeting == Examples.service && second.greeting == Examples.service,
                  "Component injection");
              check(card.getCaption().equals("FXML caption"), "Custom caption lost");
              check(
                  card.getPrefWidth() == 310 && card.getAlignment() == Pos.CENTER_LEFT,
                  "Inherited/coerced attributes lost");
              check(card.injected, "Component initialization");
              TextField name = (TextField) view.getRoot().lookup("#name");
              check(name.getText().equals("Ada"), "Initial parent binding");
              name.setText("Grace");
              check(Examples.person.getName().equals("Grace"), "Parent write-back");
              card.street().setText("Changed Street");
              check(
                  Examples.person.getHome().getStreet().equals("Changed Street")
                      && second.street().getText().equals("Changed Street"),
                  "Component write-back and shared Model");
              check(
                  ((Label) view.getRoot().lookup("#greeting")).getText().startsWith("configured-"),
                  "Computed controller binding");
              byte[] rgba = ready.render(420, 240);
              check(rgba.length == 420 * 240 * 4, "Render size");
              boolean nonzero = false;
              for (byte value : rgba)
                if (value != 0) {
                  nonzero = true;
                  break;
                }
              check(nonzero, "Blank rendering");
              try {
                ready.render(8192, 8192);
                throw new AssertionError("Oversized image allowed");
              } catch (IllegalArgumentException expected) {
                checks++;
              }
              return null;
            });
        System.out.println(
            "SESSION "
                + Examples.service.identity
                + " models="
                + System.getProperty("fixture.models"));
        preview.close();
        try {
          preview.cleanup().toCompletableFuture().get(5, TimeUnit.SECONDS);
          check(!mode.equals("cleanup-failure"), "Cleanup failure hidden");
        } catch (ExecutionException error) {
          check(
              mode.equals("cleanup-failure")
                  && failure(error).code() == PreviewFailure.Code.CLEANUP,
              "Wrong cleanup diagnostic");
        }
        check(
            Examples.closes == 1 && Examples.service.closes == 1,
            "Owned resources not cleaned exactly once");
        preview.close();
        check(Examples.closes == 1, "Repeated close cleaned twice");
      }
      try {
        TargetPreview.open(descriptor, loader, Duration.ofSeconds(1));
        throw new AssertionError("Process session reused");
      } catch (PreviewFailure e) {
        check(e.code() == PreviewFailure.Code.SESSION_REUSE, "Wrong reuse diagnostic");
      }
      System.out.println("PASS " + mode + " " + checks);
    } finally {
      if (preview != null) preview.close();
      Platform.exit();
    }
  }
}
