package de.neitzel.contactbook.view;

import de.neitzel.contactbook.ContactBookViews;
import de.neitzel.contactbook.model.Contact;
import de.neitzel.contactbook.model.ContactBook;
import de.neitzel.contactbook.model.PhoneNumber;
import de.neitzel.contactbook.storage.ContactBookStorage;
import de.neitzel.fx.view.HasViewModel;
import de.neitzel.fx.view.LoadedView;
import de.neitzel.fx.view.ViewLoader;
import de.neitzel.fx.view.ViewModel;
import de.neitzel.fx.view.ViewModelContext;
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

/** Coordinates list selection, detail editors, validation and document persistence. */
@Singleton
public class ContactBookController implements HasViewModel, AutoCloseable {

    /** List view used to display contact list. */
    @FXML
    private ListView<Contact> contactList;

    /** Button used to control delete contact button. */
    @FXML
    private Button deleteContactButton;

    /** Detail container used by contact book controller. */
    @FXML
    private StackPane detailContainer;

    /** Label used to display empty state. */
    @FXML
    private Label emptyState;

    /** Label used to display phone validation summary. */
    @FXML
    private Label phoneValidationSummary;

    /** Label used to display storage status. */
    @FXML
    private Label storageStatus;

    /** Storage used by contact book controller. */
    private final ContactBookStorage storage;

    /** View model supplying observable attributes and commands. */
    private ViewModel viewModel;
    /** Selected contact attribute used by contact book controller. */
    private Property<Object> selectedContactAttribute;
    /** Observed contacts retained for contact book controller. */
    private ObservableList<Contact> observedContacts;
    /** Phone list listeners retained for contact book controller. */
    private final Map<Contact, ListChangeListener<PhoneNumber>> phoneListListeners = new IdentityHashMap<>();
    /** Phone validation listeners retained for contact book controller. */
    private final Map<PhoneNumber, Runnable> phoneValidationListeners = new IdentityHashMap<>();
    /** Contact list listener used by contact book controller. */
    private final ListChangeListener<Contact> contactListListener = change -> refreshContactListeners();
    /** Current contact used by contact book controller. */
    private Contact currentContact;
    /** Detail view used by contact book controller. */
    private LoadedView detailView;
    /** Detail models used by contact book controller. */
    private ViewModelContext detailModels;
    /** Detail name attribute used by contact book controller. */
    private Property<Object> detailNameAttribute;
    /** Detail name listener used by contact book controller. */
    private ChangeListener<Object> detailNameListener;

    /**
     * Creates a controller tied to the storage selected for this session.
     *
     * @param storage contact-book persistence for this view
     */
    @Inject
    public ContactBookController(ContactBookStorage storage) {
        this.storage = storage;
    }

    /** Completes setup after the FXML loader has injected the controls. */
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

    /** {@inheritDoc} */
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

    /** Adds a contact and selects its detail editor. */
    @FXML
    public void addContact() {
        Contact contact = new Contact("Neuer Kontakt");
        contacts().add(contact);
        contactList.getSelectionModel().select(contact);
    }

    /** Removes the selected contact and updates the active details. */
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

    /** Validates the edited contacts and persists the current document. */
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

    /** Reads the document through the selected storage backend. */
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

    /** {@inheritDoc} */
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

    /** Chooses the initial list selection after loading contacts. */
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

    /** Loads the initial document when the application view is initialized. */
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

    /**
     * Replaces the displayed collection with the loaded contact data.
     *
     * @param replacements replacements in declaration order
     */
    private void replaceContacts(List<Contact> replacements) {
        contacts().setAll(replacements);
        contactList.getSelectionModel().clearSelection();
        Contact selected = contacts().isEmpty() ? null : contacts().getFirst();
        selectedContactAttribute.setValue(selected);
        if (selected != null) {
            contactList.getSelectionModel().select(selected);
        }
    }

    /**
     * Finds a phone entry requiring correction before the document can be saved.
     *
     * @return a phone entry requiring correction before the document can be saved
     */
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

    /**
     * Displays the editor associated with the selected contact.
     *
     * @param selected entry or state selected by the caller
     */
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
            LoadedView loaded = ViewLoader.loadWithDependencies(
                    ContactBookController.class.getResource("ContactDetails.fxml"),
                    selected,
                    ContactBookViews.dependencies(storage),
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

    /**
     * Refreshes list presentation when the contact name changes.
     *
     * @param loaded contact records restored from persistence
     */
    private void observeName(LoadedView loaded) {
        detailNameAttribute = attribute(loaded.getViewModel(), "name");
        detailNameListener = (observable, oldValue, newValue) -> contactList.refresh();
        detailNameAttribute.addListener(detailNameListener);
    }

    /** Releases the editor for the previously selected contact. */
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

    /** Updates list subscriptions when the set of contacts changes. */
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

    /** Updates validation subscriptions for the current phone entries. */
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

    /** Shows validation feedback collected from the edited phone entries. */
    private void updatePhoneValidationSummary() {
        long invalid = phoneValidationListeners.keySet().stream()
                .filter(number -> !number.validationError().isBlank())
                .count();
        phoneValidationSummary.setText(invalid == 0
                ? "Alle Telefonnummern sind gültig."
                : "Telefonnummern prüfen: " + invalid + (invalid == 1 ? " Eintrag ungültig." : " Einträge ungültig."));
    }

    /**
     * Obtains the selected contact's phone entries.
     *
     * @param contact contact being edited
     * @return ordered phone entries belonging to the contact
     */
    @SuppressWarnings("unchecked")
    private static ObservableList<PhoneNumber> phoneNumbers(Contact contact) {
        return (ObservableList<PhoneNumber>) contact.getPhoneNumbers();
    }

    /**
     * Resolves a model attribute used by the contact-book bindings.
     *
     * @param name name used for lookup or display
     * @return model attribute or XML attribute addressed by the operation
     */
    @SuppressWarnings("unchecked")
    private Property<Object> attribute(String name) {
        return (Property<Object>) viewModel.property(name);
    }

    /**
     * Resolves a model attribute used by the contact-book bindings.
     *
     * @param viewModel view model supplying observable attributes and commands
     * @param name name used for lookup or display
     * @return model attribute or XML attribute addressed by the operation
     */
    @SuppressWarnings("unchecked")
    private static Property<Object> attribute(ViewModel viewModel, String name) {
        return (Property<Object>) viewModel.property(name);
    }

    /**
     * Obtains the observable contact collection used by the list.
     *
     * @return ordered contacts in the current document
     */
    @SuppressWarnings("unchecked")
    private ObservableList<Contact> contacts() {
        return (ObservableList<Contact>) viewModel.property("contacts").getValue();
    }

    /**
     * Computes the text displayed for a contact in the list.
     *
     * @param contact contact being edited
     * @return the text displayed for a contact in the list
     */
    private static String displayName(Contact contact) {
        return contact.getName().isBlank() ? "(Ohne Namen)" : contact.getName();
    }
}
