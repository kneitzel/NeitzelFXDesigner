package de.neitzel.contactbook.view;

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

@FxTest
class PhoneNumberEditorTest {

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

    @Test
    void anObservedCanonicalValueUpdatesBothControlsWithoutPublishingAnIntermediateValue(FxFixture fx)
            throws Exception {
        PhoneNumber phone = new PhoneNumber("+49 301234567");
        ApplicationContext context = new ApplicationContext(ContactBookApp.class);
        ViewModelContext models = new ViewModelContext();
        LoadedView loaded = fx.call(() -> ViewLoader.loadComponent(PhoneNumberEditor.class, phone, context, models));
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

    @Test
    void standaloneEditorShowsTheSupportedFlaggedCountryChoices(FxFixture fx) throws Exception {
        PhoneNumber phone = new PhoneNumber("+49 301234567");
        ApplicationContext context = new ApplicationContext(ContactBookApp.class);
        ViewModelContext models = new ViewModelContext();
        LoadedView loaded = fx.call(() -> ViewLoader.loadComponent(PhoneNumberEditor.class, phone, context, models));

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

    @Test
    void canonicalValueIsNotReformattedByRemovingItsNationalPrefixAgain(FxFixture fx) throws Exception {
        PhoneNumber phone = new PhoneNumber("+49 03012345");
        ApplicationContext context = new ApplicationContext(ContactBookApp.class);
        ViewModelContext models = new ViewModelContext();
        LoadedView loaded = fx.call(() -> ViewLoader.loadComponent(PhoneNumberEditor.class, phone, context, models));

        fx.run(() -> {
            PhoneNumberEditor editor = (PhoneNumberEditor) loaded.getRoot();
            assertEquals("03012345", numberField(editor).getText());
            assertTrue(errorLabel(editor).getText().contains("Amtsnull"));
            assertEquals("+49 03012345", phone.getValue());
            loaded.close();
            models.close();
        });
    }

    private static LoadedView load(FxFixture fx, ContactBook book) throws Exception {
        ApplicationContext context = new ApplicationContext(ContactBookApp.class);
        context.getComponent(ContactBookStorage.class).useSnapshot();
        LoadedView view = fx.load(ContactBookController.class.getResource("ContactBook.fxml"),
                book, context);
        fx.run(() -> {
            new Scene((Parent) view.getRoot());
            view.getRoot().applyCss();
        });
        return view;
    }

    private static boolean hasPhonePane(FxFixture fx, LoadedView view) {
        try {
            return fx.call(() -> view.getRoot().lookup("#phonePane") instanceof VBox);
        } catch (Exception failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static VBox phonePane(LoadedView view) {
        return (VBox) view.getRoot().lookup("#phonePane");
    }

    private static ListView<?> contacts(LoadedView view) {
        return (ListView<?>) view.getRoot().lookup("#contactList");
    }

    private static TextField numberField(PhoneNumberEditor editor) {
        return (TextField) editor.lookup("#nationalNumberField");
    }

    @SuppressWarnings("unchecked")
    private static ComboBox<PhoneCountry> countryChoice(PhoneNumberEditor editor) {
        return (ComboBox<PhoneCountry>) editor.lookup("#countryChoice");
    }

    private static PhoneCountry selectedCountry(PhoneNumberEditor editor) {
        return (PhoneCountry) countryChoice(editor).getValue();
    }

    private static Label errorLabel(PhoneNumberEditor editor) {
        return (Label) editor.lookup("#validationLabel");
    }

    private static Label summary(LoadedView view) {
        return (Label) view.getRoot().lookup("#phoneValidationSummary");
    }

    private static Button addPhoneButton(LoadedView view) {
        return (Button) view.getRoot().lookup("#addPhoneNumberButton");
    }

    private static Button removeButton(PhoneNumberEditor editor) {
        return (Button) editor.lookup("#removePhoneNumberButton");
    }
}