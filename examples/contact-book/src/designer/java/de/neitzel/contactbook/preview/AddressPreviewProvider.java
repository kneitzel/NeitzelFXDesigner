package de.neitzel.contactbook.preview;

import de.neitzel.contactbook.ContactBookViews;
import de.neitzel.fx.view.ViewDependencies;
import de.neitzel.contactbook.ContactBookApp;
import de.neitzel.contactbook.model.Address;
import de.neitzel.fxdesigner.preview.PreviewProvider;
import de.neitzel.fxdesigner.preview.PreviewSession;
import de.neitzel.injection.ApplicationContext;

/** Supplies a sample postal address for rendering the address editor. */
public final class AddressPreviewProvider implements PreviewProvider<Address, ViewDependencies> {

    /** {@inheritDoc} */
    @Override
    public Class<Address> modelType() {
        return Address.class;
    }

    /** {@inheritDoc} */
    @Override
    public PreviewSession<Address, ViewDependencies> open(String exampleId) {
        if (!"address".equals(exampleId)) {
            throw new IllegalArgumentException("Unbekanntes Adressbeispiel: " + exampleId);
        }
        Address address = new Address("12 Analytical Engine Way", "4B", "00123", "London",
                "Vereinigtes Königreich", "Hinterhaus");
        return new AddressSession(address, ContactBookViews.dependencies(new ApplicationContext(ContactBookApp.class)));
    }

    /**
     * Address session for address preview provider carrying model and context.
     *
     * @param model application model exposed to the view
     * @param context designer configuration context
     */
    private record AddressSession(Address model, ViewDependencies context)
            implements PreviewSession<Address, ViewDependencies> {
        /** {@inheritDoc} */
        @Override
        public void close() {
        }
    }
}