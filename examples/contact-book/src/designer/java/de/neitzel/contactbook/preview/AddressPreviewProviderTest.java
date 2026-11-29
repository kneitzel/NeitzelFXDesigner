package de.neitzel.contactbook.preview;

import de.neitzel.contactbook.model.Address;
import de.neitzel.contactbook.view.AddressEditor;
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

/** Verifies address preview provider behavior. */
@FxTest
class AddressPreviewProviderTest {

    /**
     * Verifies that each standalone address preview has fresh model and context.
     *
     * @param fx FX fixture used by each standalone address preview has fresh model and context
     * @throws Exception if each standalone address preview has fresh model and context cannot complete
     */
    @Test
    void eachStandaloneAddressPreviewHasFreshModelAndContext(FxFixture fx) throws Exception {
        AddressPreviewProvider provider = new AddressPreviewProvider();
        var first = provider.open("address");
        var second = provider.open("address");
        ViewModelContext models = new ViewModelContext();
        LoadedView loaded = fx.call(() -> ViewLoader.loadComponent(
                AddressEditor.class, first.model(), first.context(), models));

        assertEquals(Address.class, provider.modelType());
        assertNotSame(first.model(), second.model());
        assertNotSame(first.context(), second.context());
        fx.run(() -> {
            AddressEditor editor = (AddressEditor) loaded.getRoot();
            assertEquals("00123", ((TextField) editor.lookup("#postalCodeField")).getText());
            ((TextField) editor.lookup("#postalCodeField")).setText("00456");
            assertEquals("00456", first.model().getPostalCode());
            assertEquals("00123", second.model().getPostalCode());
            assertFalse(((Button) editor.lookup("#removeAddressButton")).isManaged());
        });

        fx.run(() -> {
            loaded.close();
            models.close();
        });
        first.close();
        second.close();
    }
}