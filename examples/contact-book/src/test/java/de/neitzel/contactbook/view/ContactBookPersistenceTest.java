package de.neitzel.contactbook.view;

import de.neitzel.contactbook.ContactBookApp;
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
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@FxTest
class ContactBookPersistenceTest {

    @TempDir
    Path directory;

    @Test
    void missingFileStartsEmptyAndSaveThenLoadRestoresTheWholeBook(FxFixture fx) throws Exception {
        Path file = directory.resolve("contacts.json");
        ContactBook initial = new ContactBook();
        LoadedView emptyView = load(fx, initial, file);
        fx.run(() -> {
            assertTrue(((ListView<?>) emptyView.getRoot().lookup("#contactList")).getItems().isEmpty());
            assertTrue(emptyView.getRoot().lookup("#emptyState").isVisible());
            assertTrue(label(emptyView, "storageStatus").getText().contains("Noch keine gespeicherte Datei"));
        });

        ContactBook source = ContactBookApp.sample();
        Contact grace = source.getContacts().getLast();
        grace.setPhoneNumbers(List.of());
        grace.setAddresses(List.of());
        LoadedView sourceView = load(fx, source, file);
        fx.await("contact details for saving", () -> hasNameField(fx, sourceView));
        fx.run(() -> {
            nameField(sourceView).setText("Ada Byron");
            ((Button) sourceView.getRoot().lookup("#saveContactBookButton")).fire();
            assertTrue(label(sourceView, "storageStatus").getText().contains("Kontaktbuch gespeichert"));
        });
        assertTrue(Files.readString(file, StandardCharsets.UTF_8).contains("Ada Byron"));

        ContactBook restored = new ContactBook();
        LoadedView restoredView = load(fx, restored, file);
        fx.await("restored contact details", () -> hasNameField(fx, restoredView));
        fx.run(() -> {
            assertEquals(2, restored.getContacts().size());
            assertEquals("Ada Byron", restored.getContacts().getFirst().getName());
            assertEquals(2, restored.getContacts().getFirst().getPhoneNumbers().size());
            assertEquals(2, restored.getContacts().getFirst().getAddresses().size());
            assertEquals("00123", restored.getContacts().getFirst().getAddresses().getFirst().getPostalCode());
            assertTrue(restored.getContacts().get(1).getPhoneNumbers().isEmpty());
            assertTrue(restored.getContacts().get(1).getAddresses().isEmpty());

            nameField(restoredView).setText("Ungespeicherte Änderung");
            ((Button) restoredView.getRoot().lookup("#loadContactBookButton")).fire();
            assertEquals("Ada Byron", restored.getContacts().getFirst().getName());
            assertSame(restored.getContacts().getFirst(), restored.getSelectedContact());
        });
    }

    @Test
    void invalidLoadKeepsTheOpenedContactBookUnchanged(FxFixture fx) throws Exception {
        Path file = directory.resolve("contacts.json");
        ContactBook book = ContactBookApp.sample();
        LoadedView view = load(fx, book, file);
        fx.await("contact details", () -> hasNameField(fx, view));
        fx.run(() -> ((Button) view.getRoot().lookup("#saveContactBookButton")).fire());
        Contact firstContact = book.getContacts().getFirst();
        String oldName = firstContact.getName();
        Files.writeString(file, "{invalid", StandardCharsets.UTF_8);

        fx.run(() -> ((Button) view.getRoot().lookup("#loadContactBookButton")).fire());

        assertSame(firstContact, book.getContacts().getFirst());
        assertEquals(oldName, firstContact.getName());
        assertTrue(fx.call(() -> label(view, "storageStatus").getText())
                .contains("Kontaktbuch konnte nicht geladen werden"));
    }

