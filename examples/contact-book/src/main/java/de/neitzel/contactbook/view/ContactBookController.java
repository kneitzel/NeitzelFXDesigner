package de.neitzel.contactbook.view;

import de.neitzel.contactbook.ContactBookApp;
import de.neitzel.contactbook.model.Contact;
import de.neitzel.contactbook.model.ContactBook;
import de.neitzel.contactbook.model.PhoneNumber;
import de.neitzel.contactbook.storage.ContactBookStorage;
import de.neitzel.fx.view.HasViewModel;
import de.neitzel.fx.view.LoadedView;
import de.neitzel.fx.view.ViewLoader;
import de.neitzel.fx.view.ViewModel;
import de.neitzel.fx.view.ViewModelContext;
import de.neitzel.injection.ApplicationContext;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import javafx.application.Platform;
import javafx.beans.property.Property;
import javafx.beans.value.ChangeListener;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.layout.StackPane;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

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

    @FXML
    private Label phoneValidationSummary;

    @FXML
    private Label storageStatus;

    @Inject
    private ContactBookStorage storage;

    private ViewModel viewModel;
    private Property<Object> selectedContactAttribute;
    private ObservableList<Contact> observedContacts;
    private final Map<Contact, ListChangeListener<PhoneNumber>> phoneListListeners = new IdentityHashMap<>();
    private final Map<PhoneNumber, Runnable> phoneValidationListeners = new IdentityHashMap<>();
    private final ListChangeListener<Contact> contactListListener = change -> refreshContactListeners();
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
        @SuppressWarnings("unchecked")
        ObservableList<Contact> contacts = (ObservableList<Contact>) viewModel.property("contacts").getValue();
        observedContacts = contacts;
        observedContacts.addListener(contactListListener);
        loadAtStartup();
        refreshContactListeners();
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

    @FXML
    public void saveBook() {
        String invalidPhone = firstInvalidPhone();
        if (invalidPhone != null) {
            storageStatus.setText("Speichern nicht möglich: " + invalidPhone);
            return;
        }
        try {
            ContactBook book = new ContactBook();
            book.setContacts(new ArrayList<>(contacts()));
            storage.save(book);
            storageStatus.setText("Kontaktbuch gespeichert: " + storage.description());
        } catch (IOException failure) {
            storageStatus.setText("Kontaktbuch konnte nicht gespeichert werden: " + failure.getMessage());
        }
    }

    @FXML
    public void loadBook() {
        try {
            Optional<ContactBook> loaded = storage.load();
            if (loaded.isEmpty()) {
                storageStatus.setText("Keine gespeicherte Datei gefunden; das Kontaktbuch blieb unverändert.");
                return;
            }
            replaceContacts(loaded.get().getContacts());
            storageStatus.setText("Kontaktbuch geladen: " + storage.description());
        } catch (IOException failure) {
            storageStatus.setText("Kontaktbuch konnte nicht geladen werden: " + failure.getMessage());
        }
    }

    @Override
    public void close() {
        closeDetail();
        if (observedContacts != null) {
            observedContacts.removeListener(contactListListener);
            observedContacts = null;
        }
        for (Map.Entry<Contact, ListChangeListener<PhoneNumber>> entry : phoneListListeners.entrySet()) {
            phoneNumbers(entry.getKey()).removeListener(entry.getValue());
        }
        phoneListListeners.clear();
        for (Map.Entry<PhoneNumber, Runnable> entry : phoneValidationListeners.entrySet()) {
            entry.getKey().removeValidationListener(entry.getValue());
        }
        phoneValidationListeners.clear();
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

    private void loadAtStartup() {
        try {
            Optional<ContactBook> loaded = storage.load();
            if (loaded.isPresent()) {
                replaceContacts(loaded.get().getContacts());
                storageStatus.setText("Kontaktbuch geladen: " + storage.description());
            } else {
                storageStatus.setText("Noch keine gespeicherte Datei: " + storage.description());
            }
        } catch (IOException failure) {
            storageStatus.setText("Kontaktbuch konnte nicht geladen werden: " + failure.getMessage());
        }
    }

    private void replaceContacts(List<Contact> replacements) {
        contacts().setAll(replacements);
        contactList.getSelectionModel().clearSelection();
        Contact selected = contacts().isEmpty() ? null : contacts().getFirst();
        selectedContactAttribute.setValue(selected);
        if (selected != null) {
            contactList.getSelectionModel().select(selected);
        }
    }

    private String firstInvalidPhone() {
        for (Contact contact : contacts()) {
            for (PhoneNumber number : phoneNumbers(contact)) {
                if (!number.validationError().isBlank() || !PhoneNumber.isCanonical(number.getValue())) {
                    return "Telefonnummer von " + displayName(contact) + " ist ungültig. Bitte korrigieren oder entfernen.";
                }
            }
        }
        return null;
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
            detailContainer.applyCss();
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

    private void refreshContactListeners() {
        Set<Contact> current = Collections.newSetFromMap(new IdentityHashMap<>());
        current.addAll(observedContacts);
        for (Contact contact : new ArrayList<>(phoneListListeners.keySet())) {
            if (!current.contains(contact)) {
                phoneNumbers(contact).removeListener(phoneListListeners.remove(contact));
            }
        }
        for (Contact contact : current) {
            phoneListListeners.computeIfAbsent(contact, item -> {
                ListChangeListener<PhoneNumber> listener = change -> refreshPhoneListeners();
                phoneNumbers(item).addListener(listener);
                return listener;
            });
        }
        refreshPhoneListeners();
    }

    private void refreshPhoneListeners() {
        Set<PhoneNumber> current = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Contact contact : observedContacts) {
            current.addAll(phoneNumbers(contact));
        }
        for (PhoneNumber number : new ArrayList<>(phoneValidationListeners.keySet())) {
            if (!current.contains(number)) {
                number.removeValidationListener(phoneValidationListeners.remove(number));
            }
        }
        for (PhoneNumber number : current) {
            phoneValidationListeners.computeIfAbsent(number, item -> {
                Runnable listener = this::updatePhoneValidationSummary;
                item.addValidationListener(listener);
                return listener;
            });
        }
        updatePhoneValidationSummary();
    }

    private void updatePhoneValidationSummary() {
        long invalid = phoneValidationListeners.keySet().stream()
                .filter(number -> !number.validationError().isBlank())
                .count();
        phoneValidationSummary.setText(invalid == 0
                ? "Alle Telefonnummern sind gültig."
                : "Telefonnummern prüfen: " + invalid + (invalid == 1 ? " Eintrag ungültig." : " Einträge ungültig."));
    }

    @SuppressWarnings("unchecked")
    private static ObservableList<PhoneNumber> phoneNumbers(Contact contact) {
        return (ObservableList<PhoneNumber>) contact.getPhoneNumbers();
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