package de.neitzel.contactbook.view;

import de.neitzel.contactbook.ContactBookViews;
import de.neitzel.contactbook.ContactBookApp;
import de.neitzel.contactbook.model.Contact;
import de.neitzel.contactbook.model.ContactBook;
import de.neitzel.contactbook.storage.ContactBookStorage;
import de.neitzel.fx.test.FxFixture;
import de.neitzel.fx.test.FxTest;
import de.neitzel.fx.view.LoadedView;
import de.neitzel.injection.ApplicationContext;
import javafx.scene.control.Button;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.Parent;
import javafx.scene.Scene;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies contact book loads behavior. */
@FxTest
class ContactBookLoadsTest {

    /** Creates the ContactBookLoadsTest fixture. */
    ContactBookLoadsTest() {}

    /**
     * Verifies that real views bind names and detach the previous selection.
     *
     * @param fx test fixture that owns the JavaFX stage and dispatches UI operations
     * @throws Exception if the fixture cannot be prepared or executed
     */
    @Test
    void realViewsBindNamesAndDetachThePreviousSelection(FxFixture fx) throws Exception {
        ContactBook book = ContactBookApp.sample();
        LoadedView view = load(fx, book);
        Contact ada = book.getContacts().getFirst();
        Contact grace = book.getContacts().get(1);

        fx.await("initial contact details", () -> hasNameField(fx, view));
        fx.run(() -> {
            ListView<?> list = list(view);
            assertEquals(2, list.getItems().size());
            assertSame(ada, list.getSelectionModel().getSelectedItem());
            assertEquals("Ada Lovelace", nameField(view).getText());
            nameField(view).setText("Ada Byron");
            assertEquals("Ada Byron", ada.getName());

            list.getSelectionModel().select(1);
            assertEquals(grace, book.getSelectedContact());
            assertEquals("Grace Hopper", nameField(view).getText());
            nameField(view).setText("Grace Murray Hopper");
            assertEquals("Grace Murray Hopper", grace.getName());
            assertEquals("Ada Byron", ada.getName());

            TextField removedField = nameField(view);
            list.getSelectionModel().clearSelection();
            assertNull(book.getSelectedContact());
            assertTrue(view.getRoot().lookup("#emptyState").isVisible());
            assertTrue(view.getRoot().lookup("#nameField") == null);
            removedField.setText("Detached edit");
            assertEquals("Grace Murray Hopper", grace.getName());
        });
    }

    /**
     * Verifies that users can add select rename and delete contacts.
     *
     * @param fx test fixture that owns the JavaFX stage and dispatches UI operations
     * @throws Exception if the fixture cannot be prepared or executed
     */
    @Test
    void usersCanAddSelectRenameAndDeleteContacts(FxFixture fx) throws Exception {
        ContactBook book = ContactBookApp.sample();
        LoadedView view = load(fx, book);
        fx.await("initial contact details", () -> hasNameField(fx, view));

        fx.run(() -> addButton(view).fire());
        assertEquals(3, book.getContacts().size());
        Contact added = book.getSelectedContact();
        assertTrue(book.getContacts().contains(added));
        fx.run(() -> nameField(view).setText("New contact"));
        assertEquals("New contact", added.getName());

        fx.run(() -> deleteButton(view).fire());
        assertFalse(book.getContacts().contains(added));
        assertEquals(2, book.getContacts().size());
        assertTrue(book.getSelectedContact() == null || book.getContacts().contains(book.getSelectedContact()));
        assertEquals(book.getSelectedContact() == null, deleteButton(view).isDisabled());

        fx.run(() -> list(view).getSelectionModel().clearSelection());
        fx.run(() -> deleteButton(view).fire());
        assertEquals(2, book.getContacts().size());
        assertNull(book.getSelectedContact());
        assertTrue(deleteButton(view).isDisabled());
    }

    /**
     * Loads the view or test fixture for the current scenario.
     *
     * @param fx test fixture that owns the JavaFX stage and dispatches UI operations
     * @param book contact book displayed or persisted
     * @return loaded loaded view
     * @throws Exception if the fixture cannot be prepared or executed
     */
    private static LoadedView load(FxFixture fx, ContactBook book) throws Exception {
        ApplicationContext context = new ApplicationContext(ContactBookApp.class);
        context.getComponent(ContactBookStorage.class).useSnapshot();
        LoadedView view = fx.loadWithDependencies(ContactBookController.class.getResource("ContactBook.fxml"),
                book, ContactBookViews.dependencies(context));
        fx.run(() -> {
            new Scene((Parent) view.getRoot());
            view.getRoot().applyCss();
        });
        return view;
    }

    /**
     * Checks whether the loaded contact view exposes its name editor.
     *
     * @param fx test fixture that owns the JavaFX stage and dispatches UI operations
     * @param view view being displayed or edited
     * @return whether name field is present
     */
    private static boolean hasNameField(FxFixture fx, LoadedView view) {
        try {
            return fx.call(() -> view.getRoot().lookup("#nameField") instanceof TextField);
        } catch (Exception failure) {
            throw new IllegalStateException(failure);
        }
    }

    /**
     * Finds the contact list in the loaded scene.
     *
     * @param view view being displayed or edited
     * @return the contact list in the loaded scene
     */
    private static ListView<?> list(LoadedView view) {
        return (ListView<?>) view.getRoot().lookup("#contactList");
    }

    /**
     * Finds the text field bound to the contact name.
     *
     * @param view view being displayed or edited
     * @return the text field bound to the contact name
     */
    private static TextField nameField(LoadedView view) {
        return (TextField) view.getRoot().lookup("#nameField");
    }

    /**
     * Finds the action for adding a contact.
     *
     * @param view view being displayed or edited
     * @return the action for adding a contact
     */
    private static Button addButton(LoadedView view) {
        return (Button) view.getRoot().lookup("#addContactButton");
    }

    /**
     * Finds the action for deleting the selected contact.
     *
     * @param view view being displayed or edited
     * @return the action for deleting the selected contact
     */
    private static Button deleteButton(LoadedView view) {
        return (Button) view.getRoot().lookup("#deleteContactButton");
    }
}