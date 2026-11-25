package qualification;

import static qualification.FolderActionsTargetProbe.Worker.*;

import java.nio.file.*;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.stage.Window;
import javafx.stage.WindowEvent;

public final class ViewerImportTargetProbe {
  public static void premain(String dir) {
    if (System.getProperty("sun.java.command", "")
        .startsWith("de.neitzel.fxdesigner.target.WorkerMain "))
      Thread.ofPlatform().daemon().start(() -> Check.verify(Path.of(dir)));
  }

  private static final class Check {
    static void verify(Path dir) {
      try {
        var stage = previewStage();
        var root =
            fx(
                () -> {
                  stage.setWidth(1050);
                  stage.setHeight(650);
                  var content = stage.getScene().getRoot();
                  content.applyCss();
                  content.layout();
                  return content;
                });
        String scenario = Files.readString(dir.resolve("layout-case"));
        String result =
            switch (scenario) {
              case "article", "alternate", "removed", "renamed" -> media(root, dir, scenario);
              case "retry" -> retry(root, dir);
              case "collision" -> collision(root, dir);
              default -> throw new AssertionError(scenario);
            };
        Files.writeString(dir.resolve("result-" + scenario), result);
      } catch (Throwable failure) {
        var trace = new java.io.StringWriter();
        failure.printStackTrace(new java.io.PrintWriter(trace));
        try {
          Files.writeString(dir.resolve("target-error.txt"), trace.toString());
        } catch (Exception logging) {
          logging.printStackTrace();
        }
      }
    }

    private static Object read(Node viewer, String getter) throws Exception {
      return viewer.getClass().getMethod(getter).invoke(viewer);
    }

    private static String media(Parent root, Path dir, String scenario) throws Exception {
      var requests = fx(() -> (Label) root.lookup("#example-media-requests"));
      var existing = fx(() -> (Button) root.lookup("#external-media-load"));
      var article = fx(() -> root.lookup("#html-document"));
      var delivery =
          fx(() -> root.lookup(scenario.equals("renamed") ? "#deliveryViewer" : "#htmlViewer"));
      var added = fx(() -> (Button) root.lookup("#htmlMediaButton"));
      await(
          "Initial offline media",
          () ->
              requests.getText().endsWith("Rechnung 0 · Lieferschein 0")
                  && (Boolean) read(article, "isExternalImagesAvailable")
                  && (delivery == null || (Boolean) read(delivery, "isExternalImagesAvailable")));
      if (scenario.equals("removed")) {
        fx(
            () -> {
              require(
                  read(existing, "getViewer") == null
                      && existing.isDisabled()
                      && existing.getTooltip().getText().isEmpty(),
                  "Removed target must disable the button");
              require(
                  read(added, "getViewer") == article && !added.isDisabled(),
                  "Inserted button still works");
              return null;
            });
        return "Removed viewer reference disables only the original button; the inserted button"
            + " still targets article.";
      }
      boolean invoice = scenario.equals("article");
      fx(
          () -> {
            require(
                read(existing, "getViewer") == (invoice ? article : delivery), "Correct instance");
            require(!existing.isDisabled(), "Viewer has external media");
            require(
                existing
                    .getTooltip()
                    .getText()
                    .equals(
                        invoice
                            ? "Externe Medien laden · Kontaktiert die Bildserver für diesen Tab."
                            : "Lieferscheinbilder laden · Bildserver Lieferschein"),
                existing.getTooltip().getText());
            existing.fire();
            return null;
          });
      await(
          "Only the selected viewer requested its local image",
          () ->
              requests
                  .getText()
                  .matches(
                      invoice
                          ? ".*Rechnung [1-9][0-9]* · Lieferschein 0"
                          : ".*Rechnung 0 · Lieferschein [1-9][0-9]*"));
      if (!invoice) {
        fx(
            () -> {
              require(
                  !(Boolean) read(article, "isExternalImagesAllowed")
                      && (Boolean) read(delivery, "isExternalImagesAllowed"),
                  "Permissions must remain local to the referenced viewer");
              require(
                  read(added, "getViewer") == article && !added.isDisabled(),
                  "Inserted button targets article");
              require(
                  existing.getTooltip().getText().startsWith("Lieferscheinbilder erneut laden"),
                  "Reload tooltip");
              if (scenario.equals("renamed")) image(root, dir.resolve("viewer-target.png"));
              delivery
                  .getClass()
                  .getMethod("setHtml", String.class)
                  .invoke(delivery, "<h2>Lieferschein ohne Medien</h2>");
              return null;
            });
        await(
            "Availability follows the assigned viewer",
            () ->
                existing.isDisabled()
                    && !added.isDisabled()
                    && existing.getTooltip().getText().equals("Lieferschein ohne Bilder"));
      }
      return scenario
          + " · "
          + fx(requests::getText)
          + (invoice
              ? ""
              : " · Selected viewer tooltip, permission and availability changed independently.");
    }

