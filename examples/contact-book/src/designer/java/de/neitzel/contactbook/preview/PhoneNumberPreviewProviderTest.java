package de.neitzel.contactbook.preview;

import de.neitzel.contactbook.model.PhoneNumber;
import de.neitzel.contactbook.view.PhoneNumberEditor;
import de.neitzel.fx.test.FxFixture;
import de.neitzel.fx.test.FxTest;
import de.neitzel.fx.view.LoadedView;
import de.neitzel.fx.view.ViewLoader;
import de.neitzel.fx.view.ViewModelContext;
import javafx.scene.control.Button;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;

/** Verifies phone number preview provider behavior. */
@FxTest
class PhoneNumberPreviewProviderTest {

    /**
     * Verifies that each standalone phone preview has fresh model and context.
     *
     * @param fx test fixture that owns the JavaFX stage and dispatches UI operations
     * @throws Exception if the phone example session cannot create or release its isolated preview state
     */
    @Test
    void eachStandalonePhonePreviewHasFreshModelAndContext(FxFixture fx) throws Exception {
        PhoneNumberPreviewProvider provider = new PhoneNumberPreviewProvider();
        var first = provider.open("phone-number");
        var second = provider.open("phone-number");
        ViewModelContext models = new ViewModelContext();
        LoadedView loaded = fx.call(() -> ViewLoader.loadComponentWithDependencies(
                PhoneNumberEditor.class, first.model(), first.context(), models));

        assertEquals(PhoneNumber.class, provider.modelType());
        assertNotSame(first.model(), second.model());
        assertNotSame(first.context(), second.context());
        fx.run(() -> {
            PhoneNumberEditor editor = (PhoneNumberEditor) loaded.getRoot();
            ((TextField) editor.lookup("#nationalNumberField")).setText("030 / 9876543");
            assertEquals("+49 309876543", first.model().getValue());
            assertEquals("+49 301234567", second.model().getValue());
            assertFalse(((Button) editor.lookup("#removePhoneNumberButton")).isManaged());
        });

        fx.run(() -> {
            loaded.close();
            models.close();
        });
        first.close();
        second.close();
    }
}