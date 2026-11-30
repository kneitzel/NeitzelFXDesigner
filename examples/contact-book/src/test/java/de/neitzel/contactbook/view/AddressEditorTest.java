package de.neitzel.contactbook.view;

import de.neitzel.contactbook.ContactBookViews;
import de.neitzel.contactbook.ContactBookApp;
import de.neitzel.contactbook.model.Address;
import de.neitzel.contactbook.model.Contact;
import de.neitzel.contactbook.model.ContactBook;
import de.neitzel.contactbook.storage.ContactBookStorage;
import de.neitzel.fx.test.FxFixture;
import de.neitzel.fx.test.FxTest;
import de.neitzel.fx.view.LoadedView;
import de.neitzel.injection.ApplicationContext;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies address editor behavior. */
@FxTest
class AddressEditorTest {

    /** Creates the AddressEditorTest fixture. */
    AddressEditorTest() {}

    /**
     * Verifies that real component displays and writes every address field as text.
     *
     * @param fx test fixture that owns the JavaFX stage and dispatches UI operations
     * @throws Exception if the fixture cannot be prepared or executed
     */
    @Test
    void realComponentDisplaysAndWritesEveryAddressFieldAsText(FxFixture fx) throws Exception {
        ContactBook book = ContactBookApp.sample();
        LoadedView view = load(fx, book);
        fx.await("initial address details", () -> addressEditors(fx, view).size() == 2);
        Contact contact = book.getContacts().getFirst();
        Address address = contact.getAddresses().getFirst();

        fx.run(() -> {
            AddressEditor editor = addressEditors(view).getFirst();
            assertEquals("12 Analytical Engine Way", field(editor, "streetField").getText());
            assertEquals("4B", field(editor, "houseNumberField").getText());
            assertEquals("00123", field(editor, "postalCodeField").getText());
            assertEquals("London", field(editor, "cityField").getText());
            assertEquals("Vereinigtes Königreich", field(editor, "countryField").getText());
            assertEquals("Hinterhaus", field(editor, "additionalInfoField").getText());

            field(editor, "streetField").setText("Neue Straße");
            field(editor, "houseNumberField").setText("7A");
            field(editor, "postalCodeField").setText("00456");
            field(editor, "cityField").setText("Neustadt");
            field(editor, "countryField").setText("Deutschland");
            field(editor, "additionalInfoField").setText("Hinterhaus links");

            assertEquals("Neue Straße", address.getStreet());
            assertEquals("7A", address.getHouseNumber());
            assertEquals("00456", address.getPostalCode());
            assertEquals("Neustadt", address.getCity());
            assertEquals("Deutschland", address.getCountry());
            assertEquals("Hinterhaus links", address.getAdditionalInfo());
            assertEquals("Musterstraße", book.getContacts().getFirst().getAddresses().get(1).getStreet());
        });
    }

    /**
     * Verifies that address rows can be added removed individually and detach after removal.
     *
     * @param fx test fixture that owns the JavaFX stage and dispatches UI operations
     * @throws Exception if the fixture cannot be prepared or executed
     */
    @Test
    void addressRowsCanBeAddedRemovedIndividuallyAndDetachAfterRemoval(FxFixture fx) throws Exception {
        ContactBook book = ContactBookApp.sample();
        LoadedView view = load(fx, book);
        fx.await("initial address details", () -> addressEditors(fx, view).size() == 2);
        Contact contact = book.getContacts().getFirst();
        Address removed = contact.getAddresses().getFirst();
        Address kept = contact.getAddresses().get(1);

        fx.run(() -> {
            AddressEditor removedEditor = addressEditors(view).getFirst();
            TextField removedField = field(removedEditor, "streetField");
            ((Button) removedEditor.lookup("#removeAddressButton")).fire();
            assertEquals(List.of(kept), contact.getAddresses());
            assertEquals(1, addressEditors(view).size());
            removedField.setText("Detached edit");
            assertEquals("12 Analytical Engine Way", removed.getStreet());

            addAddressButton(view).fire();
            assertEquals(2, contact.getAddresses().size());
            assertEquals(2, addressEditors(view).size());
            Address added = contact.getAddresses().getLast();
            AddressEditor addedEditor = addressEditors(view).getLast();
            assertEquals("", field(addedEditor, "postalCodeField").getText());
            field(addedEditor, "postalCodeField").setText("00007");
            assertEquals("00007", added.getPostalCode());

            ((Button) addedEditor.lookup("#removeAddressButton")).fire();
            assertEquals(List.of(kept), contact.getAddresses());
            ((Button) addressEditors(view).getFirst().lookup("#removeAddressButton")).fire();
            assertTrue(contact.getAddresses().isEmpty());
            assertTrue(addressEditors(view).isEmpty());
            assertFalse(addressEditors(view).contains(removedEditor));
        });
    }

    /**
     * Verifies that selecting another contact loads its addresses and detaches the previous view.
     *
     * @param fx test fixture that owns the JavaFX stage and dispatches UI operations
     * @throws Exception if the fixture cannot be prepared or executed
     */
    @Test
    void selectingAnotherContactLoadsItsAddressesAndDetachesThePreviousView(FxFixture fx) throws Exception {
        ContactBook book = ContactBookApp.sample();
        LoadedView view = load(fx, book);
        fx.await("initial address details", () -> addressEditors(fx, view).size() == 2);
        Contact ada = book.getContacts().getFirst();
        Contact grace = book.getContacts().get(1);
        TextField oldField = fx.call(() -> field(addressEditors(view).getFirst(), "streetField"));

        fx.run(() -> {
            ((ListView<?>) view.getRoot().lookup("#contactList")).getSelectionModel().select(1);
            assertSame(grace, book.getSelectedContact());
            assertEquals(1, addressEditors(view).size());
            assertEquals("1600 Amphitheatre Parkway", field(addressEditors(view).getFirst(), "streetField").getText());
            oldField.setText("Detached contact edit");
            assertEquals("12 Analytical Engine Way", ada.getAddresses().getFirst().getStreet());
            assertEquals("1600 Amphitheatre Parkway", grace.getAddresses().getFirst().getStreet());
        });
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
     * Collects the address editors attached to the current view.
     *
     * @param fx test fixture that owns the JavaFX stage and dispatches UI operations
     * @param view view being displayed or edited
     * @return the address editors attached to the current view
     */
    private static List<AddressEditor> addressEditors(FxFixture fx, LoadedView view) {
        try {
            return fx.call(() -> addressEditors(view));
        } catch (Exception failure) {
            throw new IllegalStateException(failure);
        }
    }

    /**
     * Collects the address editors attached to the current view.
     *
     * @param view view being displayed or edited
     * @return the address editors attached to the current view
     */
    private static List<AddressEditor> addressEditors(LoadedView view) {
        VBox pane = (VBox) view.getRoot().lookup("#addressPane");
        return pane.getChildren().stream().map(AddressEditor.class::cast).toList();
    }

    /**
     * Finds the named input or member used by the fixture.
     *
     * @param editor editor receiving the operation
     * @param id identifier used to locate the requested entry
     * @return field selected for the current inspection
     */
    private static TextField field(AddressEditor editor, String id) {
        return (TextField) editor.lookup("#" + id);
    }

    /**
     * Finds the action for adding an address to the selected contact.
     *
     * @param view view being displayed or edited
     * @return the action for adding an address to the selected contact
     */
    private static Button addAddressButton(LoadedView view) {
        return (Button) view.getRoot().lookup("#addAddressButton");
    }
}