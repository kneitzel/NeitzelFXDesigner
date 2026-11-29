package de.neitzel.contactbook.preview;

import de.neitzel.fx.view.ViewDependencies;
import de.neitzel.contactbook.model.ContactBook;
import de.neitzel.contactbook.view.ContactBookController;
import de.neitzel.fx.test.FxFixture;
import de.neitzel.fx.test.FxTest;
import de.neitzel.fx.view.LoadedView;
import de.neitzel.fxdesigner.preview.PreviewSession;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

/** Verifies contact book preview provider behavior. */
@FxTest
class ContactBookPreviewProviderTest {

    /**
     * Verifies that every preview starts with fresh contact models.
     *
     * @param fx test fixture that owns the JavaFX stage and dispatches UI operations
     * @throws Exception if one of the fixture's preview sessions cannot load its model or context
     */
    @Test
    void everyPreviewStartsWithFreshContactModels(FxFixture fx) throws Exception {
        ContactBookPreviewProvider provider = new ContactBookPreviewProvider();
        var first = provider.open("contact-book");
        var second = provider.open("contact-book");
        LoadedView view = load(fx, first);
        LoadedView secondView = load(fx, second);

        assertNotSame(first.model(), second.model());
        assertNotSame(first.model().getContacts().getFirst(), second.model().getContacts().getFirst());
        assertNotSame(first.context(), second.context());
        fx.await("preview contact details", () -> hasNameField(fx, view));
        fx.await("second preview contact details", () -> hasNameField(fx, secondView));
        fx.run(() -> {
            ((TextField) view.getRoot().lookup("#nameField")).setText("Preview-only name");
            ((Button) view.getRoot().lookup("#saveContactBookButton")).fire();
            ((TextField) view.getRoot().lookup("#nameField")).setText("Not yet saved");
            ((Button) view.getRoot().lookup("#loadContactBookButton")).fire();
            ((TextField) secondView.getRoot().lookup("#nameField")).setText("Unabhängige Session");
            ((Button) secondView.getRoot().lookup("#loadContactBookButton")).fire();
        });
        assertEquals("Preview-only name", first.model().getContacts().getFirst().getName());
        assertEquals("Unabhängige Session", second.model().getSelectedContact().getName());
        assertEquals("Preview-only name", first.model().getSelectedContact().getName());
        assertSame(first.model().getContacts().getFirst(), first.model().getSelectedContact());

        var restarted = provider.open("contact-book");
        LoadedView restartedView = load(fx, restarted);
        fx.await("restarted preview contact details", () -> hasNameField(fx, restartedView));
        assertEquals("Ada Lovelace", restarted.model().getContacts().getFirst().getName());

        first.close();
        second.close();
        restarted.close();
    }

    /**
     * Loads the contact-book preview with the selected example context.
     *
     * @param fx test fixture that owns the JavaFX stage and dispatches UI operations
     * @param session session associated with this operation
     * @return loaded loaded view
     * @throws Exception if the fixture loader cannot construct the contact-book view using the selected provider
     */
    private static LoadedView load(FxFixture fx,
                                   PreviewSession<ContactBook, ViewDependencies> session) throws Exception {
        LoadedView view = fx.loadWithDependencies(ContactBookController.class.getResource("ContactBook.fxml"),
                session.model(), session.context());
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
}