package de.neitzel.contactbook.preview;

import de.neitzel.contactbook.view.ContactBookController;
import de.neitzel.fx.test.FxFixture;
import de.neitzel.fx.test.FxTest;
import de.neitzel.fx.view.LoadedView;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;

@FxTest
class ContactBookPreviewProviderTest {

    @Test
    void everyPreviewStartsWithFreshContactModels(FxFixture fx) throws Exception {
        ContactBookPreviewProvider provider = new ContactBookPreviewProvider();
        var first = provider.open("contact-book");
        var second = provider.open("contact-book");
        LoadedView view = fx.load(ContactBookController.class.getResource("ContactBook.fxml"),
                first.model(), first.context());

        assertNotSame(first.model(), second.model());
        assertNotSame(first.model().getContacts().getFirst(), second.model().getContacts().getFirst());
        assertNotSame(first.context(), second.context());
        fx.await("preview contact details", () -> hasNameField(fx, view));
        fx.run(() -> ((TextField) view.getRoot().lookup("#nameField")).setText("Preview-only name"));
        assertEquals("Preview-only name", first.model().getSelectedContact().getName());
        assertEquals("Ada Lovelace", second.model().getSelectedContact().getName());

        first.close();
        second.close();
    }

    private static boolean hasNameField(FxFixture fx, LoadedView view) {
        try {
            return fx.call(() -> view.getRoot().lookup("#nameField") instanceof TextField);
        } catch (Exception failure) {
            throw new IllegalStateException(failure);
        }
    }
}