package de.neitzel.contactbook.preview;

import de.neitzel.contactbook.ContactBookApp;
import de.neitzel.contactbook.model.Address;
import de.neitzel.fxdesigner.preview.PreviewProvider;
import de.neitzel.fxdesigner.preview.PreviewSession;
import de.neitzel.injection.ApplicationContext;

public final class AddressPreviewProvider implements PreviewProvider<Address, ApplicationContext> {

    @Override
    public Class<Address> modelType() {
        return Address.class;
    }

    @Override
    public PreviewSession<Address, ApplicationContext> open(String exampleId) {
        if (!"address".equals(exampleId)) {
            throw new IllegalArgumentException("Unbekanntes Adressbeispiel: " + exampleId);
        }
        Address address = new Address("12 Analytical Engine Way", "4B", "00123", "London",
                "Vereinigtes Königreich", "Hinterhaus");
        return new AddressSession(address, new ApplicationContext(ContactBookApp.class));
    }

    private record AddressSession(Address model, ApplicationContext context)
            implements PreviewSession<Address, ApplicationContext> {
        @Override
        public void close() {
        }
    }
}