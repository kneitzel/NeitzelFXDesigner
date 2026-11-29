package de.neitzel.contactbook.preview;

import de.neitzel.contactbook.ContactBookApp;
import de.neitzel.contactbook.model.ContactBook;
import de.neitzel.contactbook.storage.ContactBookStorage;
import de.neitzel.fxdesigner.preview.PreviewProvider;
import de.neitzel.fxdesigner.preview.PreviewSession;
import de.neitzel.injection.ApplicationContext;

/** Supplies sample contacts and storage isolated from the user's contact file. */
public final class ContactBookPreviewProvider implements PreviewProvider<ContactBook, ApplicationContext> {

    /** {@inheritDoc} */
    @Override
    public Class<ContactBook> modelType() {
        return ContactBook.class;
    }

    /** {@inheritDoc} */
    @Override
    public PreviewSession<ContactBook, ApplicationContext> open(String exampleId) {
        if (!"contact-book".equals(exampleId)) {
            throw new IllegalArgumentException("Unbekanntes Kontaktbeispiel: " + exampleId);
        }
        ApplicationContext context = new ApplicationContext(ContactBookApp.class);
        context.getComponent(ContactBookStorage.class).useSnapshot();
        return new ContactBookSession(ContactBookApp.sample(), context);
    }

    /**
     * Contact book session for contact book preview provider carrying model and context.
     *
     * @param model application model exposed to the view
     * @param context designer configuration context
     */
    private record ContactBookSession(ContactBook model, ApplicationContext context)
            implements PreviewSession<ContactBook, ApplicationContext> {
        /** {@inheritDoc} */
        @Override
        public void close() {
        }
    }
}