    private static DialogPane importDialog() {
      return Window.getWindows().stream()
          .filter(Window::isShowing)
          .filter(
              w ->
                  w.getScene() != null
                      && w.getScene().getRoot() instanceof DialogPane
                      && w.getScene().lookup("#example-import-run") != null)
          .map(w -> (DialogPane) w.getScene().getRoot())
          .findFirst()
          .orElseThrow();
    }

    private static String retry(Parent root, Path dir) throws Exception {
      var pane =
          fx(
              () -> {
                ((Button) root.lookup("#example-import-open")).fire();
                return importDialog();
              });
      var submit = (Button) fx(() -> pane.lookupButton(pane.getButtonTypes().getFirst()));
      var cancel = (Button) fx(() -> pane.lookupButton(ButtonType.CANCEL));
      var name = fx(() -> (TextField) pane.lookup("#name"));
      var tags = fx(() -> (TextField) pane.lookup("#tags"));
      var status = fx(() -> (Label) pane.lookup("#status"));
      var inventory = fx(() -> (Label) root.lookup("#example-import-inventory"));
      var window = fx(() -> pane.getScene().getWindow());
      fx(
          () -> {
            name.setText("Wiederholung.md");
            tags.setText("Abnahme, Test");
            require(!submit.isDisabled(), "Valid draft");
            submit.fire();
            submit.fireEvent(new ActionEvent());
            cancel.fire();
            window.fireEvent(new WindowEvent(window, WindowEvent.WINDOW_CLOSE_REQUEST));
            require(
                window.isShowing()
                    && submit.isDisabled()
                    && cancel.isDisabled()
                    && name.isDisabled(),
                "Pending task must block Submit, Cancel and Close (showing="
                    + window.isShowing()
                    + ", submit disabled="
                    + submit.isDisabled()
                    + ", cancel disabled="
                    + cancel.isDisabled()
                    + ", draft disabled="
                    + name.isDisabled()
                    + ")");
            require(status.getText().equals("Datei wird abgelegt …"), status.getText());
            image(pane, dir.resolve("import-pending.png"));
            ((Button) pane.lookup("#example-import-fail")).fire();
            return null;
          });
      await(
          "Import failure is shown and actions reenabled",
          () ->
              !submit.isDisabled()
                  && !cancel.isDisabled()
                  && status.getText().contains("Rechnung.md"));
      fx(
          () -> {
            require(window.isShowing() && !name.isDisabled(), "Dialog and editable draft survive");
            require(
                status.getText().contains("Rechnung.md"),
                "Expected missing-source error, got " + status.getText());
            require(
                name.getText().equals("Wiederholung.md")
                    && tags.getText().equals("Abnahme, Test")
                    && ((Label) pane.lookup("#target")).getText().equals("Belege"),
                "Draft preserved");
            require(
                inventory.getText().equals("1 Beleg · Belege/Rechnung.md"), inventory.getText());
            image(pane, dir.resolve("import-failed.png"));
            submit.fire();
            ((Button) pane.lookup("#example-import-run")).fire();
            return null;
          });
      await(
          "Successful retry adds one receipt",
          () ->
              !window.isShowing()
                  && inventory
                      .getText()
                      .equals(
                          "2 Belege · Belege/Rechnung.md · Belege/Wiederholung.md [Abnahme,"
                              + " Test]"));
      fx(
          () -> {
            image(root, dir.resolve("import-retried.png"));
            return null;
          });
      return "Pending import blocked submit/cancel/close. Real missing-source error retained the"
          + " draft and reenabled actions. Retry closed the dialog and added exactly"
          + " Belege/Wiederholung.md [Abnahme, Test].";
    }

    private static String collision(Parent root, Path dir) throws Exception {
      return fx(
          () -> {
            var name = (TextField) root.lookup("#name");
            var free = (Button) root.lookup("#useFreeName");
            var status = (Label) root.lookup("#status");
            require(
                name.getText().equals("Rechnung.md")
                    && free.isVisible()
                    && status.getText().contains("Dateiname belegt"),
                "Fresh archive has only the original collision");
            image(root, dir.resolve("import-new-session.png"));
            free.fire();
            require(
                name.getText().equals("Rechnung (2).md") && !free.isVisible(),
                "Accepted a free name");
            return "New session · Original Rechnung.md collision restored; accepted Rechnung"
                + " (2).md.";
          });
    }
  }
}
