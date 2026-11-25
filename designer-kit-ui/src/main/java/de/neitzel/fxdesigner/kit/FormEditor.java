package de.neitzel.fxdesigner.kit;

import java.util.*;
import java.util.function.*;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;

/** Source-backed palette and inspector, also addresses items inside target-only controls. */
final class FormEditor extends VBox {
  private final ComboBox<String> palette = combo("form-palette");
  private final ComboBox<FormDocument.Slot> destination = combo("form-destination");
  private final Label destinationInfo = new Label();
  private final Spinner<Integer> position = new Spinner<>(0, 0, 0);
  private final ComboBox<FormDocument.Item> selected = combo("form-control");
  private final ComboBox<FormDocument.Field> field = combo("form-property");
  private final ComboBox<String> viewers = combo("form-viewer-reference");
  private final ComboBox<String> handlers = combo("form-event-handlers");
  private Optional<List<String>> verifiedHandlers = Optional.empty();
  private final TextArea value = new TextArea();
  private final Label details = new Label(), message = new Label();
  private final Consumer<FormDocument.Edit> submit;
  private FormDocument form;
  private String text = "", pendingId = "";
  private boolean loading;

  FormEditor(
      Consumer<FormDocument.Edit> submit,
      Consumer<Integer> selectCanvas,
      Consumer<BindingDocument.Values> bind) {
    super(5);
    this.submit = submit;
    position.setId("form-position");
    position.setPrefWidth(74);
    handlers.setPromptText("Choose controller method");
    handlers.managedProperty().bind(handlers.visibleProperty());
    handlers.setVisible(false);
    handlers.setOnAction(
        e -> {
          if (handlers.getValue() != null) value.setText(handlers.getValue());
        });
    viewers.setPromptText("Choose HtmlViewer");
    viewers.managedProperty().bind(viewers.visibleProperty());
    value.managedProperty().bind(value.visibleProperty());
    value.setId("form-value");
    value.setPrefRowCount(2);
    details.setId("form-field-type");
    message.setId("form-message");
    message.setWrapText(true);
    selected.setOnAction(
        e -> {
          if (loading || selected.getValue() == null) return;
          updateFields();
          var item = selected.getValue();
          destination.getItems().stream()
              .filter(s -> s.owner().equals(item))
              .findFirst()
              .ifPresent(destination::setValue);
          selectCanvas.accept(item.index());
        });
    destination.setOnAction(e -> setPosition());
    field.setOnAction(e -> showValue());
    getChildren()
        .addAll(
            row(
                new Label("Palette"),
                palette,
                new Label("Destination"),
                destination,
                new Label("Position"),
                position,
                button(
                    "Insert control",
                    () ->
                        perform(
                            () ->
                                form.add(
                                    palette.getValue(),
                                    destination.getValue(),
                                    position.getValue())))),
            destinationInfo,
            row(
                new Label("Selected control"),
                selected,
                button(
                    "Move to destination",
                    () ->
                        perform(
                            () ->
                                form.move(
                                    selected.getValue(),
                                    destination.getValue(),
                                    position.getValue())))),
            row(new Label("Property"), field, details),
            handlers,
            viewers,
            value,
            row(
                button(
                    "Set property",
                    () ->
                        perform(
                            () -> {
                              if (eventSelected()
                                  && verifiedHandlers.isPresent()
                                  && !verifiedHandlers.get().contains(value.getText()))
                                throw new IllegalArgumentException(
                                    "No accessible controller method "
                                        + value.getText()
                                        + " for ActionEvent. Choose a listed method with no"
                                        + " argument or a compatible event argument.");
                              return form.set(
                                  selected.getValue(),
                                  field.getValue(),
                                  viewers.isVisible()
                                      ? Objects.toString(viewers.getValue(), "")
                                      : value.getText(),
                                  false);
                            })),
                button(
                    "Reset property",
                    () -> perform(() -> form.set(selected.getValue(), field.getValue(), "", true))),
                button(
                    "Bind property",
                    () -> {
                      var item = selected.getValue();
                      var property = field.getValue();
                      if (item == null || item.id().isEmpty() || property == null) {
                        message.setText("Select a control with an fx:id and a property.");
                        return;
                      }
                      if (!property.bindable()) {
                        message.setText(
                            "This setting has no writable JavaFX property for DirectBinding.");
                        return;
                      }
                      bind.accept(
                          new BindingDocument.Values(item.id(), property.name(), "", "view", ""));
                    })),
            message);
  }

  private static FlowPane row(Node... nodes) {
    return new FlowPane(6, 4, nodes);
  }

  private static <T> ComboBox<T> combo(String id) {
    var c = new ComboBox<T>();
    c.setId(id);
    return c;
  }

  private static Button button(String label, Runnable action) {
    var b = new Button(label);
    b.setOnAction(e -> action.run());
    return b;
  }

