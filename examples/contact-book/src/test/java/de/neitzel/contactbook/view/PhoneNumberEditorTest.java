package de.neitzel.contactbook.view;

import de.neitzel.contactbook.ContactBookViews;
import de.neitzel.contactbook.ContactBookApp;
import de.neitzel.contactbook.model.Contact;
import de.neitzel.contactbook.model.ContactBook;
import de.neitzel.contactbook.model.PhoneCountry;
import de.neitzel.contactbook.model.PhoneNumber;
import de.neitzel.contactbook.storage.ContactBookStorage;
import de.neitzel.fx.test.FxFixture;
import de.neitzel.fx.test.FxTest;
import de.neitzel.fx.view.LoadedView;
import de.neitzel.fx.view.ViewLoader;
import de.neitzel.fx.view.ViewModelContext;
import de.neitzel.injection.ApplicationContext;
import javafx.beans.property.Property;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies phone number editor behavior. */
@FxTest
class PhoneNumberEditorTest {

    /** Creates the PhoneNumberEditorTest fixture. */
    PhoneNumberEditorTest() {}

    /**
     * Verifies that real details FXML repeats independent editors and normalizes national input.
     *
     * @param fx test fixture that owns the JavaFX stage and dispatches UI operations
     * @throws Exception if the fixture cannot be prepared or executed
     */
    @Test
    void realDetailsFxmlRepeatsIndependentEditorsAndNormalizesNationalInput(FxFixture fx) throws Exception {
        ContactBook book = ContactBookApp.sample();
        LoadedView view = load(fx, book);
        fx.await("contact phone editors", () -> hasPhonePane(fx, view));
        Contact ada = book.getContacts().getFirst();
        Contact grace = book.getContacts().get(1);

        fx.run(() -> {
            VBox pane = phonePane(view);
            assertEquals(2, pane.getChildren().size());
            PhoneNumberEditor first = (PhoneNumberEditor) pane.getChildren().getFirst();
            PhoneNumberEditor second = (PhoneNumberEditor) pane.getChildren().get(1);
            assertNotSame(first, second);
            assertSame(ada.getPhoneNumbers().getFirst(), first.getModel());
            assertSame(ada.getPhoneNumbers().get(1), second.getModel());
            assertEquals("AT", selectedCountry(second).isoCode());
            assertEquals("+49 301234567", ada.getPhoneNumbers().getFirst().getValue());
            assertEquals("301234567", numberField(first).getText());
            assertEquals("DE", selectedCountry(first).isoCode());
            assertEquals("🇩🇪 Deutschland (+49)", countryChoice(first).getConverter().toString(selectedCountry(first)));
            assertEquals(List.of("🇩🇪 Deutschland (+49)", "🇦🇹 Österreich (+43)", "🇨🇭 Schweiz (+41)"),
                    PhoneCountry.countries().stream().map(PhoneCountry::label).toList());

            numberField(first).setText("030 / 7654321");
            assertEquals("+49 307654321", ada.getPhoneNumbers().getFirst().getValue());
            assertEquals("+43 12345678", ada.getPhoneNumbers().get(1).getValue());

            countryChoice(second).setValue(PhoneCountry.countries().getLast());
            assertEquals("+41 12345678", ada.getPhoneNumbers().get(1).getValue());
            assertEquals("CH", selectedCountry(second).isoCode());
            numberField(second).setText("044 / 6681819");
            assertEquals("+41 446681819", ada.getPhoneNumbers().get(1).getValue(),
                    errorLabel(second).getText() + " / " + numberField(second).getText());
            assertEquals("+41 446681818", grace.getPhoneNumbers().getFirst().getValue());
        });
    }

    /**
     * Verifies that invalid draft survives contact switch and can be corrected.
     *
     * @param fx test fixture that owns the JavaFX stage and dispatches UI operations
     * @throws Exception if the fixture cannot be prepared or executed
     */
    @Test
    void invalidDraftSurvivesContactSwitchAndCanBeCorrected(FxFixture fx) throws Exception {
        ContactBook book = ContactBookApp.sample();
        LoadedView view = load(fx, book);
        fx.await("contact phone editors", () -> hasPhonePane(fx, view));
        Contact ada = book.getContacts().getFirst();
        PhoneNumber edited = ada.getPhoneNumbers().getFirst();

        fx.run(() -> {
            PhoneNumberEditor editor = (PhoneNumberEditor) phonePane(view).getChildren().getFirst();
            numberField(editor).setText("12x");
            assertEquals("+49 301234567", edited.getValue());
            assertFalse(errorLabel(editor).getText().isBlank());
            assertTrue(summary(view).getText().contains("1"), summary(view).getText());

            numberField(editor).setText("12");
            assertTrue(errorLabel(editor).getText().contains("zu kurz"));
            numberField(editor).setText("+41 446681818");
            assertEquals("DE", selectedCountry(editor).isoCode());
            assertTrue(errorLabel(editor).getText().contains("nur Ziffern"));
            numberField(editor).setText("");
            assertTrue(errorLabel(editor).getText().contains("Bitte gib"));
            numberField(editor).setText("12x");

            contacts(view).getSelectionModel().select(1);
            assertTrue(summary(view).getText().contains("1"));
            contacts(view).getSelectionModel().select(0);
            PhoneNumberEditor restored = (PhoneNumberEditor) phonePane(view).getChildren().getFirst();
            assertEquals("12x", numberField(restored).getText());
            assertFalse(errorLabel(restored).getText().isBlank());

            numberField(restored).setText("030 / 9876543");
            assertEquals("+49 309876543", edited.getValue());
            assertTrue(errorLabel(restored).getText().isBlank());
            assertTrue(summary(view).getText().contains("Alle Telefonnummern sind gültig"));
        });
    }

