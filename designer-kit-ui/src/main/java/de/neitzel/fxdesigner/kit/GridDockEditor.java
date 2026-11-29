package de.neitzel.fxdesigner.kit;

import de.neitzel.fxdesigner.contracts.EditBatch.Replacement;
import java.util.*;
import java.util.function.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import org.w3c.dom.Element;

/** Source-backed inspector for the two declarative structures hidden inside Kit proxies. */
final class GridDockEditor extends VBox {
  /** Tree view used to select tree. */
  private final TreeView<Element> tree = new TreeView<>();
  /** Combo box used to edit setting. */
  /** Combo box used to edit value. */
  /** Combo box used to edit area. */
  private final ComboBox<String> setting = new ComboBox<>(),
      value = new ComboBox<>(),
      area = new ComboBox<>();
  /** Combo box used to edit group key. */
  private final ComboBox<String> groupKey = new ComboBox<>();
  /** Text field used to edit group text. */
  private final TextField groupText = new TextField();
  /** Group fields used by grid dock editor. */
  private final FlowPane groupFields = new FlowPane(6, 4);
  /** Label used to display setup hint. */
  private final Label setupHint =
      new Label(
          "Saved setups use the setup ID and version. Restoring an older version requires a"
              + " migration.");
  /** Label used to display message. */
  /** Label used to display signals. */
  private final Label message = new Label(),
      signals =
          new Label(
              "Selection outputs (read-only): selectedKey, selectedKeys, selectedElement,"
                  + " selectedElements");
  /** Doc used by grid dock editor. */
  private GridDockDocument doc;
  /** Callback that commits an edit to the host. */
  private final Consumer<FormDocument.Edit> submit;
  /** Binding declaration associated with this edit. */
  private final Consumer<BindingDocument.Values> binding;
  /** Button used to control apply. */
  /** Button used to control bind. */
  /** Button used to control add. */
  /** Button used to control remove. */
  /** Button used to control earlier. */
  /** Button used to control later. */
  /** Button used to control add area. */
  /** Button used to control move area. */
  /** Button used to control split. */
  private final Button apply, bind, add, remove, earlier, later, addArea, moveArea, split;

