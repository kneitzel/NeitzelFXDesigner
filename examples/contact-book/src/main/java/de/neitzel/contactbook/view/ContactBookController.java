package de.neitzel.contactbook.view;

import de.neitzel.contactbook.ContactBookApp;
import de.neitzel.contactbook.model.Contact;
import de.neitzel.fx.view.HasViewModel;
import de.neitzel.fx.view.LoadedView;
import de.neitzel.fx.view.ViewLoader;
import de.neitzel.fx.view.ViewModel;
import de.neitzel.fx.view.ViewModelContext;
import de.neitzel.injection.ApplicationContext;
import jakarta.inject.Singleton;
import javafx.application.Platform;
import javafx.beans.property.Property;
import javafx.beans.value.ChangeListener;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.layout.StackPane;

@Singleton
public class ContactBookController implements HasViewModel, AutoCloseable {

    @FXML
    private ListView<Contact> contactList;

    @FXML
    private Button deleteContactButton;

    @FXML
    private StackPane detailContainer;

    @FXML
    private Label emptyState;

    private ViewModel viewModel;
    private Property<Object> selectedContactAttribute;
    private Contact currentContact;
    private LoadedView detailView;
    private ViewModelContext detailModels;
    private Property<Object> detailNameAttribute;
    private ChangeListener<Object> detailNameListener;

    @FXML
    public void initialize() {
        contactList.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(Contact contact, boolean empty) {
                super.updateItem(contact, empty);
                setText(empty || contact == null ? null : displayName(contact));
            }
        });
        deleteContactButton.setDisable(true);
        contactList.getSelectionModel().selectedItemProperty().addListener((observable, oldValue, selected) -> {
            deleteContactButton.setDisable(selected == null);
            if (selectedContactAttribute != null) {
                selectedContactAttribute.setValue(selected);
            }
            showDetails(selected);
        });
    }

    @Override
    public void setViewModel(ViewModel viewModel) {
        this.viewModel = viewModel;
        selectedContactAttribute = attribute("selectedContact");
        Platform.runLater(this::selectInitialContact);
    }

    @FXML
    public void addContact() {
        Contact contact = new Contact("Neuer Kontakt");
        contacts().add(contact);
        contactList.getSelectionModel().select(contact);
    }

    @FXML
    public void deleteContact() {
        Contact selected = contactList.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        int previousIndex = contactList.getSelectionModel().getSelectedIndex();
        contacts().remove(selected);
        if (contactList.getSelectionModel().getSelectedItem() == selected) {
            if (contacts().isEmpty()) {
                contactList.getSelectionModel().clearSelection();
            } else {
                contactList.getSelectionModel().select(Math.min(Math.max(previousIndex, 0), contacts().size() - 1));
            }
        }
    }

    @Override
    public void close() {
        closeDetail();
    }

    private void selectInitialContact() {
        if (viewModel == null || contactList.getItems().isEmpty()) {
            return;
        }
        Contact selected = contactList.getSelectionModel().getSelectedItem();
        if (selected == null || !contactList.getItems().contains(selected)) {
            selected = contactList.getItems().getFirst();
        }
        contactList.getSelectionModel().select(selected);
    }

    private void showDetails(Contact selected) {
        if (selected == currentContact && (selected == null || detailView != null)) {
            return;
        }
        closeDetail();
        currentContact = selected;
        if (selected == null) {
            detailContainer.getChildren().setAll(emptyState);
            return;
        }

        ViewModelContext models = new ViewModelContext();
        try {
            LoadedView loaded = ViewLoader.load(
                    ContactBookController.class.getResource("ContactDetails.fxml"),
                    selected,
                    new ApplicationContext(ContactBookApp.class),
                    models);
            detailModels = models;
            detailView = loaded;
            detailContainer.getChildren().setAll(loaded.getRoot());
            observeName(loaded);
        } catch (RuntimeException | Error failure) {
            models.close();
            currentContact = null;
            detailContainer.getChildren().setAll(emptyState);
            throw failure;
        }
    }

    private void observeName(LoadedView loaded) {
        detailNameAttribute = attribute(loaded.getViewModel(), "name");
        detailNameListener = (observable, oldValue, newValue) -> contactList.refresh();
        detailNameAttribute.addListener(detailNameListener);
    }

    private void closeDetail() {
        if (detailNameAttribute != null && detailNameListener != null) {
            detailNameAttribute.removeListener(detailNameListener);
        }
        LoadedView oldView = detailView;
        ViewModelContext oldModels = detailModels;
        detailNameAttribute = null;
        detailNameListener = null;
        detailView = null;
        detailModels = null;
        if (oldView != null) {
            oldView.close();
        }
        if (oldModels != null) {
            oldModels.close();
        }
    }

    @SuppressWarnings("unchecked")
    private Property<Object> attribute(String name) {
        return (Property<Object>) viewModel.property(name);
    }

    @SuppressWarnings("unchecked")
    private static Property<Object> attribute(ViewModel viewModel, String name) {
        return (Property<Object>) viewModel.property(name);
    }

    @SuppressWarnings("unchecked")
    private ObservableList<Contact> contacts() {
        return (ObservableList<Contact>) viewModel.property("contacts").getValue();
    }

    private static String displayName(Contact contact) {
        return contact.getName().isBlank() ? "(Ohne Namen)" : contact.getName();
    }
}