    /**
     * Verifies that an observed canonical value updates both controls without publishing an intermediate value.
     *
     * @param fx test fixture that owns the JavaFX stage and dispatches UI operations
     * @throws Exception if the fixture cannot be prepared or executed
     */
    @Test
    void anObservedCanonicalValueUpdatesBothControlsWithoutPublishingAnIntermediateValue(FxFixture fx)
            throws Exception {
        PhoneNumber phone = new PhoneNumber("+49 301234567");
        ApplicationContext context = new ApplicationContext(ContactBookApp.class);
        ViewModelContext models = new ViewModelContext();
        LoadedView loaded = fx.call(() -> ViewLoader.loadComponentWithDependencies(PhoneNumberEditor.class, phone, ContactBookViews.dependencies(context), models));
        List<Object> observed = new ArrayList<>();

        fx.run(() -> {
            PhoneNumberEditor editor = (PhoneNumberEditor) loaded.getRoot();
            @SuppressWarnings("unchecked")
            Property<Object> value = (Property<Object>) loaded.property("value");
            value.addListener((observable, oldValue, newValue) -> observed.add(newValue));
            value.setValue("+41 446681818");

            assertEquals("CH", selectedCountry(editor).isoCode());
            assertEquals("446681818", numberField(editor).getText());
            assertEquals(List.of("+41 446681818"), observed);
            assertTrue(errorLabel(editor).getText().isBlank());
            assertFalse(removeButton(editor).isVisible());
            assertFalse(removeButton(editor).isManaged());
        });

        fx.run(() -> {
            loaded.close();
            models.close();
        });
    }

    /**
     * Verifies that adding and removing a repeated phone keeps other rows independent.
     *
     * @param fx test fixture that owns the JavaFX stage and dispatches UI operations
     * @throws Exception if the fixture cannot be prepared or executed
     */
    @Test
    void addingAndRemovingARepeatedPhoneKeepsOtherRowsIndependent(FxFixture fx) throws Exception {
        ContactBook book = ContactBookApp.sample();
        LoadedView view = load(fx, book);
        fx.await("contact phone editors", () -> hasPhonePane(fx, view));
        Contact ada = book.getContacts().getFirst();

        fx.run(() -> {
            addPhoneButton(view).fire();
            assertEquals(3, ada.getPhoneNumbers().size());
            assertEquals(3, phonePane(view).getChildren().size());
            PhoneNumberEditor added = (PhoneNumberEditor) phonePane(view).getChildren().getLast();
            assertFalse(errorLabel(added).getText().isBlank());
            assertTrue(summary(view).getText().contains("1"));
            numberField(added).setText("5551234");
            assertEquals("+49 5551234", ada.getPhoneNumbers().getLast().getValue());
            assertTrue(summary(view).getText().contains("Alle Telefonnummern sind gültig"));

            addPhoneButton(view).fire();
            PhoneNumberEditor invalid = (PhoneNumberEditor) phonePane(view).getChildren().getLast();
            assertTrue(summary(view).getText().contains("1"));
            removeButton(invalid).fire();
            assertEquals(3, ada.getPhoneNumbers().size());
            assertTrue(summary(view).getText().contains("Alle Telefonnummern sind gültig"));

            PhoneNumberEditor first = (PhoneNumberEditor) phonePane(view).getChildren().getFirst();
            removeButton(first).fire();
            assertEquals(2, ada.getPhoneNumbers().size());
            assertEquals("+43 12345678", ada.getPhoneNumbers().getFirst().getValue());
            assertEquals("+49 5551234", ada.getPhoneNumbers().getLast().getValue());
        });
    }

