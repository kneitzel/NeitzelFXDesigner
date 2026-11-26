package de.neitzel.contactbook.preview;

import de.neitzel.contactbook.ContactBookApp;
import de.neitzel.contactbook.model.ContactBook;
import de.neitzel.contactbook.storage.ContactBookStorage;
import de.neitzel.fxdesigner.preview.PreviewProvider;
import de.neitzel.fxdesigner.preview.PreviewSession;
import de.neitzel.injection.ApplicationContext;

public final class ContactBookPreviewProvider implements PreviewProvider<ContactBook, ApplicationContext> {

    @Override
    public Class<ContactBook> modelType() {
        return ContactBook.class;
    }

    @Override
    public PreviewSession<ContactBook, ApplicationContext> open(String exampleId) {
        if (!"contact-book".equals(exampleId)) {
            throw new IllegalArgumentException("Unbekanntes Kontaktbeispiel: " + exampleId);
        }
        ApplicationContext context = new ApplicationContext(ContactBookApp.class);
        context.getComponent(ContactBookStorage.class).useSnapshot();
        return new ContactBookSession(ContactBookApp.sample(), context);
    }

    private record ContactBookSession(ContactBook model, ApplicationContext context)
            implements PreviewSession<ContactBook, ApplicationContext> {
        @Override
        public void close() {
        }
    }
}