    @Test
    void writeFailureIsShownWithoutReplacingAnExistingTarget(FxFixture fx) throws Exception {
        Path file = directory.resolve("contacts.json");
        Files.createDirectory(file);
        Path marker = file.resolve("keep.txt");
        Files.writeString(marker, "untouched", StandardCharsets.UTF_8);
        LoadedView view = load(fx, ContactBookApp.sample(), file);
        fx.await("contact details", () -> hasNameField(fx, view));

        fx.run(() -> ((Button) view.getRoot().lookup("#saveContactBookButton")).fire());

        assertTrue(fx.call(() -> label(view, "storageStatus").getText())
                .contains("Kontaktbuch konnte nicht gespeichert werden"));
        assertTrue(Files.isDirectory(file));
        assertEquals("untouched", Files.readString(marker, StandardCharsets.UTF_8));
    }

    @Test
    void invalidDraftOnAnotherContactBlocksSavingUntilCorrected(FxFixture fx) throws Exception {
        Path file = directory.resolve("contacts.json");
        ContactBook book = ContactBookApp.sample();
        LoadedView view = load(fx, book, file);
        fx.await("initial contact details", () -> phoneEditorCount(fx, view) == 2);

        fx.run(() -> ((ListView<?>) view.getRoot().lookup("#contactList")).getSelectionModel().select(1));
        fx.await("second contact phone editor", () -> phoneEditorCount(fx, view) == 1);
        fx.run(() -> ((Button) view.getRoot().lookup("#addPhoneNumberButton")).fire());
        fx.await("new phone editor", () -> phoneEditorCount(fx, view) == 2);
        fx.run(() -> ((TextField) phoneEditors(view).getLast().lookup("#nationalNumberField")).setText("12"));

        fx.run(() -> {
            ((ListView<?>) view.getRoot().lookup("#contactList")).getSelectionModel().select(0);
            ((Button) view.getRoot().lookup("#saveContactBookButton")).fire();
            assertTrue(label(view, "storageStatus").getText().contains("Telefonnummer von Grace Hopper ist ungültig"));
        });
        assertFalse(Files.exists(file));

        fx.run(() -> ((ListView<?>) view.getRoot().lookup("#contactList")).getSelectionModel().select(1));
        fx.await("return to invalid draft", () -> phoneEditorCount(fx, view) == 2);
        fx.run(() -> ((TextField) phoneEditors(view).getLast().lookup("#nationalNumberField")).setText("12345678"));
        fx.run(() -> {
            ((ListView<?>) view.getRoot().lookup("#contactList")).getSelectionModel().select(0);
            ((Button) view.getRoot().lookup("#saveContactBookButton")).fire();
        });

        assertTrue(Files.exists(file));
        assertTrue(fx.call(() -> label(view, "storageStatus").getText()).contains("Kontaktbuch gespeichert"));
    }

    private LoadedView load(FxFixture fx, ContactBook book, Path file) throws Exception {
        ApplicationContext context = new ApplicationContext(ContactBookApp.class);
        context.getComponent(ContactBookStorage.class).useFile(file);
        LoadedView view = fx.load(ContactBookController.class.getResource("ContactBook.fxml"), book, context);
        fx.run(() -> {
            new Scene((Parent) view.getRoot());
            view.getRoot().applyCss();
        });
        return view;
    }

    private static boolean hasNameField(FxFixture fx, LoadedView view) {
        try {
            return fx.call(() -> view.getRoot().lookup("#nameField") instanceof TextField);
        } catch (Exception failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static int phoneEditorCount(FxFixture fx, LoadedView view) {
        try {
            return fx.call(() -> phoneEditors(view).size());
        } catch (Exception failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static List<PhoneNumberEditor> phoneEditors(LoadedView view) {
        VBox pane = (VBox) view.getRoot().lookup("#phonePane");
        return pane.getChildren().stream().map(PhoneNumberEditor.class::cast).toList();
    }

    private static TextField nameField(LoadedView view) {
        return (TextField) view.getRoot().lookup("#nameField");
    }

    private static javafx.scene.control.Label label(LoadedView view, String id) {
        return (javafx.scene.control.Label) view.getRoot().lookup("#" + id);
    }
}