    /**
     * Verifies that standalone editor shows the supported flagged country choices.
     *
     * @param fx test fixture that owns the JavaFX stage and dispatches UI operations
     * @throws Exception if the fixture cannot be prepared or executed
     */
    @Test
    void standaloneEditorShowsTheSupportedFlaggedCountryChoices(FxFixture fx) throws Exception {
        PhoneNumber phone = new PhoneNumber("+49 301234567");
        ApplicationContext context = new ApplicationContext(ContactBookApp.class);
        ViewModelContext models = new ViewModelContext();
        LoadedView loaded = fx.call(() -> ViewLoader.loadComponentWithDependencies(PhoneNumberEditor.class, phone, ContactBookViews.dependencies(context), models));

        fx.run(() -> {
            PhoneNumberEditor editor = (PhoneNumberEditor) loaded.getRoot();
            ComboBox<?> countries = (ComboBox<?>) editor.lookup("#countryChoice");
            assertEquals(3, countries.getItems().size());
            assertEquals("🇩🇪 Deutschland (+49)", PhoneCountry.countries().getFirst().label());
            assertEquals("🇦🇹 Österreich (+43)", PhoneCountry.countries().get(1).label());
            assertEquals("🇨🇭 Schweiz (+41)", PhoneCountry.countries().getLast().label());
            assertFalse(removeButton(editor).isVisible());
            assertNotNull(editor.lookup("#nationalNumberField"));
        });

        fx.run(() -> {
            loaded.close();
            models.close();
        });
    }

    /**
     * Verifies that canonical value is not reformatted by removing its national prefix again.
     *
     * @param fx test fixture that owns the JavaFX stage and dispatches UI operations
     * @throws Exception if the fixture cannot be prepared or executed
     */
    @Test
    void canonicalValueIsNotReformattedByRemovingItsNationalPrefixAgain(FxFixture fx) throws Exception {
        PhoneNumber phone = new PhoneNumber("+49 03012345");
        ApplicationContext context = new ApplicationContext(ContactBookApp.class);
        ViewModelContext models = new ViewModelContext();
        LoadedView loaded = fx.call(() -> ViewLoader.loadComponentWithDependencies(PhoneNumberEditor.class, phone, ContactBookViews.dependencies(context), models));

        fx.run(() -> {
            PhoneNumberEditor editor = (PhoneNumberEditor) loaded.getRoot();
            assertEquals("03012345", numberField(editor).getText());
            assertTrue(errorLabel(editor).getText().contains("Amtsnull"));
            assertEquals("+49 03012345", phone.getValue());
            loaded.close();
            models.close();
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
     * Checks whether the requested phone editor is present.
     *
     * @param fx test fixture that owns the JavaFX stage and dispatches UI operations
     * @param view view being displayed or edited
     * @return whether phone pane is present
     */
    private static boolean hasPhonePane(FxFixture fx, LoadedView view) {
        try {
            return fx.call(() -> view.getRoot().lookup("#phonePane") instanceof VBox);
        } catch (Exception failure) {
            throw new IllegalStateException(failure);
        }
    }

    /**
     * Locates the phone editor associated with the entry.
     *
     * @param view view being displayed or edited
     * @return the phone editor associated with the entry
     */
    private static VBox phonePane(LoadedView view) {
        return (VBox) view.getRoot().lookup("#phonePane");
    }

    /**
     * Obtains the observable contacts used by the fixture.
     *
     * @param view view being displayed or edited
     * @return ordered contacts in the current document
     */
    private static ListView<?> contacts(LoadedView view) {
        return (ListView<?>) view.getRoot().lookup("#contactList");
    }

    /**
     * Finds the input for the national phone number.
     *
     * @param editor editor receiving the operation
     * @return the input for the national phone number
     */
    private static TextField numberField(PhoneNumberEditor editor) {
        return (TextField) editor.lookup("#nationalNumberField");
    }

    /**
     * Finds the country selector in the phone editor.
     *
     * @param editor editor receiving the operation
     * @return the country selector in the phone editor
     */
    @SuppressWarnings("unchecked")
    private static ComboBox<PhoneCountry> countryChoice(PhoneNumberEditor editor) {
        return (ComboBox<PhoneCountry>) editor.lookup("#countryChoice");
    }

    /**
     * Reads the country currently selected in the phone editor.
     *
     * @param editor editor receiving the operation
     * @return the country currently selected in the phone editor
     */
    private static PhoneCountry selectedCountry(PhoneNumberEditor editor) {
        return (PhoneCountry) countryChoice(editor).getValue();
    }

    /**
     * Finds the label displaying phone validation feedback.
     *
     * @param editor editor receiving the operation
     * @return the label displaying phone validation feedback
     */
    private static Label errorLabel(PhoneNumberEditor editor) {
        return (Label) editor.lookup("#validationLabel");
    }

    /**
     * Reads the validation summary displayed for the edited contact.
     *
     * @param view view being displayed or edited
     * @return the validation summary displayed for the edited contact
     */
    private static Label summary(LoadedView view) {
        return (Label) view.getRoot().lookup("#phoneValidationSummary");
    }

    /**
     * Finds the action for adding a phone entry.
     *
     * @param view view being displayed or edited
     * @return the action for adding a phone entry
     */
    private static Button addPhoneButton(LoadedView view) {
        return (Button) view.getRoot().lookup("#addPhoneNumberButton");
    }

    /**
     * Finds the removal action associated with the current item.
     *
     * @param editor editor receiving the operation
     * @return the removal action associated with the current item
     */
    private static Button removeButton(PhoneNumberEditor editor) {
        return (Button) editor.lookup("#removePhoneNumberButton");
    }
}