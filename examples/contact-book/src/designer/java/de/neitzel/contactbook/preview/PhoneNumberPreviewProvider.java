package de.neitzel.contactbook.preview;

import de.neitzel.contactbook.ContactBookViews;
import de.neitzel.fx.view.ViewDependencies;
import de.neitzel.contactbook.ContactBookApp;
import de.neitzel.contactbook.model.PhoneNumber;
import de.neitzel.fxdesigner.preview.PreviewProvider;
import de.neitzel.fxdesigner.preview.PreviewSession;
import de.neitzel.injection.ApplicationContext;

/** Supplies representative phone entries for the designer preview. */
public final class PhoneNumberPreviewProvider implements PreviewProvider<PhoneNumber, ViewDependencies> {

    /** {@inheritDoc} */
    @Override
    public Class<PhoneNumber> modelType() {
        return PhoneNumber.class;
    }

    /** {@inheritDoc} */
    @Override
    public PreviewSession<PhoneNumber, ViewDependencies> open(String exampleId) {
        if (!"phone-number".equals(exampleId)) {
            throw new IllegalArgumentException("Unbekanntes Telefonbeispiel: " + exampleId);
        }
        return new PhoneNumberSession(new PhoneNumber("+49 301234567"),
                ContactBookViews.dependencies(new ApplicationContext(ContactBookApp.class)));
    }

    /**
     * Phone number session for phone number preview provider carrying model and context.
     *
     * @param model application model exposed to the view
     * @param context designer configuration context
     */
    private record PhoneNumberSession(PhoneNumber model, ViewDependencies context)
            implements PreviewSession<PhoneNumber, ViewDependencies> {
        /** {@inheritDoc} */
        @Override
        public void close() {
        }
    }
}