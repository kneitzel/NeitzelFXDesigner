package de.neitzel.contactbook.preview;

import de.neitzel.contactbook.ContactBookApp;
import de.neitzel.contactbook.model.PhoneNumber;
import de.neitzel.fxdesigner.preview.PreviewProvider;
import de.neitzel.fxdesigner.preview.PreviewSession;
import de.neitzel.injection.ApplicationContext;

public final class PhoneNumberPreviewProvider implements PreviewProvider<PhoneNumber, ApplicationContext> {

    @Override
    public Class<PhoneNumber> modelType() {
        return PhoneNumber.class;
    }

    @Override
    public PreviewSession<PhoneNumber, ApplicationContext> open(String exampleId) {
        if (!"phone-number".equals(exampleId)) {
            throw new IllegalArgumentException("Unbekanntes Telefonbeispiel: " + exampleId);
        }
        return new PhoneNumberSession(new PhoneNumber("+49 301234567"),
                new ApplicationContext(ContactBookApp.class));
    }

    private record PhoneNumberSession(PhoneNumber model, ApplicationContext context)
            implements PreviewSession<PhoneNumber, ApplicationContext> {
        @Override
        public void close() {
        }
    }
}