  /**
   * Initializes grid dock editor with submit and binding.
   *
   * @param submit callback that commits an edit to the host
   * @param binding binding declaration associated with this edit
   */
  GridDockEditor(Consumer<FormDocument.Edit> submit, Consumer<BindingDocument.Values> binding) {
    super(4);
    this.submit = submit;
    this.binding = binding;
    tree.setId("declaration-tree");
    tree.setShowRoot(false);
    tree.setPrefHeight(155);
    tree.setMinHeight(88);
    tree.setCellFactory(
        v ->
            new TreeCell<>() {
              protected void updateItem(Element e, boolean empty) {
                super.updateItem(e, empty);
                setText(empty || e == null ? null : doc.label(e));
              }
            });
    setting.setId("declaration-property");
    value.setId("declaration-value");
    message.setId("declaration-message");
    value.setEditable(true);
    value.setPrefWidth(180);
    area.setId("dock-area");
    area.getItems().addAll(GridDockDocument.AREAS);
    area.setValue("center");
    apply =
        button(
            "Apply setting",
            () ->
                edit(
                    () ->
                        doc.set(
                            selected(), setting.getValue(), value.getEditor().getText().trim())));
    groupKey.setId("group-label-key");
    groupKey.setEditable(true);
    groupKey.setPromptText("Group key");
    groupText.setId("group-label-text");
    groupText.setPromptText("Displayed label");
    groupKey.setOnAction(
        event -> {
          if (selected() != null && groupKey.getValue() != null)
            groupText.setText(doc.groupLabels(selected()).getOrDefault(groupKey.getValue(), ""));
        });
    groupFields
        .getChildren()
        .addAll(
            groupKey,
            groupText,
            button(
                "Set group label",
                () ->
                    edit(
                        () ->
                            doc.groupLabel(
                                selected(),
                                groupKey.getEditor().getText(),
                                groupText.getText(),
                                false))),
            button(
                "Remove group label",
                () ->
                    edit(
                        () ->
                            doc.groupLabel(selected(), groupKey.getEditor().getText(), "", true))));
    setupHint.setWrapText(true);
    bind =
        button(
            "Edit data binding",
            () -> {
              String id = selected().getAttributeNS(BindingDocument.FX, "id");
              if (id.isEmpty()) {
                message.setText("Give the grid an fx:id under Structure first.");
                return;
              }
              String field = setting.getValue();
              binding.accept(new BindingDocument.Values(id, field, "", "view", ""));
            });
    add = button("Add column", () -> edit(() -> doc.addColumn(selected())));
    remove = button("Delete column", () -> edit(() -> doc.removeColumn(selected())));
    earlier = button("Earlier", () -> edit(() -> doc.move(selected(), -1)));
    later = button("Later", () -> edit(() -> doc.move(selected(), 1)));
    addArea =
        button("Add area with group", () -> edit(() -> doc.addArea(selected(), area.getValue())));
    moveArea = button("Move area", () -> edit(() -> doc.moveArea(selected(), area.getValue())));
    split = button("Split branch", () -> edit(() -> doc.split(selected())));
    signals.setWrapText(true);
    message.setWrapText(true);
    getChildren()
        .addAll(
            tree,
            new FlowPane(6, 4, setting, value, apply, bind),
            new FlowPane(6, 4, add, earlier, later, remove, area, addArea, moveArea, split),
            groupFields,
            setupHint,
            signals,
            message);
    tree.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> select());
    setting.valueProperty().addListener((o, a, b) -> showValue());
  }

  /**
   * Creates or finds the button used for the indicated action.
   *
   * @param text text to read or replace
   * @param action operation to execute on the required thread
   * @return action control or its lookup identifier
   */
  private static Button button(String text, Runnable action) {
    var button = new Button(text);
    button.setOnAction(e -> action.run());
    return button;
  }

  /**
   * Returns the source declaration selected in the inspector.
   *
   * @return entry or state selected by the caller
   */
  private Element selected() {
    var item = tree.getSelectionModel().getSelectedItem();
    return item == null ? null : item.getValue();
  }

  /**
   * Sends the selected inspector change to the document owner.
   *
   * @param action operation to execute
   */
  private void edit(Supplier<List<Replacement>> action) {
    try {
      var edits = action.get();
      message.setText("");
      if (!edits.isEmpty()) submit.accept(new FormDocument.Edit(doc.xml.text, edits, ""));
    } catch (RuntimeException ex) {
      message.setText(ex.getMessage());
    }
  }

  /**
   * Builds an inspector tree item from the source declaration.
   *
   * @param e XML element whose declaration is being inspected
   * @return item selected in the current hierarchy
   */
  private TreeItem<Element> item(Element e) {
    var node = new TreeItem<>(e);
    node.setExpanded(true);
    for (var c : doc.branches(e)) node.getChildren().add(item(c));
    return node;
  }

  /**
   * Refreshes the tree and available settings from the latest draft.
   *
   * @param text text to read or replace
   * @param writable whether a value can be written through the declared property
   */
  void load(String text, boolean writable) {
    var previous = selected();
    String label = previous == null ? "" : doc.label(previous);
    var oldItem = tree.getSelectionModel().getSelectedItem();
    var path = new LinkedList<Integer>();
    for (var n = oldItem; n != null && n.getParent() != null; n = n.getParent())
      path.addFirst(n.getParent().getChildren().indexOf(n));
    String field = setting.getValue();
    try {
      doc = new GridDockDocument(text);
      var root = new TreeItem<Element>();
      root.setExpanded(true);
      for (var e : doc.roots()) root.getChildren().add(item(e));
      tree.setRoot(root);
      setDisable(!writable);
      var match = root;
      for (int i : path) {
        if (i >= match.getChildren().size()) break;
        match = match.getChildren().get(i);
      }
      if (match == root && !root.getChildren().isEmpty()) match = root.getChildren().getFirst();
      if (match.getValue() != null
          && !doc.label(match.getValue()).equals(label)
          && match.getParent() != null)
        match =
            match.getParent().getChildren().stream()
                .filter(n -> doc.label(n.getValue()).equals(label))
                .findFirst()
                .orElse(match);
      tree.getSelectionModel().select(match);
      select();
      if (setting.getItems().contains(field)) setting.setValue(field);
      message.setText(root.getChildren().isEmpty() ? "No DataGrid or DockPane in this view." : "");
    } catch (Exception ex) {
      tree.setRoot(null);
      setDisable(true);
      message.setText(ex.getMessage());
    }
  }

  /**
   * Updates whether the relevant inspector controls are displayed.
   *
   * @param node node being inspected or manipulated
   * @param flag flag displayed beside the country name
   */
  private static void visible(javafx.scene.Node node, boolean flag) {
    node.setVisible(flag);
    node.setManaged(flag);
  }

  /** Selects the matching declaration in the inspector tree. */
  private void select() {
    var e = selected();
    String type = e == null ? "" : doc.type(e);
    boolean grid = type.equals("DataGrid"), column = type.equals("DataGridColumn");
    setting.getItems().setAll(GridDockDocument.SETTINGS.getOrDefault(type, List.of()));
    setting.getSelectionModel().selectFirst();
    for (var node : List.of(add, signals)) visible(node, grid || column);
    for (var node : List.of(earlier, later, remove)) visible(node, column);
    for (var node : List.of(area, addArea)) visible(node, e != null && !grid && !column);
    visible(
        moveArea,
        e != null
            && GridDockDocument.AREAS.contains(e.getTagName())
            && !e.getTagName().equals("center"));
    visible(split, type.equals("DockGroupDefinition") || type.equals("DockSplitDefinition"));
    visible(setting, !setting.getItems().isEmpty());
    message.setText("");
    showValue();
  }

  /** Displays the setting currently selected in the tree. */
  private void showValue() {
    String field = setting.getValue();
    var e = selected();
    boolean input = "items".equals(field) || "source".equals(field);
    boolean labels = e != null && "groupLabels".equals(field);
    visible(groupFields, labels);
    visible(setupHint, "setupId".equals(field) || "setupVersion".equals(field));
    if (labels) {
      groupKey.getItems().setAll(doc.groupLabels(e).keySet());
      groupKey.getSelectionModel().clearSelection();
      groupKey.getEditor().clear();
      groupText.clear();
      groupKey.getSelectionModel().selectFirst();
    }
    boolean editable = e != null && field != null && !input && !labels;
    visible(bind, input);
    visible(apply, editable);
    visible(value, editable);
    if (!editable) return;
    String hint =
        doc.type(e).equals("DockGroupDefinition")
            ? switch (field) {
              case "minimumWidth", "minimumHeight" -> "Default: 80 px";
              case "persistent" -> "Default: true";
              case "splitDirections" -> "Default: ALL";
              default -> "";
            }
            : "";
    if (doc.type(e).equals("DataGridColumn") && GridDockDocument.COLUMN_WIDTHS.containsKey(field)) {
      hint =
          GridDockDocument.property(e, field) == null
              ? "Default: " + GridDockDocument.COLUMN_WIDTHS.get(field) + " px"
              : "Nested FXML value";
      value.setTooltip(
          new Tooltip(
              "minimumWidth ≤ width ≤ maximumWidth. FXML references are resolved at runtime."));
    } else value.setTooltip(null);
    value.setPromptText(hint);
    if ("attribute".equals(field) || "groupAttribute".equals(field)) {
      var columns = doc.branches(doc.parentOfType(e, "DataGrid"));
      value
          .getItems()
          .setAll(
              columns.stream()
                  .map(
                      column ->
                          column.getAttribute(
                              column.hasAttribute("attribute") ? "attribute" : "id"))
                  .filter(name -> !name.isBlank())
                  .distinct()
                  .toList());
      value.setTooltip(
          new Tooltip(
              "Row attributes used by this grid. You can also enter another row attribute."));
    } else value.getItems().setAll(GridDockDocument.options(field));
    value.setValue(e.getAttribute(field));
    value.getEditor().setText(e.getAttribute(field));
  }
}