  private void perform(Supplier<FormDocument.Edit> change) {
    try {
      var edit = change.get();
      if (edit.changes().isEmpty()) return;
      pendingId = edit.selectId();
      message.setText("");
      submit.accept(edit);
    } catch (RuntimeException ex) {
      message.setText(ex.getMessage());
    }
  }

  void selectViewerField() {
    field.getItems().stream()
        .filter(property -> property.type().equals(FormDocument.VIEWER_REFERENCE))
        .findFirst()
        .ifPresent(field::setValue);
  }

  void selectIndex(Integer index) {
    if (form == null || index == null || loading) return;
    form.items.stream()
        .filter(i -> i.index() == index)
        .findFirst()
        .ifPresent(
            i -> {
              if (!i.equals(selected.getValue())) selected.setValue(i);
            });
  }

  private void setPosition() {
    var slot = destination.getValue();
    String hint = form == null ? "" : form.destinationInfo(slot);
    destinationInfo.setText(hint);
    destinationInfo.setVisible(!hint.isEmpty());
    destinationInfo.setManaged(!hint.isEmpty());
    int size = form == null || slot == null ? 0 : form.size(slot);
    position.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(0, size, size));
  }

  private void updateFields() {
    var item = selected.getValue();
    var previous = field.getValue();
    field.getItems().setAll(item == null ? List.of() : form.fields(item));
    if (previous != null && field.getItems().contains(previous)) field.setValue(previous);
    else field.getSelectionModel().selectFirst();
    showValue();
  }

  void eventHandlers(Optional<List<String>> names) {
    verifiedHandlers = names;
    handlers.getItems().setAll(names.orElse(List.of()));
    handlers.setDisable(names.isEmpty());
    if (eventSelected()) showHandlerStatus();
  }

  private boolean eventSelected() {
    return field.getValue() != null && field.getValue().type().equals("Event handler");
  }

  private void showHandlerStatus() {
    details.setText(
        verifiedHandlers.isEmpty()
            ? "ActionEvent · Build and Refresh to check controller methods"
            : "ActionEvent · methods from the compiled controller");
  }

  private void showValue() {
    handlers.setVisible(eventSelected());
    handlers.getSelectionModel().clearSelection();
    var f = field.getValue();
    var item = selected.getValue();
    boolean viewerReference = f != null && f.type().equals(FormDocument.VIEWER_REFERENCE);
    viewers.setVisible(viewerReference);
    value.setVisible(!viewerReference);
    viewers.getItems().clear();
    viewers.setValue(null);
    if (form == null || item == null || f == null) {
      details.setText("");
      value.clear();
      return;
    }
    details.setText(
        f.type()
            + " · default "
            + (f.fallback().isEmpty() ? "(empty)" : f.fallback())
            + " · "
            + (f.type().equals("ObservableList<String>")
                ? "bind to a model list"
                : f.editable() ? "editable" : "read only"));
    if (eventSelected()) showHandlerStatus();
    String current = form.value(item, f);
    if (viewerReference) {
      viewers.getItems().setAll(form.viewerTargets(item));
      if (viewers.getItems().contains(current)) viewers.setValue(current);
      else if (!current.isEmpty())
        details.setText("Unresolved or incompatible HtmlViewer target " + current);
      else if (viewers.getItems().isEmpty())
        details.setText("No HtmlViewer with an earlier fx:id.");
    }
    value.setEditable(f.editable());
    value.setText(current);
  }

  String load(String source, boolean writable) {
    setDisable(!writable);
    if (source.equals(text)) return "";
    var old = selected.getValue();
    var slot = destination.getValue();
    String id = pendingId.isEmpty() ? (old == null ? "" : old.id()) : pendingId;
    String requested = pendingId;
    pendingId = "";
    text = source;
    loading = true;
    try {
      form = new FormDocument(source);
      String paletteType = palette.getValue();
      palette.getItems().setAll(form.palette());
      palette.setValue(palette.getItems().contains(paletteType) ? paletteType : "Label");
      selected.getItems().setAll(form.items);
      destination.getItems().setAll(form.slots);
      selected.setValue(
          form.items.stream()
              .filter(i -> !id.isEmpty() ? i.id().equals(id) : i.equals(old))
              .findFirst()
              .orElse(form.items.isEmpty() ? null : form.items.getFirst()));
      destination.setValue(
          form.slots.stream()
              .filter(
                  s ->
                      s.equals(slot)
                          || slot != null
                              && !slot.owner().id().isEmpty()
                              && s.owner().id().equals(slot.owner().id())
                              && s.property().equals(slot.property()))
              .findFirst()
              .orElse(form.slots.isEmpty() ? null : form.slots.getFirst()));
      updateFields();
      setPosition();
      message.setText("");
    } catch (Exception ex) {
      form = null;
      selected.getItems().clear();
      destination.getItems().clear();
      field.getItems().clear();
      setDisable(true);
      message.setText(ex.getMessage());
    } finally {
      loading = false;
    }
    return requested;
  }
}
